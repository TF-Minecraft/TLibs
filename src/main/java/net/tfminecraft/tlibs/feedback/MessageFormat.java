package net.tfminecraft.tlibs.feedback;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.Tag;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.minimessage.tag.standard.StandardTags;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

/**
 * Turns message text into a component. The text is first rewritten to plain MiniMessage: style tags become their
 * colours, {@code &}, section and hex codes become tags, and placeholders become insertions.
 */
final class MessageFormat {
	// The loops are written out so that long texts do not recurse once per character.
	private static final String SINGLE_QUOTED = "'([^'\\\\]*(?:\\\\.[^'\\\\]*)*)'";
	private static final String DOUBLE_QUOTED = "\"([^\"\\\\]*(?:\\\\.[^\"\\\\]*)*)\"";
	/** Text without quotes ends at a colon, but not at the one in {@code https://}. */
	private static final String UNQUOTED = "([^<>'\":]*(?::(?=//)[^<>'\":]*)*)";
	private static final Pattern TAG_ARGUMENT = Pattern.compile(
			":(?!//)(?:" + SINGLE_QUOTED + "|" + DOUBLE_QUOTED + "|" + UNQUOTED + ")");
	private static final Pattern TAG = Pattern.compile(
			"<([/!?]?)([#a-zA-Z0-9_-]+)((?:" + TAG_ARGUMENT.pattern() + ")*)\\s*/?>");
	private static final Pattern PLACEHOLDER = Pattern.compile("\\{([\\w.-]+)}|%([\\w.-]+)%");
	private static final Pattern HEX = Pattern.compile("[&§]?(#[0-9a-fA-F]{6})");
	private static final Pattern SPIGOT_HEX = Pattern.compile("[&§][xX]((?:[&§][0-9a-fA-F]){6})");
	private static final Pattern SECTION_CODE = Pattern.compile("§[0-9a-fk-orxA-FK-ORX]?");

	private static final String COLOUR_CODES = "0123456789abcdef";
	private static final List<String> COLOURS = List.of("black", "dark_blue", "dark_green", "dark_aqua", "dark_red",
			"dark_purple", "gold", "gray", "dark_gray", "blue", "green", "aqua", "red", "light_purple", "yellow", "white");
	/** Tags whose later arguments are text with tags of their own. */
	private static final Set<String> TEXT_ARGUMENTS = Set.of(
			"hover", "lang", "tr", "translate", "lang_or", "tr_or", "translate_or");
	private static final String DECORATION_CODES = "klmno";
	private static final List<String> DECORATIONS = List.of(
			"obfuscated", "bold", "strikethrough", "underlined", "italic");

	private static final String NO_DECORATIONS = "<!" + String.join("><!", DECORATIONS) + ">";

	private static final MiniMessage COLOURS_ONLY = MiniMessage.builder().tags(TagResolver.resolver(
			StandardTags.color(), StandardTags.decorations(), StandardTags.gradient(), StandardTags.rainbow(),
			StandardTags.font())).build();

	private final Map<String, String> palette;
	private final Map<String, Look> looks;
	private final Map<String, String> symbols;
	private final Look base;
	private final List<Arg> args;

	MessageFormat(Map<String, String> palette, Map<String, Look> looks, Map<String, String> symbols, Look base,
			List<Arg> args) {
		this.palette = palette;
		this.looks = looks;
		this.symbols = symbols;
		this.base = base;
		this.args = args;
	}

	static String withoutSectionCodes(String text) {
		return SECTION_CODE.matcher(text).replaceAll("");
	}

	/** Message text from a config file: every tag works, placeholders are filled in. */
	Component render(String text) {
		TagResolver.Builder inserts = TagResolver.builder();
		for (int i = 0; i < args.size(); i++) {
			inserts.tag("arg_" + i, Tag.selfClosingInserting(args.get(i).render(this)));
		}
		return MiniMessage.miniMessage().deserialize(base.open(palette) + expand(text, true), inserts.build());
	}

	/** The value of a trusted placeholder: colours and decorations only, so never a click or a hover. */
	Component parse(String text) {
		return COLOURS_ONLY.deserialize(new MessageFormat(palette, looks, symbols, Look.NONE, List.of()).expand(text, true));
	}

