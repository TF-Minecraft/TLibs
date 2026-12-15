package net.tfminecraft.tlibs.feedback;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Where on the screen a message appears. */
public enum Channel {
	CHAT, ACTION_BAR, TITLE, SUBTITLE, BOSS_BAR;

	/** The channels named by a config value (one name, a comma separated string or a list), or null if any is unknown. */
	static Set<Channel> parse(Object value) {
		Collection<?> names = value instanceof Collection<?> list ? list : List.of(String.valueOf(value).split(","));
		Set<Channel> channels = EnumSet.noneOf(Channel.class);
		for (Object name : names) {
			try {
				channels.add(valueOf(String.valueOf(name).trim().toUpperCase(Locale.ROOT).replace('-', '_')));
			} catch (IllegalArgumentException unknown) {
				return null;
			}
		}
		return channels.isEmpty() ? null : channels;
	}
}
