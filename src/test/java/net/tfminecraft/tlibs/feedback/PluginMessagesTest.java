package net.tfminecraft.tlibs.feedback;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.TextDecoration;

class PluginMessagesTest {
	private static final String SHIPPED = """
			lock:
			  refused: { type: denied, text: "Locked by {owner}" }
			  done: "&aLocked &f%owner%'s chest"
			  far: { text: "Too far", sound: "minecraft:block.bell.use 1 1", channel: title, subtitle: "Come closer" }
			lines: ["one", "two"]
			voice: { theme: Voice, text: "<low>Hush</low> now" }
			war: { type: broadcast, prefix: "[War] ", text: "It begins" }
			""";
	private static final String THEMES = """
			themes:
			  voice:
			    colour: "#8a0303"
			    italic: true
			    tags: { low: { colour: "#5c0202" } }
			""";

	@TempDir
	Path folder;
	private final Map<String, String> jar = new HashMap<>(Map.of("messages.yml", SHIPPED, "message-themes.yml", THEMES));
	private final Logger logger = mock(Logger.class);
	private final Plugin plugin = mock(Plugin.class);

	@BeforeEach
	void plugin() {
		when(plugin.getName()).thenReturn("Locks");
		when(plugin.getLogger()).thenReturn(logger);
		when(plugin.getDataFolder()).thenReturn(folder.toFile());
		when(plugin.getResource(anyString())).thenAnswer(call -> {
			String text = jar.get(call.<String>getArgument(0));
			return text == null ? null : new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
		});
	}

	private PluginMessages live(String yaml) throws Exception {
		Files.writeString(folder.resolve("messages.yml"), yaml);
		return PluginMessages.load(plugin);
	}

	@Test
	void firstStartWritesAnEmptyLiveFileAndTheReference() throws Exception {
		PluginMessages messages = PluginMessages.load(plugin);
		assertEquals(List.of(), messages.problems());
		assertEquals(0, messages.overrides());
		String liveText = Files.readString(folder.resolve("messages.yml"));
		String defaultText = Files.readString(folder.resolve("messages-default.yml"));
		assertTrue(liveText.lines().allMatch(line -> line.startsWith("#")));
		assertTrue(defaultText.endsWith(SHIPPED));
		YamlConfiguration liveYaml = LayeredYaml.read(folder.resolve("messages.yml"));
		assertTrue(liveYaml.getKeys(true).isEmpty());
		YamlConfiguration defaultYaml = LayeredYaml.read(folder.resolve("messages-default.yml"));
		assertEquals("Too far", defaultYaml.getString("lock.far.text"));
		Files.writeString(folder.resolve("messages-default.yml"), "old");
		PluginMessages.load(plugin);
		assertTrue(Files.readString(folder.resolve("messages-default.yml")).endsWith(SHIPPED));
		assertTrue(PluginMessages.loaded().stream().anyMatch(one -> one.name().equals("Locks")));
	}

