package net.tfminecraft.tlibs.feedback;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import io.lumine.mythic.lib.api.player.MMOPlayerData;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;

/** Sends messages to real players. Anyone else, such as the console, only gets chat. */
final class ServerDelivery implements MessageDelivery {

	/** Runs a task after a number of ticks. */
	interface Scheduler {
		void later(Runnable task, int ticks);
	}

	private record Repeat(UUID player, String id, Component text) {
	}

	private record BarKey(UUID player, String id) {
	}

	/** A shown bar. The token tells one showing from the next, so an old timer cannot hide a newer one. */
	private record ShownBar(BossBar bar, Object token) {
	}

	private final Scheduler scheduler;
	private final LongSupplier clock;
	private final Map<Repeat, Long> recent = new ConcurrentHashMap<>();
	private final Map<BarKey, ShownBar> bars = new ConcurrentHashMap<>();

	ServerDelivery(Scheduler scheduler, LongSupplier clock) {
		this.scheduler = scheduler;
		this.clock = clock;
	}

	@Override
	public void deliver(CommandSender to, Message message) {
		if (message.isEmpty()) {
			return;
		}
		if (!(to instanceof Player player)) {
			to.sendMessage(message.chat());
			return;
		}
		Component text = message.component();
		TypeStyle style = message.style();
		if (isRepeat(player, message.id(), text, style.repeat())) {
			return;
		}
		Sound sound = message.sound();
		if (sound != null) {
			player.playSound(sound, Sound.Emitter.self());
		}
		for (Channel channel : message.channels()) {
			switch (channel) {
				case CHAT -> player.sendMessage(message.chat());
				case ACTION_BAR -> {
					if (reserveActionBar(player, style.actionBarPriority(), style.actionBarLength())) {
						player.sendActionBar(text);
					}
				}
				case TITLE -> player.showTitle(Title.title(text, message.subtitle(), style.titleTimes()));
				case SUBTITLE -> {
					if (!message.channels().contains(Channel.TITLE)) { // the title already brought its own subtitle
						player.showTitle(Title.title(Component.empty(), text, style.titleTimes()));
					}
				}
				case BOSS_BAR -> showBossBar(player, message, text, style);
			}
		}
	}

	private boolean isRepeat(Player player, String id, Component text, int ticks) {
		if (ticks == 0) {
			return false;
		}
		long now = clock.getAsLong();
		recent.values().removeIf(until -> until <= now);
		return recent.putIfAbsent(new Repeat(player.getUniqueId(), id, text), now + ticks * 50L) != null;
	}

	/**
	 * MMOCore redraws its own bar twice a second and would hide ours, so MythicLib has to hold it back first.
	 *
	 * @return false when something more important is on the bar
	 */
	private static boolean reserveActionBar(Player player, int priority, int length) {
		try {
			return MythicLibBar.reserve(player, priority, length);
		} catch (LinkageError noMythicLib) {
			return true;
		}
	}

	/** Apart, so nothing here needs MythicLib until an action bar message is sent. */
	private static final class MythicLibBar {
		static boolean reserve(Player player, int priority, int length) {
			MMOPlayerData data = MMOPlayerData.getOrNull(player.getUniqueId());
			return data == null || data.getActionBar().show(priority, (long) length, (String) null);
		}
	}

	private void showBossBar(Player player, Message message, Component text, TypeStyle style) {
		BarKey key = new BarKey(player.getUniqueId(), message.id());
		ShownBar shown = bars.compute(key, (same, old) -> {
			BossBar bar = old == null ? BossBar.bossBar(text, message.progress(), style.bossBarColour(), style.bossBarStyle())
					: old.bar().name(text).progress(message.progress()).color(style.bossBarColour()).overlay(style.bossBarStyle());
			return new ShownBar(bar, new Object());
		});
		player.showBossBar(shown.bar());
		if (style.bossBarLength() > 0) {
			scheduler.later(() -> {
				if (bars.remove(key, shown)) {
					player.hideBossBar(shown.bar());
				}
			}, style.bossBarLength());
		}
	}

	@Override
	public void hideBossBar(Player player, String id) {
		ShownBar shown = bars.remove(new BarKey(player.getUniqueId(), id));
		if (shown != null) {
			player.hideBossBar(shown.bar());
		}
	}
}
