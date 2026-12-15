package net.tfminecraft.tlibs.feedback;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/** Starts the shared messages and runs {@code /tlibs messages}. */
public final class MessageSystem {
	private static final int STATE_TICKS = 60;
	private static final int PROBLEMS_SHOWN = 10;
	private static final List<String> COMMANDS = List.of("reload", "preview", "check");
	private static final List<String> STATES = List.of("denied", "working", "waiting", "ready", "danger");

	private final Path folder;
	private final Logger logger;
	private final ServerDelivery.Scheduler scheduler;
	private final PluginMessages messages;
	private List<String> styleProblems;

	private MessageSystem(Plugin plugin, ServerDelivery.Scheduler scheduler) {
		this.folder = plugin.getDataFolder().toPath();
		this.logger = plugin.getLogger();
		this.scheduler = scheduler;
		loadStyle();
		messages = PluginMessages.load(plugin);
	}

	private void loadStyle() {
		styleProblems = MessageStyle.load(folder);
		styleProblems.forEach(logger::warning);
	}

	/** Reads the style and starts sending messages to real players. */
	public static MessageSystem start(Plugin plugin) {
		ServerDelivery.Scheduler scheduler = (task, ticks) -> {
			if (plugin.isEnabled()) {
				Bukkit.getScheduler().runTaskLater(plugin, task, ticks);
			}
		};
		Message.delivery = new ServerDelivery(scheduler, System::currentTimeMillis);
		Bukkit.getPluginManager().registerEvents(new PreviewMenu.ClickGuard(), plugin);
		return new MessageSystem(plugin, scheduler);
	}

	/** Runs {@code /tlibs messages} with the words after it. The caller has checked the permission. */
	public void command(CommandSender sender, List<String> args) {
		String command = args.isEmpty() ? "" : args.get(0).toLowerCase(Locale.ROOT);
		switch (command) {
			case "reload" -> {
				loadStyle();
				PluginMessages.loaded().forEach(PluginMessages::reload);
				messages.shared(SharedText.RELOADED).send(sender);
				check(sender, false);
			}
			case "check" -> check(sender, true);
			case "preview" -> preview(sender, args.size() > 1 ? args.get(1).toLowerCase(Locale.ROOT) : "");
			default -> messages.send(sender, "command.usage", MessageType.USAGE);
		}
	}

	/** Tab completion for the words after {@code /tlibs messages}. */
	public static List<String> complete(List<String> args) {
		List<String> options = new ArrayList<>();
		if (args.size() == 1) {
			options.addAll(COMMANDS);
		} else if (args.size() == 2 && args.get(0).equalsIgnoreCase("preview")) {
			for (MessageType type : MessageType.values()) {
				options.add(type.id());
			}
			options.addAll(List.of("states", "ranks", "theme", "menu"));
		}
		String typed = args.get(args.size() - 1).toLowerCase(Locale.ROOT);
		options.removeIf(option -> !option.startsWith(typed));
		return options;
	}

	/** Lists the problems of every file, or only the files that have any. */
	private void check(CommandSender to, boolean all) {
		report(to, all, styleProblems, messages.get("check.style", MessageType.STAFF, Arg.text("count", styleProblems.size())));
		for (PluginMessages file : PluginMessages.loaded()) {
			List<String> problems = file.problems();
			report(to, all, problems, messages.get("check.file", MessageType.STAFF, Arg.text("name", file.name()),
					Arg.text("changes", file.overrides()), Arg.text("count", problems.size())));
		}
	}

	private void report(CommandSender to, boolean all, List<String> problems, Message summary) {
		if (!all && problems.isEmpty()) {
			return;
		}
		summary.send(to);
		for (String problem : problems.subList(0, Math.min(problems.size(), PROBLEMS_SHOWN))) {
			messages.send(to, "check.problem", MessageType.LIST, Arg.text("problem", problem));
		}
		if (problems.size() > PROBLEMS_SHOWN) {
			messages.send(to, "check.more", MessageType.LIST, Arg.text("count", problems.size() - PROBLEMS_SHOWN));
		}
	}