	@Test
	void generatedHeadersContainAccurateCheatSheetAndValidExamples() throws Exception {
		PluginMessages.load(plugin);
		String liveText = Files.readString(folder.resolve("messages.yml"));
		String defaultText = Files.readString(folder.resolve("messages-default.yml"));
		List<String> commonTags = List.of("<text>", "<val>", "<accent>", "<hint>", "<muted>",
				"<success>", "<warning>", "<error>", "<bar>", "<bullet>");
		for (String content : List.of(liveText, defaultText)) {
			assertTrue(content.contains("some.key: \"New wording with <val>{amount}</val> and <accent>highlight</accent>\""));
			assertTrue(content.contains("some.key: \"\""));
			assertTrue(content.contains("text: \"New wording\""));
			assertTrue(content.contains("type: warning"));
			assertTrue(content.contains("channel: action_bar"));
			assertTrue(content.contains("sound: \"minecraft:block.bell.use 1.0 1.2\""));
			for (String tag : commonTags) {
				assertTrue(content.contains(tag), "missing tag " + tag);
			}
			for (Channel channel : Channel.values()) {
				assertTrue(content.contains(channel.name().toLowerCase(Locale.ROOT)), "missing channel " + channel);
			}
			assertTrue(content.contains("plugins/TLibs/message-style.yml"));
			assertTrue(content.contains("/tlibs messages reload"));
			assertTrue(content.contains("preview"));
			assertTrue(content.contains("& codes"));
			assertTrue(content.contains("#hex"));
			assertTrue(content.contains("%placeholder%"));
		}
		assertTrue(liveText.contains("messages-default.yml"));
		assertTrue(defaultText.contains("messages.yml"));
		assertTrue(defaultText.contains("Changes here do nothing"));
		for (MessageType type : MessageType.values()) {
			assertTrue(defaultText.contains(type.id()), "missing type " + type.id());
		}

		// Verify the example YAML snippets themselves parse cleanly with no entry problems.
		List<String> defaultLines = defaultText.lines().toList();
		String plainExample = defaultLines.stream().filter(l -> l.startsWith("#   some.key: \"New wording"))
				.findFirst().orElseThrow().substring(4);
		String silentExample = defaultLines.stream().filter(l -> l.startsWith("#   some.key: \"\""))
				.findFirst().orElseThrow().substring(4);
		int sectionStart = -1;
		for (int i = 0; i < defaultLines.size(); i++) {
			if (defaultLines.get(i).startsWith("#   some.key:      #")) {
				sectionStart = i;
				break;
			}
		}
		assertTrue(sectionStart >= 0);
		StringBuilder sectionYaml = new StringBuilder();
		for (int i = sectionStart; i < sectionStart + 6; i++) {
			String line = defaultLines.get(i).substring(4);
			if (line.trim().startsWith("#")) {
				continue;
			}
			sectionYaml.append(line).append('\n');
		}
		YamlConfiguration parsedPlain = new YamlConfiguration();
		parsedPlain.loadFromString(plainExample);
		assertEquals("New wording with <val>{amount}</val> and <accent>highlight</accent>",
				Entry.read(parsedPlain, "some.key").text());

		YamlConfiguration parsedSilent = new YamlConfiguration();
		parsedSilent.loadFromString(silentExample);
		assertEquals("", Entry.read(parsedSilent, "some.key").text());

		YamlConfiguration parsedSection = new YamlConfiguration();
		parsedSection.loadFromString(sectionYaml.toString());
		Entry entry = Entry.read(parsedSection, "some.key");
		assertEquals(List.of(), entry.problems("some.key"));
		assertEquals("New wording", entry.text());
		assertEquals(MessageType.WARNING, entry.typeOr(MessageType.INFO));
		assertEquals(Set.of(Channel.ACTION_BAR), entry.channels());
		assertEquals("minecraft:block.bell.use", entry.soundSpec().sound().name().asString());
	}

	@Test
	void filesInSubfoldersKeepTheirPath() throws Exception {
		jar.put("wild/blue/messages.yml", "a: b");
		PluginMessages messages = PluginMessages.load(plugin, "wild/blue/messages.yml");
		assertEquals("b", messages.get("a", MessageType.INFO).plain());
		assertNotEquals(PluginMessages.load(plugin).get("a", MessageType.INFO).id(), messages.get("a", MessageType.INFO).id());
		assertEquals("Locks wild/blue/messages.yml", messages.name());
		assertTrue(Files.exists(folder.resolve("wild/blue/messages-default.yml")));
		assertEquals(List.of(), PluginMessages.load(plugin, "none").problems());
	}

