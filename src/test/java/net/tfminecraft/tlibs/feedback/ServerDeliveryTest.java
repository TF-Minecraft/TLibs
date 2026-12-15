package net.tfminecraft.tlibs.feedback;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import io.lumine.mythic.lib.api.player.MMOPlayerData;
import io.lumine.mythic.lib.message.actionbar.ActionBarHandler;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;

class ServerDeliveryTest {
	private final PluginMessages messages = PluginMessages.bundled(ServerDeliveryTest.class);
	private final AtomicLong clock = new AtomicLong();
	private final List<Runnable> timers = new ArrayList<>();
	private final Player player = mock(Player.class);
	private final MessageDelivery before = Message.delivery;

	@BeforeEach
	void start() {
		when(player.getUniqueId()).thenReturn(UUID.randomUUID());
		Message.delivery = new ServerDelivery((task, ticks) -> timers.add(task), clock::get);
	}

	@AfterEach
	void restore() {
		Message.delivery = before;
	}

	private Message text(String text, MessageType type) {
		return messages.text(text, type);
	}

	@Test
	void chatHasThePrefixAndSoundOfItsType() {
		Message tip = text("Sneak.", MessageType.TIP);
		tip.send(player);
		verify(player).sendMessage(tip.chat());
		verify(player, never()).playSound(any(Sound.class), any(Sound.Emitter.class));
		text("No.", MessageType.ERROR).send(player);
		verify(player).playSound(any(Sound.class), any(Sound.Emitter.class));
		CommandSender console = mock(CommandSender.class);
		Message denied = text("No.", MessageType.DENIED);
		denied.send(console);
		verify(console).sendMessage(denied.chat());
		text("", MessageType.INFO).send(console);
		verifyNoMoreInteractions(console);
	}

	@Test
	void sameMessageIsNotRepeatedTooSoon() {
		text("One", MessageType.ERROR).send(player);
		text("One", MessageType.ERROR).send(player);
		text("Two", MessageType.ERROR).send(player);
		verify(player, times(2)).sendMessage(any(Component.class));
		clock.set(500);
		text("One", MessageType.ERROR).send(player);
		verify(player, times(3)).sendMessage(any(Component.class));
	}

	@Test
	void changedSubtitleIsNotARepeat() {
		Message title = messages.get("preview.types.danger", MessageType.DANGER).on(Channel.TITLE);
		Message changing = Message.of("x", MessageType.ERROR, new Entry("Working", "{step}", null, null, null, "title", null), null, List.of(Arg.text("step", 1)));
		Message next = Message.of("x", MessageType.ERROR, new Entry("Working", "{step}", null, null, null, "title", null), null, List.of(Arg.text("step", 2)));
		changing.send(player);
		changing.send(player);
		next.send(player);
		title.send(player);
		verify(player, times(3)).showTitle(any(Title.class));
	}

	@Test
	void refusedActionBarCanBeTriedAgainAtOnce() {
		Message denied = text("Locked", MessageType.DENIED);
		try (var data = mockStatic(MMOPlayerData.class)) {
			MMOPlayerData tracked = mock(MMOPlayerData.class);
			ActionBarHandler bar = mock(ActionBarHandler.class);
			when(tracked.getActionBar()).thenReturn(bar);
			data.when(() -> MMOPlayerData.getOrNull(player.getUniqueId())).thenReturn(tracked);
			denied.send(player);
			verify(player, never()).sendActionBar(any(Component.class));
			when(bar.show(30, 40L, (String) null)).thenReturn(true);
			denied.send(player);
			denied.send(player);
			verify(player, times(1)).sendActionBar(any(Component.class));
		}
	}

	@Test
	void actionBarGoesThroughMythicLibWhenItTracksThePlayer() {
		Message one = text("One", MessageType.PROGRESS);
		try (var data = mockStatic(MMOPlayerData.class)) {
			one.send(player);
			verify(player, times(1)).sendActionBar(one.component());
			MMOPlayerData tracked = mock(MMOPlayerData.class);
			ActionBarHandler bar = mock(ActionBarHandler.class);
			when(tracked.getActionBar()).thenReturn(bar);
			data.when(() -> MMOPlayerData.getOrNull(player.getUniqueId())).thenReturn(tracked);
			one.send(player);
			verify(bar).show(30, 40L, (String) null);
			verify(player, times(1)).sendActionBar(one.component());
			when(bar.show(30, 40L, (String) null)).thenReturn(true);
			one.send(player);
			verify(player, times(2)).sendActionBar(one.component());
			data.when(() -> MMOPlayerData.getOrNull(player.getUniqueId())).thenThrow(new NoClassDefFoundError());
			one.send(player);
			verify(player, times(3)).sendActionBar(one.component());
		}
	}

	@Test
	void titlesCarryTheirSubtitle() {
		Message danger = messages.get("preview.types.danger", MessageType.DANGER);
		danger.send(player);
		ArgumentCaptor<Title> title = ArgumentCaptor.forClass(Title.class);
		verify(player).showTitle(title.capture());
		assertEquals(danger.component(), title.getValue().title());
		assertEquals(danger.subtitle(), title.getValue().subtitle());
		assertNotEquals(Component.empty(), danger.subtitle());
		danger.on(Channel.TITLE, Channel.SUBTITLE).withTheme(new Theme("x", Look.NONE, java.util.Map.of())).send(player);
		verify(player, times(2)).showTitle(any(Title.class));
		Message below = text("Below", MessageType.INFO).on(Channel.SUBTITLE);
		below.send(player);
		verify(player).showTitle(Title.title(Component.empty(), below.component(), below.style().titleTimes()));
	}

	@Test
	void bossBarIsUpdatedInPlaceAndHiddenAfterTheLastUpdate() {
		Message first = messages.get("preview.types.progress", MessageType.PROGRESS).on(Channel.BOSS_BAR);
		first.withProgress(0.25).send(player);
		first.withProgress(7).send(player);
		ArgumentCaptor<BossBar> bars = ArgumentCaptor.forClass(BossBar.class);
		verify(player, times(2)).showBossBar(bars.capture());
		assertSame(bars.getAllValues().get(0), bars.getAllValues().get(1));
		assertEquals(1f, bars.getValue().progress());
		timers.get(0).run();
		verify(player, never()).hideBossBar(any(BossBar.class));
		timers.get(1).run();
		verify(player).hideBossBar(bars.getValue());
		first.send(player);
		messages.hideBossBar(player, "preview.types.progress");
		messages.hideBossBar(player, "preview.types.progress");
		verify(player, times(2)).hideBossBar(any(BossBar.class));
	}
}
