package net.tfminecraft.tlibs.feedback;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Set;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.kyori.adventure.bossbar.BossBar;

class MessageStyleTest {
	@TempDir
	Path folder;

	@AfterEach
	void restoreShippedStyle() throws Exception {
		Files.deleteIfExists(folder.resolve(MessageStyle.FILE));
		MessageStyle.load(folder);
	}

	private List<String> load(String yaml) throws Exception {
		Files.writeString(folder.resolve(MessageStyle.FILE), yaml);
		return MessageStyle.load(folder);
	}

	@Test
	void shippedStyleIsCompleteAndMatchesTheGuide() {
		MessageStyle style = MessageStyle.bundled();
		assertEquals(List.of(), style.problems());
		assertEquals(style.palette(false).keySet(), style.palette(true).keySet());
		assertEquals("#87d65c", style.palette(false).get("success"));
		assertEquals("#6b4a12", style.palette(true).get("accent"));
		assertEquals(Set.of(Channel.ACTION_BAR), style.type(MessageType.DENIED).channels());
		assertEquals(new Look("alarm", true, false, false, ""), style.type(MessageType.DANGER).look());
		assertEquals(40, style.type(MessageType.DANGER).actionBarPriority());
		assertEquals(40, style.type(MessageType.DANGER).actionBarLength());
		assertEquals(Duration.ofSeconds(3), style.type(MessageType.DANGER).titleTimes().stay());
		assertEquals(BossBar.Color.BLUE, style.type(MessageType.PROGRESS).bossBarColour());
		assertEquals(List.of("staff", "helper", "commoner", "noble", "gilded", "ascended", "legacy"), List.copyOf(style.ranks().keySet()));
		assertEquals(new Look("gradient:#41fb9c:#10542d", true, false, false, ""), style.ranks().get("legacy"));
		for (SharedText text : SharedText.values()) {
			assertNotNull(style.text(text.path()).text(), text.path());
		}
	}

	@Test
	void onlyStaffMessagesNameThePlugin() {
		MessageStyle style = MessageStyle.bundled();
		for (MessageType type : MessageType.values()) {
			assertEquals(type == MessageType.STAFF, style.type(type).prefix().contains("{plugin}"), type.id());
		}
		assertEquals("", style.type(MessageType.BROADCAST).prefix());
		for (SharedText text : SharedText.values()) {
			Entry entry = style.text(text.path());
			assertFalse((entry.text() + entry.prefix() + entry.subtitle()).contains("{plugin}"), text.path());
			assertEquals(text == SharedText.RELOADED, "staff".equals(entry.type()), text.path());
		}
	}

	@Test
	void firstStartWritesTheFileAndLiveValuesWin() throws Exception {
		assertEquals(List.of(), MessageStyle.load(folder.resolve("new")));
		assertTrue(Files.readString(folder.resolve("new").resolve(MessageStyle.FILE)).contains("dark-palette:"));
		assertEquals(List.of(), load("""
				palette: { success: Gold, extra: rainbow, accent: ["#000000", "#ffffff"] }
				types: { info: { colour: "#123456", channel: [chat, boss-bar], repeat: 3 }, tip: { channel: "chat, title" } }
				texts: { reloaded: "Done." }
				"""));
		MessageStyle style = MessageStyle.current();
		assertEquals("gold", style.palette(false).get("success"));
		assertEquals("gradient:#000000:#ffffff", style.palette(false).get("accent"));
		assertEquals("#e8706a", style.palette(false).get("error"));
		assertEquals("rainbow", style.palette(false).get("extra"));
		assertEquals("#404040", style.palette(true).get("extra"));
		assertEquals("#123456", style.type(MessageType.INFO).look().colour());
		assertEquals(Set.of(Channel.CHAT, Channel.BOSS_BAR), style.type(MessageType.INFO).channels());
		assertEquals(Set.of(Channel.CHAT, Channel.TITLE), style.type(MessageType.TIP).channels());
		assertEquals(3, style.type(MessageType.INFO).repeat());
		assertEquals("Done.", style.text("texts.reloaded").text());
		assertEquals("staff", style.text("texts.reloaded").type());
	}

