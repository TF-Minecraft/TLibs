package net.tfminecraft.tlibs.feedback;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.bukkit.configuration.ConfigurationSection;

/**
 * One message in a config file: only text, or a section with any of these fields. A field the file leaves out is
 * null. A list of lines counts as text.
 */
record Entry(String text, String subtitle, String type, String theme, String prefix, Object channel, Object sound) {
	static final Set<String> FIELDS = Set.of("text", "subtitle", "type", "theme", "prefix", "channel", "sound");
	private static final Entry EMPTY = new Entry(null, null, null, null, null, null, null);

	/** The message at a path, with every field null when there is none. */
	static Entry read(ConfigurationSection file, String path) {
		ConfigurationSection section = file.getConfigurationSection(path);
		if (section == null) {
			return new Entry(text(file.get(path)), null, null, null, null, null, null);
		}
		if (!isEntry(section)) {
			return EMPTY;
		}
		return new Entry(text(section.get("text")), text(section.get("subtitle")), text(section.get("type")),
				text(section.get("theme")), text(section.get("prefix")), section.get("channel"), section.get("sound"));
	}

	/** Whether a section is one message and not a group of them. */
	static boolean isEntry(ConfigurationSection section) {
		return FIELDS.containsAll(section.getKeys(false))
				&& section.getKeys(false).stream().noneMatch(section::isConfigurationSection);
	}

	/** The type of the message, or another one when it has none that exists. */
	MessageType typeOr(MessageType other) {
		MessageType own = MessageType.byId(type);
		return own != null ? own : other;
	}

	/** Where the message appears, or null to leave it to the type. */
	Set<Channel> channels() {
		return channel == null ? null : Channel.parse(channel);
	}

	/** The sound of the message, or null to leave it to the type. */
	SoundSpec soundSpec() {
		return sound == null ? null : SoundSpec.parse(sound);
	}

	/** This entry, with what it leaves out, or has wrong, taken from another one. */
	Entry over(Entry other) {
		return new Entry(first(text, other.text), first(subtitle, other.subtitle), 
				MessageType.byId(type) != null ? type : other.type, first(theme, other.theme), first(prefix, other.prefix),
				channels() != null ? channel : other.channel, soundSpec() != null ? sound : other.sound);
	}

	/** What cannot be used in this entry, each starting with its key. */
	List<String> problems(String key) {
		List<String> problems = new ArrayList<>();
		if (type != null && MessageType.byId(type) == null) {
			problems.add(key + ": there is no type '" + type + "'");
		}
		if (channel != null && channels() == null) {
			problems.add(key + ": there is no channel '" + channel + "'");
		}
		if (sound != null && soundSpec() == null) {
			problems.add(key + ": cannot use sound '" + sound + "'");
		}
		return problems;
	}

	private static <T> T first(T one, T other) {
		return one != null ? one : other;
	}

	private static String text(Object value) {
		if (value instanceof List<?> lines) {
			return lines.stream().map(String::valueOf).collect(Collectors.joining("\n"));
		}
		return value == null ? null : value.toString();
	}
}
