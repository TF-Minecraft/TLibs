package net.tfminecraft.tlibs.feedback;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * A live config file over the copy in the jar. A value that is missing from the live file, or that cannot be used,
 * comes from the jar, and every unusable value is kept as a problem to report.
 */
final class LayeredYaml {
	private final YamlConfiguration live;
	private final YamlConfiguration jar;
	private final String file;
	private final Set<String> problems = new LinkedHashSet<>();

	LayeredYaml(String file, YamlConfiguration live, YamlConfiguration jar) {
		this.file = file;
		this.live = live;
		this.jar = jar;
	}

	/** The text of a jar resource, empty when there is none. */
	static YamlConfiguration read(InputStream resource) {
		if (resource == null) {
			return new YamlConfiguration();
		}
		try (resource) {
			return parse(new String(resource.readAllBytes(), StandardCharsets.UTF_8));
		} catch (IOException | InvalidConfigurationException broken) {
			throw new IllegalStateException("A message file inside the jar cannot be read", broken);
		}
	}

	/** The live file, empty when there is none. */
	static YamlConfiguration read(Path file) throws IOException, InvalidConfigurationException {
		return Files.notExists(file) ? new YamlConfiguration() : parse(Files.readString(file));
	}

	private static YamlConfiguration parse(String text) throws InvalidConfigurationException {
		YamlConfiguration yaml = new YamlConfiguration();
		try {
			yaml.loadFromString(text);
		} catch (RuntimeException unusable) { // valid YAML that Bukkit cannot hold, such as an empty key
			throw new InvalidConfigurationException(unusable);
		}
		return yaml;
	}

	YamlConfiguration live() {
		return live;
	}

	YamlConfiguration jar() {
		return jar;
	}

	void problems(List<String> more) {
		more.forEach(problem -> problems.add(file + ": " + problem));
	}

	List<String> problems() {
		return new ArrayList<>(problems);
	}

	void problem(String path, Object value) {
		problems.add(file + ": " + path + ": cannot use '" + value + "'");
	}

	/** The names directly under a section, from both files. */
	Set<String> names(String section) {
		Set<String> names = new LinkedHashSet<>();
		for (YamlConfiguration layer : List.of(jar, live)) {
			ConfigurationSection found = layer.getConfigurationSection(section);
			if (found != null) {
				names.addAll(found.getKeys(false));
			}
		}
		return names;
	}

	/** The first usable value among the paths, trying each in the live file and then the jar; null when there is none. */
	<T> T get(Function<Object, T> parser, String... paths) {
		for (String path : paths) {
			for (YamlConfiguration layer : List.of(live, jar)) {
				Object value = layer.get(path);
				if (value != null) {
					T parsed = parser.apply(value);
					if (parsed != null) {
						return parsed;
					}
					problem(path, value);
				}
			}
		}
		return null;
	}
}
