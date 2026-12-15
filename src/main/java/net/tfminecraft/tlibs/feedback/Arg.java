package net.tfminecraft.tlibs.feedback;

import net.kyori.adventure.text.Component;

/**
 * The value of a {@code {name}} placeholder. Use {@link #text} unless the value already has a colour that must
 * stay: text is inserted literally, so something a player typed cannot add colours, clicks or tags.
 */
public final class Arg {
	private final String name;
	private final String raw;
	private final Component component;

	private Arg(String name, String raw, Component component) {
		this.name = name;
		this.raw = raw;
		this.component = component;
	}

	/** Plain text. Colour codes and tags in it are not applied. */
	public static Arg text(String name, Object value) {
		return new Arg(name, null, Component.text(value == null ? "" : MessageFormat.withoutSectionCodes(value.toString())));
	}

	/**
	 * Text whose colours, tags and codes are applied: a faction, character, item or rank name that is already
	 * coloured. Never pass something a player typed unless the plugin has already checked its formatting.
	 */
	public static Arg trusted(String name, String value) {
		return new Arg(name, value == null ? "" : value, null);
	}

	/** A ready component, such as an item name or a button. */
	public static Arg component(String name, Component value) {
		return new Arg(name, null, value);
	}

	String name() {
		return name;
	}

	Component render(MessageFormat format) {
		return component != null ? component : format.parse(raw);
	}
}