	private void preview(CommandSender to, String name) {
		MessageType type = MessageType.byId(name);
		if (type != null) {
			sample(type).withProgress(0.5).send(to);
			if (type == MessageType.BROADCAST) {
				broadcastWithTopic().send(to);
			}
			return;
		}
		switch (name) {
			case "" -> {
				for (MessageType each : MessageType.values()) {
					inChat(to, each.id(), sample(each));
				}
				inChat(to, "broadcast with a topic", broadcastWithTopic());
				previewStates(to);
				previewRanks(to);
				previewTheme(to);
				inChat(to, "old codes", messages.get("preview.legacy", MessageType.INFO));
				sample(MessageType.DANGER).send(to);
				sample(MessageType.PROGRESS).on(Channel.BOSS_BAR).withProgress(0.5).send(to);
				later(to, STATES.size() * STATE_TICKS, () -> previewMenu(to));
			}
			case "states" -> previewStates(to);
			case "ranks" -> previewRanks(to);
			case "theme" -> previewTheme(to);
			case "menu" -> previewMenu(to);
			default -> messages.send(to, "command.unknown-sample", MessageType.ERROR, Arg.text("name", name));
		}
	}

	private Message broadcastWithTopic() {
		return messages.get("preview.broadcast-topic", MessageType.BROADCAST);
	}

	private Message sample(MessageType type) {
		return messages.get("preview.types." + type.id(), type,
				Arg.component("confirm", messages.chatButton("confirm", "/tlibs messages preview success")),
				Arg.component("cancel", messages.chatButton("cancel", "/tlibs messages preview error")));
	}

	/** A sample as a chat line, whatever its own place on the screen is. */
	private void inChat(CommandSender to, String label, Message sample) {
		messages.get("preview.line", MessageType.INFO, Arg.text("label", label), Arg.component("sample", sample.chat()))
				.send(to);
	}

	/** The action bar states in chat, and one after the other where they belong. */
	private void previewStates(CommandSender to) {
		for (int i = 0; i < STATES.size(); i++) {
			Message state = messages.get("preview.states." + STATES.get(i), MessageType.PROGRESS);
			inChat(to, "action bar, " + STATES.get(i), state);
			later(to, i * STATE_TICKS, () -> state.on(Channel.ACTION_BAR).send(to));
		}
	}

	private void previewRanks(CommandSender to) {
		for (Map.Entry<String, Look> rank : MessageStyle.current().ranks().entrySet()) {
			String name = rank.getKey().substring(0, 1).toUpperCase(Locale.ROOT) + rank.getKey().substring(1);
			inChat(to, "rank", messages.text("<rank-" + rank.getKey() + ">[" + name + "]", MessageType.INFO));
		}
	}

	private void previewTheme(CommandSender to) {
		inChat(to, "theme", messages.get("preview.theme.narration", MessageType.INFO));
		inChat(to, "theme", messages.get("preview.theme.first", MessageType.INFO));
		Message last = messages.get("preview.theme.last", MessageType.INFO);
		inChat(to, "theme", last.withTheme(last.theme().withColour("gradient:#5C0F0F:#2E0606")));
	}

	private void previewMenu(CommandSender to) {
		Message title = messages.get("preview.menu.title", MessageType.INFO).onLightBackground();
		if (to instanceof Player player) {
			PreviewMenu.open(player, title, messages);
		} else {
			inChat(to, "menu title", title);
		}
	}

	/** Runs a step of the preview later, unless the player has left. The console gets it at once. */
	private void later(CommandSender to, int ticks, Runnable step) {
		if (ticks == 0 || !(to instanceof Player player)) {
			step.run();
			return;
		}
		scheduler.later(() -> {
			if (player.isOnline()) {
				step.run();
			}
		}, ticks);
	}
}
