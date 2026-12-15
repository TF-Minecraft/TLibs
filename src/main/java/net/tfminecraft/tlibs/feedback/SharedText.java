package net.tfminecraft.tlibs.feedback;

import java.util.Locale;

/** Wording every plugin uses the same way, under {@code texts} in {@code message-style.yml}. */
public enum SharedText {
	NO_PERMISSION,
	PLAYERS_ONLY,
	/** Placeholder: name. */
	UNKNOWN_PLAYER,
	RELOADED;

	String path() {
		return "texts." + name().toLowerCase(Locale.ROOT).replace('_', '-');
	}
}
