package net.tfminecraft.tlibs.feedback;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

class MessageFormatTest {
	private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder().hexColors().build();

	private static final MessageStyle STYLE = MessageStyle.bundled();

	private static Component render(Look base, String text, Arg... args) {
		return STYLE.format(base, Map.of(), false, List.of(args)).render(text);
	}

	private static Component render(String text, Arg... args) {
		return render(Look.NONE, text, args);
	}

	private static String legacy(Component text) {
		return LEGACY.serialize(text);
	}

	private static String plain(Component text) {
		return PlainTextComponentSerializer.plainText().serialize(text);
	}

	@Test
	void oldCodesKeepTheirMeaning() {
		assertEquals("§aGreen §lbold§7 gray", legacy(render("&aGreen &lbold&7 gray")));
		assertEquals("§aGreen §lbold§7 gray", legacy(render("§aGreen §Lbold§7 gray")));
		for (String hex : List.of("#C9A24F", "&#C9A24F", "§#C9A24F", "&x&C&9&A&2&4&F", "§x§c§9§a§2§4§f", "<#C9A24F>")) {
			assertEquals("§#c9a24fgold", legacy(render(hex + "gold")), hex);
		}
		assertEquals("Q&Z, 5% of #12 & more, a < b, \\", plain(render("Q&Z, 5% of #12 & more, a < b, \\")));
		assertEquals("oddz", plain(render("odd§z")));
	}

	@Test
	void resetGoesBackToTheLookOfTheMessage() {
		Component text = render(Look.colour("error"), "a &a&ob&r c");
		assertEquals("§#e8706aa §a§ob§#e8706a c", legacy(text));
		assertEquals("§aa§f b", legacy(render("&aa&r b")));
		assertEquals("§#ff4d4d§la§7 b", legacy(render(Look.colour("text"), "<danger>a&r b</danger>")));
		Component font = render("<font:minecraft:uniform>a&r b</font>");
		assertEquals("minecraft:uniform", font.font().asString());
		assertEquals("minecraft:default", font.children().get(font.children().size() - 1).font().asString());
	}

	@Test
	void styleTagsAndSymbolsAreReplaced() {
		assertEquals("§#c9a24fname§7 and §#ff4d4d§ldanger", legacy(render(Look.colour("text"), "<accent>name</accent> and <DANGER>danger</danger>")));
		assertEquals("a | b", plain(render("a<bar>b")));
		assertEquals("/pay <player> <amount>", plain(render("/pay <player> \\<amount>")));
		Look all = new Look("gold", true, true, true, "minecraft:uniform");
		Component styled = STYLE.format(Look.NONE, Map.of("all", all), false, List.of()).render("<all>x</all>y");
		Component x = styled.children().get(0);
		assertEquals(NamedTextColor.GOLD, x.color());
		assertTrue(x.hasDecoration(TextDecoration.BOLD) && x.hasDecoration(TextDecoration.ITALIC) && x.hasDecoration(TextDecoration.UNDERLINED));
		assertNotNull(x.font());
		assertEquals("xy", plain(styled));
		assertNull(styled.children().get(1).color());
	}

	@Test
	void gradientsReachPlainPlaceholdersButNotColouredOnes() {
		Component text = render(Look.colour("gradient:#000000:#ffffff"), "a{typed}{faction}b",
				Arg.text("typed", "xx"), Arg.trusted("faction", "&aFoo"));
		String legacy = legacy(text);
		assertTrue(legacy.startsWith("§0a") && legacy.endsWith("§fb"), legacy);
		assertTrue(legacy.contains("§aFoo"), legacy);
		assertEquals("axxFoob", plain(text));
	}

	@Test
	void typedTextStaysPlain() {
		String typed = "<red><click:run_command:'/op me'>&aHi</click> §cred {other} %other% #ff0000";
		Component text = render("{who} says {other}%unknown%{unknown}", Arg.text("who", typed), Arg.text("other", 5));
		assertEquals("<red><click:run_command:'/op me'>&aHi</click> red {other} %other% #ff0000 says 5%unknown%{unknown}", plain(text));
		assertFalse(hasClick(text));
		assertEquals("", plain(render("{who}", Arg.text("who", null))));
	}

	@Test
	void trustedTextHasColoursButNoClicks() {
		Component text = render("[{name}]", Arg.trusted("name", "&c<bold><click:run_command:/op>Foo"));
		assertEquals("[<click:'run_command':'/op'>Foo]", plain(text));
		assertTrue(legacy(text).startsWith("[§c§l"));
		assertFalse(hasClick(text));
		assertEquals("[]", plain(render("[{name}]", Arg.trusted("name", null))));
	}

	@Test
	void placeholdersInsideClicksAndHoversCannotBreakOut() {
		String nasty = "it's \"a\" \\ <b>: &c§cx";
		Component quoted = render("<click:suggest_command:'/w {to} 50% {no}'>go</click>", Arg.text("to", nasty));
		assertEquals(ClickEvent.suggestCommand("/w it's \"a\" \\ <b>: &cx 50% {no}"), quoted.clickEvent());
		Component doubled = render("<click:run_command:\"/say \\\"{to}\\\" it's\">go", Arg.text("to", nasty));
		assertEquals(ClickEvent.runCommand("/say \"" + "it's \"a\" \\ <b>: &cx" + "\" it's"), doubled.clickEvent());
		assertEquals(ClickEvent.runCommand("/x it's"), render("<click:run_command:'/x it\\'s'>go").clickEvent());
		assertEquals(ClickEvent.runCommand("/x ok"), render("<click:run_command:/x {to}>go", Arg.text("to", "ok")).clickEvent());
		assertEquals("ok", render("<insert:{to}>go", Arg.text("to", "ok")).insertion());
		Component hover = render("<hover:show_text:'&a{to}'>go", Arg.text("to", nasty));
		assertEquals("it's \"a\" \\ <b>: &cx", plain((Component) hover.hoverEvent().value()));
		assertEquals(TextColor.color(0x123456), render("<color:#123456>x").color());
	}