	private String expand(String text, boolean withSymbols) {
		StringBuilder out = new StringBuilder(text.length() + 32);
		StringBuilder endDecorations = new StringBuilder();
		Matcher tag = TAG.matcher(text);
		Matcher placeholder = PLACEHOLDER.matcher(text);
		Matcher hex = HEX.matcher(text);
		Matcher spigotHex = SPIGOT_HEX.matcher(text);
		int i = 0;
		while (i < text.length()) {
			char c = text.charAt(i);
			char next = i + 1 < text.length() ? Character.toLowerCase(text.charAt(i + 1)) : ' ';
			if (c == '\\' && (next == '<' || next == '\\')) {
				out.append(c).append(next);
				i += 2;
			} else if (c == '\\') { // or it would escape a tag that replaces what comes next
				out.append("\\\\");
				i++;
			} else if (c == '<' && tag.region(i, text.length()).lookingAt()) {
				out.append(tag(tag, withSymbols));
				i = tag.end();
			} else if ((c == '{' || c == '%') && placeholder.region(i, text.length()).lookingAt()) {
				int index = argument(placeholder);
				if (index < 0) {
					out.append(c);
					i++;
				} else {
					out.append("<arg_").append(index).append('>');
					i = placeholder.end();
				}
			} else if ((c == '#' || c == '&' || c == '§') && hex.region(i, text.length()).lookingAt()) {
				startColour(out, endDecorations, hex.group(1));
				i = hex.end();
			} else if ((c == '&' || c == '§') && spigotHex.region(i, text.length()).lookingAt()) {
				startColour(out, endDecorations, "#" + spigotHex.group(1).replaceAll("[&§]", ""));
				i = spigotHex.end();
			} else if ((c == '&' || c == '§') && COLOUR_CODES.indexOf(next) >= 0) {
				startColour(out, endDecorations, COLOURS.get(COLOUR_CODES.indexOf(next)));
				i += 2;
			} else if ((c == '&' || c == '§') && DECORATION_CODES.indexOf(next) >= 0) {
				String decoration = DECORATIONS.get(DECORATION_CODES.indexOf(next));
				out.append('<').append(decoration).append('>');
				endDecorations.append("<!").append(decoration).append('>');
				i += 2;
			} else if ((c == '&' || c == '§') && next == 'r') {
				out.append(NO_DECORATIONS).append(base == Look.NONE ? "<white>" : base.open(palette));
				endDecorations.setLength(0);
				i += 2;
			} else {
				if (c != '§') { // MiniMessage refuses text that still has one
					out.append(c);
				}
				i++;
			}
		}
		return out.toString();
	}

	/** A legacy colour code also ends the decorations set by the codes before it. */
	private static void startColour(StringBuilder out, StringBuilder endDecorations, String colour) {
		out.append(endDecorations).append('<').append(colour).append('>');
		endDecorations.setLength(0);
	}

	private String tag(Matcher tag, boolean withSymbols) {
		String name = tag.group(2).toLowerCase(Locale.ROOT);
		if (!tag.group(3).isEmpty()) {
			return withArguments(tag, name, withSymbols);
		}
		Look look = looks.get(name);
		if (look != null) {
			return tag.group(1).equals("/") ? look.close(palette) : look.open(palette);
		}
		String symbol = symbols.get(name);
		return symbol != null && withSymbols ? expand(symbol, false) : tag.group();
	}

	/** Click commands and texts inside tags can hold placeholders and codes; they are quoted again so a value cannot end the tag. */
	private String withArguments(Matcher tag, String name, boolean withSymbols) {
		boolean text = TEXT_ARGUMENTS.contains(name);
		if (!text && !name.equals("click") && !name.equals("insert")) {
			return withoutSectionCodes(tag.group());
		}
		String arguments = tag.group(3);
		boolean closed = text && tag.group().endsWith("/>");
		if (closed && arguments.endsWith("/")) { // a link keeps its last slash, a text tag ends with it
			arguments = arguments.substring(0, arguments.length() - 1);
		}
		StringBuilder out = new StringBuilder("<").append(name);
		Matcher argument = TAG_ARGUMENT.matcher(arguments);
		for (int i = 0; argument.find(); i++) {
			String value = argument.group(3);
			if (value == null) {
				value = argument.group(1) != null ? argument.group(1).replace("\\'", "'") : argument.group(2).replace("\\\"", "\"");
				value = value.replace("\\\\", "\\");
			}
			boolean plain = !text || i == 1 && name.endsWith("_or"); // a command, a link or a fallback
			String filled = i == 0 && !name.equals("insert") ? withoutSectionCodes(value) // what a tag does is never a placeholder
					: plain ? fill(value) : expand(value, withSymbols);
			out.append(":'").append(filled.replace("\\", "\\\\").replace("'", "\\'")).append('\'');
		}
		return out.append(closed ? "/>" : ">").toString();
	}

	private String fill(String text) {
		return PLACEHOLDER.matcher(withoutSectionCodes(text)).replaceAll(found -> {
			int index = argument(found);
			return Matcher.quoteReplacement(index < 0 ? found.group()
					: withoutSectionCodes(PlainTextComponentSerializer.plainText().serialize(args.get(index).render(this))));
		});
	}

	/** The index of the argument a placeholder names, or -1. */
	private int argument(MatchResult placeholder) {
		String name = placeholder.group(1) != null ? placeholder.group(1) : placeholder.group(2);
		for (int i = 0; i < args.size(); i++) {
			if (args.get(i).name().equals(name)) {
				return i;
			}
		}
		return -1;
	}
}
