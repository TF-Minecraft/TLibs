package net.tfminecraft.tlibs.feedback;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.function.Function;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;

/**
 * The texts of one plugin.
 *
 * <p>The plugin ships {@code messages.yml}: a key holds text, or a section with {@code text} and any of
 * {@code type}, {@code theme}, {@code channel}, {@code sound}, {@code prefix} and {@code subtitle}. The file of the
 * same name in its data folder only has to hold what the server changes, and wins field by field. The shipped file
 * is written next to it as {@code messages-default.yml} at every start, as a reference.
 *
 * <pre>{@code
 * PluginMessages messages = PluginMessages.load(this);
 * messages.send(player, "lock.refused", MessageType.DENIED, Arg.text("owner", ownerName));
 * }</pre>
 *
 * <p>Text set to "" is not sent. A key that is in neither file is logged and not sent, so players never see it.
 */
public final class PluginMessages {
	private static final String MESSAGES = "messages.yml";
	private static final String THEMES = "message-themes.yml";
	private static final Pattern PLACEHOLDER = Pattern.compile("\\{[\\w.-]+}");
	private static final Map<String, PluginMessages> LOADED = new ConcurrentSkipListMap<>();

	private record Loaded(YamlConfiguration live, YamlConfiguration liveThemes, Map<String, Theme> themes,
			List<String> problems) {
	}

	private final String owner;
	private final String file;
	private final Path folder;
	private final Logger logger;
	private final Function<String, InputStream> resources;
	private final YamlConfiguration jar;
	private final Set<String> reported = ConcurrentHashMap.newKeySet();
	private volatile Loaded files;

	private PluginMessages(String owner, String file, Path folder, Logger logger, Function<String, InputStream> resources) {
		this.owner = owner;
		this.file = file;
		this.folder = folder;
		this.logger = logger;
		this.resources = resources;
		this.jar = LayeredYaml.read(resources.apply(file));
		files = new Loaded(new YamlConfiguration(), new YamlConfiguration(), Map.of(), List.of());
		reload();
	}

	/** Loads a plugin's {@code messages.yml}. Call it from {@code onEnable}; loading again replaces the old one. */
	public static PluginMessages load(Plugin plugin) {
		return load(plugin, MESSAGES);
	}

	/** Loads another message file, named by its path in the jar, which is also its path in the data folder. */
	public static PluginMessages load(Plugin plugin, String file) {
		PluginMessages messages = new PluginMessages(plugin.getName(), file, plugin.getDataFolder().toPath(),
				plugin.getLogger(), plugin::getResource);
		LOADED.put(plugin.getName() + "/" + file, messages);
		return messages;
	}

	/** The {@code messages.yml} a class was built with, without a server or data folder. For unit tests. */
	public static PluginMessages bundled(Class<?> owner) {
		return bundled(owner, MESSAGES);
	}

	/** Another message file a class was built with, without a server or data folder. For unit tests. */
	public static PluginMessages bundled(Class<?> owner, String file) {
		return new PluginMessages(owner.getSimpleName(), file, null, Logger.getLogger(owner.getName()),
				name -> owner.getResourceAsStream("/" + name));
	}

	/** Every loaded message file, by plugin. */
	static Collection<PluginMessages> loaded() {
		return LOADED.values();
	}

	/** Reads the files again. A live file that cannot be read keeps the texts it had. */
	public void reload() {
		List<String> problems = new ArrayList<>();
		YamlConfiguration live = files.live();
		YamlConfiguration liveThemes = files.liveThemes();
		if (folder != null) {
			try {
				writeFiles();
			} catch (IOException failed) {
				problems.add(file + " could not be written: " + failed);
			}
			live = readLive(file, live, problems);
			liveThemes = readLive(THEMES, liveThemes, problems);
		}
		LayeredYaml themeFile = new LayeredYaml(THEMES, liveThemes, LayeredYaml.read(resources.apply(THEMES)));
		Map<String, Theme> themes = readThemes(themeFile);
		problems.addAll(themeFile.problems());
		checkEntries(jar, themes, problems);
		checkEntries(live, themes, problems);
		checkOverrides(live, problems);
		files = new Loaded(live, liveThemes, themes, List.copyOf(new LinkedHashSet<>(problems)));
		for (String problem : files.problems()) {
			logger.warning(problem);
		}
	}

	private YamlConfiguration readLive(String name, YamlConfiguration before, List<String> problems) {
		try {
			return LayeredYaml.read(folder.resolve(name));
		} catch (IOException | InvalidConfigurationException broken) {
			problems.add(name + " cannot be read, its changes were not applied: " + broken.getMessage());
			return before;
		}
	}