	@Test
	void liveFileWinsFieldByField() throws Exception {
		PluginMessages messages = live("""
				lock:
				  refused: "No entry, {owner} says"
				  done: { channel: action_bar, type: tip }
				  far: { channel: nowhere, sound: "x y z" }
				""");
		Message refused = messages.get("lock.refused", MessageType.INFO, Arg.text("owner", "Ann"));
		assertEquals("No entry, Ann says", refused.plain());
		assertEquals(MessageType.DENIED, refused.type());
		Message done = messages.get("lock.done", MessageType.SUCCESS, Arg.text("owner", "Ann"));
		assertEquals("§aLocked §fAnn's chest", done.legacy());
		assertEquals(MessageType.TIP, done.type());
		assertEquals(Set.of(Channel.ACTION_BAR), done.channels());
		Message far = messages.get("lock.far", MessageType.INFO);
		assertEquals(Set.of(Channel.TITLE), far.channels());
		assertEquals("minecraft:block.bell.use", far.sound().name().asString());
		assertEquals("one\ntwo", messages.get("lines", MessageType.INFO).plain());
		assertEquals(3, messages.overrides());
	}

	@Test
	void oldFullLiveFilesKeepWorking() throws Exception {
		PluginMessages messages = live(SHIPPED.replace("&aLocked", "#55ff55Locked"));
		assertEquals(List.of(), messages.problems());
		assertEquals("§aLocked §fAnn's chest", messages.get("lock.done", MessageType.INFO, Arg.text("owner", "Ann")).legacy());
	}

	@Test
	void emptyTextIsSilentAndUnknownKeysAreNeverShown() throws Exception {
		PluginMessages messages = live("lines: \"\"");
		Player player = mock(Player.class);
		try (SentMessages sent = SentMessages.record()) {
			messages.send(player, "lines", MessageType.INFO);
			messages.send(player, "lock", MessageType.INFO);
			messages.send(player, "not.there", MessageType.INFO);
			messages.send(player, "not.there", MessageType.INFO);
			sent.assertNothingSent();
		}
		verify(logger, times(1)).severe("There is no message 'not.there' in messages.yml, so nothing was shown");
	}

	@Test
	void themesReplaceTheLookOfTheType() throws Exception {
		PluginMessages mistyped = live("voice: { theme: voyce }");
		assertEquals("voice", mistyped.get("voice", MessageType.INFO).theme().id());
		PluginMessages messages = live("lock: { done: { theme: gone } }");
		Message voice = messages.get("voice", MessageType.TIP);
		assertEquals("Hush now", voice.plain());
		assertEquals("§x§5§c§0§2§0§2§oHush§x§8§a§0§3§0§3§o now", voice.legacy());
		assertEquals(voice.component(), voice.chat());
		assertEquals("§a§oHush now", voice.withTheme(new Theme("x", voice.theme().look(), Map.of())).withTheme(
				messages.theme("VOICE").withColour("green")).legacy().replace("§x§5§c§0§2§0§2§oHush§a§o", "§a§oHush"));
		assertNull(messages.theme("gone"));
		assertEquals("gone", messages.get("lock.done", MessageType.INFO).theme().id());
		assertEquals(List.of("lock.done: there is no theme 'gone'"), messages.problems());
		verify(logger).warning("lock.done: there is no theme 'gone'");
	}

	@Test
	void problemsNameEveryMistake() throws Exception {
		PluginMessages messages = live("""
				lock:
				  refused: { text: "Held by {owner} at {place}", type: refusal }
				  done: { channel: nowhere, sound: "x y z" }
				extra: "text"
				lines: { type: tip }
				""");
		assertEquals(List.of("extra: the plugin has no such text", "lock.done: cannot use sound 'x y z'",
				"lock.done: there is no channel 'nowhere'", "lock.refused: the shipped text has no placeholder {place}",
				"lock.refused: there is no type 'refusal'"), messages.problems().stream().sorted().toList());
		assertEquals(MessageType.DENIED, messages.get("lock.refused", MessageType.INFO).type());
	}

