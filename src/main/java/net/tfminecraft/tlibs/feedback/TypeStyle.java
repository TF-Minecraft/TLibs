package net.tfminecraft.tlibs.feedback;

import java.util.Set;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.title.Title;

/** Everything {@code message-style.yml} says about one message type. Lengths are in ticks. */
public record TypeStyle(Look look, String prefix, Set<Channel> channels, SoundSpec soundSpec, Title.Times titleTimes,
		int actionBarPriority, int actionBarLength, BossBar.Color bossBarColour, BossBar.Overlay bossBarStyle,
		int bossBarLength, int repeat) {
}