	private void writeFiles() throws IOException {
		Path live = folder.resolve(file);
		Files.createDirectories(live.getParent());
		String reference = live.getFileName().toString().replaceFirst("(\\.yml)?$", "-default.yml");
		if (Files.notExists(live)) {
			Files.writeString(live, liveHeader(reference));
		}
		try (InputStream shipped = resources.apply(file)) {
			String text = shipped == null ? "" : new String(shipped.readAllBytes(), StandardCharsets.UTF_8);
			Files.writeString(live.resolveSibling(reference), defaultHeader(live.getFileName().toString()) + text);
		}
	}

	private static String liveHeader(String reference) {
		return "# Texts this server changes. Every other text comes from the plugin.\n"
				+ "# Copy only the keys you want to change from " + reference + " (edits there do nothing).\n"
				+ "#\n"
				+ "# Quick examples:\n"
				+ "#   some.key: \"New wording with <val>{amount}</val> and <accent>highlight</accent>\"\n"
				+ "#   some.key: \"\"   # silence this message\n"
				+ "#   some.key:      # override wording, type, channel, or sound (also: subtitle, theme, prefix)\n"
				+ "#     text: \"New wording\"\n"
				+ "#     type: warning       # success, error, denied, warning, danger, info, tip, ...\n"
				+ "#     channel: action_bar # chat, action_bar, title, subtitle, boss_bar (or a list)\n"
				+ "#     sound: \"minecraft:block.bell.use 1.0 1.2\"   # or none\n"
				+ "#\n"
				+ "# Tags: <text>, <val>, <accent>, <hint>, <muted>, <success>, <warning>, <error>, <bar>, <bullet>\n"
				+ "# Also works: & codes, #hex, {placeholder}, and %placeholder%.\n"
				+ "# Full list: plugins/TLibs/message-style.yml\n"
				+ "# Commands: /tlibs messages reload | preview | check\n";
	}

	private static String defaultHeader(String liveName) {
		return "# Every text this version of the plugin ships, rewritten at each start.\n"
				+ "# Changes here do nothing: copy only the keys you want to change into " + liveName + ".\n"
				+ "#\n"
				+ "# Quick examples for " + liveName + " (keep the same key path as below):\n"
				+ "#   some.key: \"New wording with <val>{amount}</val> and <accent>highlight</accent>\"\n"
				+ "#   some.key: \"\"   # silence this message (stops sending it)\n"
				+ "#   some.key:      # override wording and/or settings field by field:\n"
				+ "#     text: \"New wording\"\n"
				+ "#     type: warning       # success, error, denied, warning, danger, info, tip,\n"
				+ "#                         # reward, progress, prompt, confirm, usage, list, broadcast, staff\n"
				+ "#     channel: action_bar # chat, action_bar, title, subtitle, boss_bar (or a list)\n"
				+ "#     sound: \"minecraft:block.bell.use 1.0 1.2\"   # \"<key> [volume] [pitch]\" or none\n"
				+ "#   # Other optional fields: subtitle, theme, prefix\n"
				+ "#\n"
				+ "# Common tags: <text>, <val>, <accent>, <hint>, <muted>, <success>, <warning>,\n"
				+ "#   <error>, <bar>, <bullet>\n"
				+ "# Also works: & codes, #hex, MiniMessage, {placeholder}, and %placeholder%.\n"
				+ "# Full tag/type list: plugins/TLibs/message-style.yml\n"
				+ "# Reload: /tlibs messages reload  |  Preview: /tlibs messages preview  |  Check: /tlibs messages check\n\n";
	}

	private static Map<String, Theme> readThemes(LayeredYaml yaml) {
		Map<String, Theme> themes = new HashMap<>();
		Function<Object, String> colour = value -> {
			String text = MessageStyle.colourText(value);
			return Look.isRawColour(text) ? text : null;
		};
		for (String name : yaml.names("themes")) {
			String path = "themes." + name;
			Map<String, Look> tags = new HashMap<>();
			for (String tag : yaml.names(path + ".tags")) {
				tags.put(tag.toLowerCase(Locale.ROOT), MessageStyle.look(yaml, colour, path + ".tags." + tag));
			}
			String id = name.toLowerCase(Locale.ROOT);
			themes.put(id, new Theme(id, MessageStyle.look(yaml, colour, path), Map.copyOf(tags)));
		}
		return themes;
	}

	/** Everything wrong with the files, as text for staff. */
	public List<String> problems() {
		return files.problems();
	}

	/** How many texts the live file changes. */
	int overrides() {
		return entries(files.live()).size();
	}

