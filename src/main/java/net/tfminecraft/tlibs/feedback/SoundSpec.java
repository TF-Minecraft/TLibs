package net.tfminecraft.tlibs.feedback;

import java.util.Locale;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;

/** A sound written as {@code "<key> [volume] [pitch]"}, or {@code none}. */
record SoundSpec(Sound sound) {
	static final SoundSpec NONE = new SoundSpec(null);

	/** The sound, or null when the text is not one. */
	static SoundSpec parse(Object value) {
		String[] parts = String.valueOf(value).trim().toLowerCase(Locale.ROOT).split("\\s+");
		if (parts[0].isEmpty() || parts[0].equals("none")) {
			return NONE;
		}
		if (parts.length > 3 || !Key.parseable(parts[0])) {
			return null;
		}
		try {
			float volume = parts.length > 1 ? Float.parseFloat(parts[1]) : 1f;
			float pitch = parts.length > 2 ? Float.parseFloat(parts[2]) : 1f;
			return new SoundSpec(Sound.sound(Key.key(parts[0]), Sound.Source.MASTER, volume, pitch));
		} catch (IllegalArgumentException notANumber) {
			return null;
		}
	}
}
