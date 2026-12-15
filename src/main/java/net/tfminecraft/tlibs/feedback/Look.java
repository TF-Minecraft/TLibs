package net.tfminecraft.tlibs.feedback;

import java.util.Map;
import java.util.regex.Pattern;

import net.kyori.adventure.text.format.NamedTextColor;

/**
 * A colour with optional decorations. The colour is a hex code, a Minecraft colour name, a
 * {@code gradient:#a:#b}, {@code rainbow} or a palette name; null keeps the surrounding one.
 */
public record Look(String colour, boolean bold, boolean italic, boolean underline, String font) {
	static final Look NONE = new Look(null, false, false, false, "");

	private static final Pattern RAW_COLOUR = Pattern.compile(
			"#[0-9a-fA-F]{6}|gradient(:#[0-9a-fA-F]{6}){2,}(:-?(0?\\.[0-9]+|0|1(\\.0+)?))?|rainbow(:!?[0-9]*)?");

	/** Only a colour. */
	public static Look colour(String colour) {
		return new Look(colour, false, false, false, "");
	}

	/** This look in another colour, for one that is worked out while the server runs. */
	public Look withColour(String other) {
		return new Look(other, bold, italic, underline, font);
	}

	/** Whether the text is a colour by itself, so not a palette name. */
	static boolean isRawColour(String text) {
		return RAW_COLOUR.matcher(text).matches() || NamedTextColor.NAMES.value(text) != null;
	}

	/** The MiniMessage tags that start this look. A colour that cannot be used is left out. */
	String open(Map<String, String> palette) {
		StringBuilder out = new StringBuilder();
		String raw = raw(palette);
		if (raw != null) {
			out.append('<').append(raw).append('>');
		}
		if (bold) {
			out.append("<bold>");
		}
		if (italic) {
			out.append("<italic>");
		}
		if (underline) {
			out.append("<underlined>");
		}
		if (!font.isEmpty()) {
			out.append("<font:").append(font).append('>');
		}
		return out.toString();
	}

	/** The MiniMessage tags that end this look. */
	String close(Map<String, String> palette) {
		StringBuilder out = new StringBuilder();
		if (!font.isEmpty()) {
			out.append("</font>");
		}
		if (underline) {
			out.append("</underlined>");
		}
		if (italic) {
			out.append("</italic>");
		}
		if (bold) {
			out.append("</bold>");
		}
		String raw = raw(palette);
		if (raw != null) {
			out.append("</").append(raw.split(":", 2)[0]).append('>');
		}
		return out.toString();
	}

	private String raw(Map<String, String> palette) {
		if (colour == null) {
			return null;
		}
		String known = palette.getOrDefault(colour, colour);
		return isRawColour(known) ? known : null;
	}
}
