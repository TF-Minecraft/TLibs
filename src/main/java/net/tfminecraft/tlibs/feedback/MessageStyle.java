package net.tfminecraft.tlibs.feedback;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.title.Title;

/**
 * The shared look of every message, read from {@code plugins/TLibs/message-style.yml}. Before TLibs has loaded, or
 * without a server, {@link #current()} is the copy in the jar.
 */
public final class MessageStyle {
	static final String FILE = "message-style.yml";
	private static final Map<String, Integer> PRIORITIES = Map.of(
			"lowest", 10, "low", 20, "normal", 30, "high", 40, "highest", 50);
	private static volatile MessageStyle current = bundled();

	private final Map<String, String> palette = new HashMap<>();
	private final Map<String, String> darkPalette = new HashMap<>();
	private final Map<String, Look> looks = new HashMap<>();
	private final Map<String, Look> ranks = new LinkedHashMap<>();
	private final Map<String, String> symbols = new HashMap<>();
	private final Map<MessageType, TypeStyle> types = new EnumMap<>(MessageType.class);
	private final LayeredYaml yaml;

	MessageStyle(YamlConfiguration live, YamlConfiguration jar) {
		yaml = new LayeredYaml(FILE, live, jar);
		for (String name : yaml.names("palette")) {
			addColour(palette, name, "palette." + name);
		}
		for (String name : palette.keySet()) {
			addColour(darkPalette, name, "dark-palette." + name, "dark-palette.text");
			looks.put(name, Look.colour(name));
		}
		for (String name : yaml.names("styles")) {
			looks.put(name.toLowerCase(Locale.ROOT), look("styles." + name));
		}
		for (String name : yaml.names("ranks")) {
			String id = name.toLowerCase(Locale.ROOT);
			ranks.put(id, look("ranks." + name));
			looks.put("rank-" + id, ranks.get(id));
		}
		for (String name : yaml.names("symbols")) {
			symbols.put(name.toLowerCase(Locale.ROOT), yaml.get(String::valueOf, "symbols." + name));
		}
		for (MessageType type : MessageType.values()) {
			types.put(type, typeStyle(type));
		}
		for (String section : List.of("texts", "buttons")) {
			for (String name : yaml.names(section)) {
				String path = section + "." + name;
				yaml.problems(Entry.read(live, path).problems(path));
			}
		}
	}

	/** The style in use. */
	public static MessageStyle current() {
		return current;
	}

	/** The style as TLibs ships it. */
	public static MessageStyle bundled() {
		return new MessageStyle(new YamlConfiguration(), bundledYaml());
	}

	/**
	 * Puts the style in a folder's {@code message-style.yml} to use, writing the file first when there is none.
	 *
	 * @return what is wrong with the file. One that cannot be read at all leaves the style as it was.
	 */
	public static List<String> load(Path folder) {
		Path file = folder.resolve(FILE);
		try {
			if (Files.notExists(file)) {
				Files.createDirectories(folder);
				try (var resource = MessageStyle.class.getResourceAsStream("/" + FILE)) {
					Files.copy(resource, file);
				}
			}
			current = new MessageStyle(LayeredYaml.read(file), bundledYaml());
			return current.problems();
		} catch (IOException | InvalidConfigurationException broken) {
			return List.of(FILE + " cannot be read, nothing in it was applied: " + broken.getMessage());
		}
	}

	private static YamlConfiguration bundledYaml() {
		return LayeredYaml.read(MessageStyle.class.getResourceAsStream("/" + FILE));
	}

	/** Values in the live file that could not be used. */
	public List<String> problems() {
		return yaml.problems();
	}

	/** Everything the style says about a type. */
	public TypeStyle type(MessageType type) {
		return types.get(type);
	}

	/** The rank looks by id, in the order of the file. */
	public Map<String, Look> ranks() {
		return Collections.unmodifiableMap(ranks);
	}