	String name() {
		return owner + (file.equals(MESSAGES) ? "" : " " + file);
	}

	private static void checkEntries(YamlConfiguration yaml, Map<String, Theme> themes, List<String> problems) {
		entries(yaml).forEach((key, entry) -> {
			problems.addAll(entry.problems(key));
			if (entry.theme() != null && !themes.containsKey(entry.theme().toLowerCase(Locale.ROOT))) {
				problems.add(key + ": there is no theme '" + entry.theme() + "'");
			}
		});
	}

	private void checkOverrides(YamlConfiguration live, List<String> problems) {
		Map<String, Entry> shipped = entries(jar);
		entries(live).forEach((key, entry) -> {
			Entry original = shipped.get(key);
			if (original == null) {
				problems.add(key + ": the plugin has no such text");
			} else if (entry.text() != null) {
				Matcher placeholder = PLACEHOLDER.matcher(entry.text());
				while (placeholder.find()) {
					if (!String.valueOf(original.text()).contains(placeholder.group())) {
						problems.add(key + ": the shipped text has no placeholder " + placeholder.group());
					}
				}
			}
		});
	}

	private static Map<String, Entry> entries(ConfigurationSection root) {
		Map<String, Entry> entries = new TreeMap<>();
		for (String key : root.getKeys(true)) {
			int dot = key.lastIndexOf('.');
			boolean field = dot > 0 && Entry.isEntry(root.getConfigurationSection(key.substring(0, dot)));
			ConfigurationSection section = root.getConfigurationSection(key);
			if (!field && (section == null || Entry.isEntry(section))) {
				entries.put(key, Entry.read(root, key));
			}
		}
		return entries;
	}

	/**
	 * A message by key.
	 *
	 * @param type its type, unless a message file gives the key another one
	 */
	public Message get(String key, MessageType type, Arg... args) {
		Loaded now = files;
		Entry live = Entry.read(now.live(), key);
		Entry shipped = Entry.read(jar, key);
		Entry entry = live.over(shipped);
		if (entry.text() == null && reported.add(key)) {
			logger.severe("There is no message '" + key + "' in " + file + ", so nothing was shown");
		}
		return message(key, entry.typeOr(type), entry, theme(now, live.theme(), shipped.theme()), args);
	}

	/** Sends a message by key. The same as {@code get(key, type, args).send(to)}. */
	public void send(CommandSender to, String key, MessageType type, Arg... args) {
		get(key, type, args).send(to);
	}

	/** A message whose text comes from somewhere else, such as a menu file. */
	public Message text(String text, MessageType type, Arg... args) {
		return message(text, type, new Entry(text, null, null, null, null, null, null), null, args);
	}

	/** Wording that is the same in every plugin. */
	public Message shared(SharedText text, Arg... args) {
		Entry entry = MessageStyle.current().text(text.path());
		return message(text.path(), entry.typeOr(MessageType.INFO), entry, null, args);
	}

	/** A shared menu button word: back, next, close, confirm, cancel, or click with the placeholder action. */
	public Message button(String id, Arg... args) {
		return message("buttons." + id, MessageType.INFO, MessageStyle.current().text("buttons." + id), null, args);
	}

	/** A button word in brackets that runs a command when clicked in chat. Put it in a message with {@link Arg#component}. */
	public Component chatButton(String id, String command) {
		Component word = button(id).component();
		return Component.text("[", word.color()).append(word).append(Component.text("]"))
				.clickEvent(ClickEvent.runCommand(command));
	}

	/** A theme from this plugin's {@code message-themes.yml}, or null. */
	public Theme theme(String id) {
		return files.themes().get(id.toLowerCase(Locale.ROOT));
	}

	/** Hides the boss bar that a message put up, before it disappears by itself. */
	public void hideBossBar(Player player, String key) {
		Message.delivery.hideBossBar(player, id(key));
	}

	private Message message(String key, MessageType type, Entry entry, Theme theme, Arg... args) {
		List<Arg> all = new ArrayList<>(List.of(args));
		all.add(Arg.text("plugin", owner));
		return Message.of(id(key), type, entry, theme, all);
	}

	private String id(String key) {
		return owner + "/" + file + ":" + key;
	}

	/** A theme the files name but do not declare leaves the text without any colour of its own. */
	private static Theme theme(Loaded files, String live, String shipped) {
		Theme unknown = null;
		for (String id : new String[] {live, shipped}) {
			if (id != null) {
				Theme theme = files.themes().get(id.toLowerCase(Locale.ROOT));
				if (theme != null) {
					return theme;
				}
				unknown = new Theme(id, Look.NONE, Map.of());
			}
		}
		return unknown;
	}
}