	@Test
	void unusableValuesAreReportedAndReplacedByTheShippedOnes() throws Exception {
		List<String> problems = load("""
				palette: { success: greenish, odd: "#12" }
				dark-palette: { error: "gradient:#111111" }
				types:
				  info:
				    colour: nothing
				    bold: maybe
				    font: "Not A Font"
				    channel: billboard
				    sound: "a b c d"
				    repeat: -1
				    title: { stay: long }
				    action-bar: { priority: urgent }
				    boss-bar: { colour: mauve, style: round }
				  error: { sound: "bad key! 1 1" }
				  tip: { sound: "minecraft:x loud" }
				  list: { channel: [] }
				""");
		assertEquals(16, problems.size(), problems.toString());
		assertTrue(problems.contains("message-style.yml: palette.success: cannot use 'greenish'"), problems.toString());
		MessageStyle style = MessageStyle.current();
		assertEquals(MessageStyle.bundled().type(MessageType.INFO), style.type(MessageType.INFO));
		assertEquals("#87d65c", style.palette(false).get("success"));
		assertEquals("#8f2323", style.palette(true).get("error"));
		assertFalse(style.palette(false).containsKey("odd"));
	}

	@Test
	void brokenFileLeavesTheStyleAlone() throws Exception {
		load("palette: { success: gold }");
		List<String> problems = load("palette: [");
		assertEquals(1, problems.size());
		assertTrue(problems.get(0).startsWith("message-style.yml cannot be read"));
		assertEquals("gold", MessageStyle.current().palette(false).get("success"));
	}

	@Test
	void filesBukkitCannotHoldAreReportedToo() throws Exception {
		load("palette: { success: gold }");
		assertEquals(1, load("ranks: { '': { colour: gold } }").size());
		Files.delete(folder.resolve(MessageStyle.FILE));
		Files.createDirectory(folder.resolve(MessageStyle.FILE));
		assertEquals(1, MessageStyle.load(folder).size());
		assertEquals("gold", MessageStyle.current().palette(false).get("success"));
	}

	@Test
	void sharedTextsAreCheckedAndKeepTheirShippedFields() throws Exception {
		assertEquals(List.of("message-style.yml: texts.reloaded: there is no channel 'billboard'",
				"message-style.yml: texts.reloaded: there is no type 'boss'"),
				load("texts: { reloaded: { type: boss, channel: billboard } }").stream().sorted().toList());
		assertEquals("staff", MessageStyle.current().text("texts.reloaded").type());
	}

	@Test
	void gradientPhaseIsChecked() {
		for (String good : List.of("gradient:#112233:#445566", "gradient:#112233:#445566:0.5", "gradient:#112233:#445566:-1")) {
			assertTrue(Look.isRawColour(good), good);
		}
		for (String bad : List.of("gradient:#112233", "gradient:#112233:#445566:2", "gradient:#112233:#445566:.")) {
			assertFalse(Look.isRawColour(bad), bad);
		}
	}

	@Test
	void brokenJarResourceIsAnError() {
		InputStream broken = new ByteArrayInputStream("a: [".getBytes());
		assertThrows(IllegalStateException.class, () -> LayeredYaml.read(broken));
	}

	@Test
	void soundsAndTypesParse() {
		assertNull(SoundSpec.parse("none").sound());
		assertEquals(1f, SoundSpec.parse("minecraft:block.bell.use").sound().volume());
		assertEquals(0.5f, SoundSpec.parse("block.bell.use 1 0.5").sound().pitch());
		assertEquals(MessageType.TIP, MessageType.byId("Tip"));
		assertNull(MessageType.byId("tips"));
		assertEquals(Look.NONE, MessageStyle.look(new LayeredYaml("x", new YamlConfiguration(), new YamlConfiguration()), String::valueOf, "x"));
	}
}