	/** Palette colours by name, for light backgrounds or for everything else. */
	public Map<String, String> palette(boolean lightBackground) {
		return Collections.unmodifiableMap(lightBackground ? darkPalette : palette);
	}

	Entry text(String path) {
		return Entry.read(yaml.live(), path).over(Entry.read(yaml.jar(), path));
	}

	MessageFormat format(Look base, Map<String, Look> extraTags, boolean lightBackground, List<Arg> args) {
		Map<String, Look> tags = looks;
		if (!extraTags.isEmpty()) {
			tags = new HashMap<>(looks);
			tags.putAll(extraTags);
		}
		return new MessageFormat(palette(lightBackground), tags, symbols, base, args);
	}

	private void addColour(Map<String, String> target, String name, String... paths) {
		String colour = yaml.get(value -> {
			String text = colourText(value);
			return Look.isRawColour(text) ? text : null;
		}, paths);
		if (colour != null) {
			target.put(name.toLowerCase(Locale.ROOT), colour);
		}
	}

	private String colour(Object value) {
		String text = colourText(value);
		return Look.isRawColour(text) || palette.containsKey(text) ? text : null;
	}

	/** Colour names ignore case, and a list of hex colours is a gradient. */
	static String colourText(Object value) {
		String text = value instanceof Collection<?> stops
				? "gradient:" + stops.stream().map(String::valueOf).collect(Collectors.joining(":"))
				: String.valueOf(value);
		return text.trim().toLowerCase(Locale.ROOT);
	}

	private Look look(String... sections) {
		return look(yaml, this::colour, sections);
	}

	/** Reads a look from the first of the sections that has each field. */
	static Look look(LayeredYaml yaml, Function<Object, String> colour, String... sections) {
		return new Look(yaml.get(colour, paths("colour", sections)), flag(yaml, "bold", sections),
				flag(yaml, "italic", sections), flag(yaml, "underline", sections), font(yaml, sections));
	}

	private static boolean flag(LayeredYaml yaml, String field, String... sections) {
		return Boolean.TRUE.equals(yaml.get(value -> value instanceof Boolean flag ? flag : null, paths(field, sections)));
	}

	private static String font(LayeredYaml yaml, String... sections) {
		String font = yaml.get(value -> {
			String key = String.valueOf(value);
			return key.isEmpty() || Key.parseable(key) ? key : null;
		}, paths("font", sections));
		return font == null ? "" : font;
	}

	private static String[] paths(String field, String... sections) {
		String[] paths = new String[sections.length];
		for (int i = 0; i < sections.length; i++) {
			paths[i] = sections[i] + "." + field;
		}
		return paths;
	}

	private TypeStyle typeStyle(MessageType type) {
		String[] from = {"types." + type.id(), "type-defaults"};
		Set<Channel> channels = yaml.get(Channel::parse, paths("channel", from));
		return new TypeStyle(look(from), yaml.get(String::valueOf, paths("prefix", from)),
				Collections.unmodifiableSet(channels), yaml.get(SoundSpec::parse, paths("sound", from)),
				Title.Times.times(ticks("title.fade-in", from), ticks("title.stay", from), ticks("title.fade-out", from)),
				yaml.get(value -> PRIORITIES.get(String.valueOf(value).toLowerCase(Locale.ROOT)),
						paths("action-bar.priority", from)),
				number("action-bar.length", from),
				yaml.get(value -> BossBar.Color.NAMES.value(String.valueOf(value).toLowerCase(Locale.ROOT)), paths("boss-bar.colour", from)),
				yaml.get(value -> BossBar.Overlay.NAMES.value(String.valueOf(value).toLowerCase(Locale.ROOT)), paths("boss-bar.style", from)),
				number("boss-bar.length", from), number("repeat", from));
	}

	private Duration ticks(String field, String... from) {
		return Duration.ofMillis(50L * number(field, from));
	}

	private int number(String field, String... from) {
		return yaml.get(value -> value instanceof Integer number && number >= 0 ? number : null, paths(field, from));
	}
}