	@Test
	void unreadableFileKeepsTheTextsItHad() throws Exception {
		PluginMessages messages = live("lines: three");
		Files.writeString(folder.resolve("message-themes.yml"), "themes: { voice: { colour: gold } }");
		messages.reload();
		Files.writeString(folder.resolve("messages.yml"), "lines: [");
		Files.writeString(folder.resolve("message-themes.yml"), "themes: [");
		messages.reload();
		assertEquals("gold", messages.theme("voice").look().colour());
		assertEquals("three", messages.get("lines", MessageType.INFO).plain());
		assertEquals(2, messages.problems().size());
	}

	@Test
	void unwritableFolderStillHasTheShippedTexts() throws Exception {
		Path file = Files.writeString(folder.resolve("file"), "");
		when(plugin.getDataFolder()).thenReturn(file.toFile());
		PluginMessages messages = PluginMessages.load(plugin);
		assertEquals("one\ntwo", messages.get("lines", MessageType.INFO).plain());
		assertTrue(messages.problems().get(0).startsWith("messages.yml could not be written"));
	}

	@Test
	void textsForMenusAndOtherPlaces() {
		PluginMessages messages = PluginMessages.load(plugin);
		Message title = messages.text("Chest of <accent>{plugin}", MessageType.INFO);
		assertEquals("§x§4§0§4§0§4§0Chest of §x§6§b§4§a§1§2Locks", title.onLightBackground().legacy());
		assertEquals("§7Chest of §x§c§9§a§2§4§fLocks", title.legacy());
		assertEquals(TextDecoration.State.FALSE, title.item().decoration(TextDecoration.ITALIC));
		assertEquals(TextDecoration.State.TRUE, messages.get("voice", MessageType.INFO).item().decoration(TextDecoration.ITALIC));
		assertEquals(2, messages.get("lines", MessageType.INFO).itemLines().size());
		Message war = messages.get("war", MessageType.INFO).on(Channel.CHAT, Channel.TITLE);
		assertEquals("It begins", war.plain());
		assertEquals(Set.of(Channel.CHAT, Channel.TITLE), war.channels());
		assertEquals("Back", messages.button("back").plain());
		assertEquals("Click to open", messages.button("click", Arg.text("action", "open")).plain());
		assertEquals(ClickEvent.runCommand("/yes"), messages.chatButton("confirm", "/yes").clickEvent());
		assertEquals(MessageType.ERROR, messages.shared(SharedText.UNKNOWN_PLAYER, Arg.text("name", "Bo")).type());
		assertEquals("No player found called Bo.", messages.shared(SharedText.UNKNOWN_PLAYER, Arg.text("name", "Bo")).plain());
	}

	@Test
	void testHelperWorksWithoutServerOrPlugin() {
		PluginMessages messages = PluginMessages.bundled(PluginMessagesTest.class);
		CommandSender player = mock(Player.class);
		MessageDelivery before = Message.delivery;
		try (SentMessages sent = SentMessages.record()) {
			messages.get("preview.types.denied", MessageType.DENIED).sendAll(List.of(player));
			sent.assertSent(player, MessageType.DENIED, "Locked | You need a key");
			messages.hideBossBar(mock(Player.class), "x");
			assertEquals(1, sent.all().size());
			assertTrue(assertThrows(AssertionError.class, sent::assertNothingSent).getMessage().contains("DENIED \"Locked | You need a key\""));
			assertThrows(AssertionError.class, () -> sent.assertSent(player, MessageType.ERROR, "Locked | You need a key"));
			assertThrows(AssertionError.class, () -> sent.assertSent(player, MessageType.DENIED, "Locked"));
			assertThrows(AssertionError.class, () -> sent.assertSent(mock(Player.class), MessageType.DENIED, "Locked | You need a key"));
			sent.clear();
			sent.assertNothingSent();
		}
		assertSame(before, Message.delivery);
		verifyNoInteractions(player);
	}
}