	@Test
	void placeholdersCannotChooseWhatAClickDoes() {
		assertFalse(hasClick(render("<click:{action}:'/spawn'>Go</click>", Arg.text("action", "run_command"))));
	}

	@Test
	void linksNeedNoQuotes() {
		assertEquals(ClickEvent.openUrl("https://tfminecraft.net/wiki?a=1"),
				render("<click:open_url:https://tfminecraft.net/wiki?a={n}>go</click>", Arg.text("n", 1)).clickEvent());
		assertEquals("a://b", plain(render("a://b")));
	}

	@Test
	void sectionCodesInComponentsDoNotBreakClicks() {
		assertEquals(ClickEvent.runCommand("/give Sword"), render("<click:run_command:'/give {item}'>go</click>",
				Arg.component("item", Component.text("§cSword"))).clickEvent());
	}

	@Test
	void backslashesAreShownAndEscapeNothingElse() {
		assertEquals("\\Bob \\a ¯\\_(x)_/¯ <accent>", plain(render("\\{who} \\&aa ¯\\_(x)_/¯ \\<accent>", Arg.text("who", "Bob"))));
	}

	@Test
	void translatedTextTakesPlaceholders() {
		TranslatableComponent text = (TranslatableComponent) render("<lang:chat.type.text:{who}:hi>", Arg.text("who", "<b>Bo"));
		assertEquals("<b>Bo", plain(text.arguments().get(0).asComponent()));
		TranslatableComponent fallback = (TranslatableComponent) render("<lang_or:a.b:'hi {who}':'&a{who}'>", Arg.text("who", "Bo"));
		assertEquals("hi Bo", fallback.fallback());
		assertEquals(NamedTextColor.GREEN, fallback.arguments().get(0).asComponent().color());
	}

	@Test
	void selfClosingTextTagsEndWhereTheyShould() {
		for (String tag : List.of("<lang:a.b:{who}/>", "<lang:a.b:'{who}'/>")) {
			Component text = render(tag + " tail", Arg.text("who", "Bo"));
			TranslatableComponent translated = (TranslatableComponent) text.children().get(0);
			assertEquals("a.b", translated.key());
			assertEquals("Bo", plain(translated.arguments().get(0).asComponent()));
			assertEquals(List.of(), translated.children());
		}
		assertEquals("a.b", ((TranslatableComponent) render("<lang:a.b/>")).key());
		assertEquals(ClickEvent.openUrl("https://a.b/"), render("<click:open_url:https://a.b/>go").clickEvent());
	}

	@Test
	void longArgumentsAreFine() {
		String text = "a".repeat(50_000);
		for (String quote : List.of("", "'", "\"")) {
			assertEquals(ClickEvent.suggestCommand(text), render("<click:suggest_command:" + quote + text + quote + ">go").clickEvent());
		}
		assertEquals(ClickEvent.openUrl("https" + "://a".repeat(20_000)), render("<click:open_url:https" + "://a".repeat(20_000) + ">x").clickEvent());
		assertEquals(ClickEvent.suggestCommand("'".repeat(20_000)), render("<click:suggest_command:'" + "\\'".repeat(20_000) + "'>x").clickEvent());
		assertEquals("x", plain(render("<click:suggest_command" + ":a".repeat(20_000) + ">x")).replaceAll("<.*>", ""));
	}

	@Test
	void symbolsThatContainThemselvesEnd() {
		Map<String, String> loop = Map.of("loop", "<hover:show_text:'<loop>'>X</hover><loop>");
		assertEquals("X<loop>", plain(new MessageFormat(Map.of(), Map.of(), loop, Look.NONE, List.of()).render("<loop>")));
	}

	private static boolean hasClick(Component text) {
		return text.clickEvent() != null || text.children().stream().anyMatch(MessageFormatTest::hasClick);
	}

	@Test
	void noTextBreaksIt() {
		String[] parts = {"<", ">", "</", "accent", "<accent>", "</accent>", "<bar>", "&", "§", "&l", "&r", "§x", "#C9A24F", "'", "\"",
				"\\", ":", "<click:", "<hover:show_text:'", "<hover:show_text:x>", "<click:nothing:x>", "<gradient:", "<gradient:#zz>", "{a}", "%a%", "{", "%", " ", "word", "<reset>",
				"<click>", "<color:bad>", "<insert:>", "\n", "<rank-noble>", "</gradient>", "<!bold>", "<font:a b>", "<hover:show_item:'A b'>", "<key>", "<selector:@x>", "<head:x>"};
		Random random = new Random(7);
		List<String> broken = new ArrayList<>();
		for (int i = 0; i < 60000; i++) {
			StringBuilder text = new StringBuilder();
			for (int n = random.nextInt(9); n >= 0; n--) {
				text.append(parts[random.nextInt(parts.length)]);
			}
			try {
				render(Look.colour("gradient:#000000:#ffffff"), text.toString(), Arg.trusted("a", text.toString()));
			} catch (RuntimeException failure) {
				broken.add(text + " -> " + failure);
			}
		}
		assertEquals(List.of(), broken.subList(0, Math.min(5, broken.size())));
	}
}
