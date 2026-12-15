package net.tfminecraft.tlibs.feedback;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.bukkit.Material;
import org.bukkit.event.HandlerList;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.tfminecraft.tlibs.TLibs;
import net.tfminecraft.tlibs.itemscan.ItemScanService;

class MessageSystemTest {
	private final MessageDelivery before = Message.delivery;
	private ServerMock server;
	private TLibs plugin;
	private PlayerMock player;

	@BeforeEach
	void start() {
		server = MockBukkit.mock();
		plugin = MockBukkit.load(TLibs.class);
		// MockBukkit cannot look up the holder the item scan asks for when a menu opens.
		ItemScanService.get().stop();
		HandlerList.unregisterAll(plugin);
		server.getPluginManager().registerEvents(new PreviewMenu.ClickGuard(), plugin);
		player = server.addPlayer();
		player.setOp(true);
	}

	@AfterEach
	void stop() throws Exception {
		Files.writeString(file("message-style.yml"), "");
		MessageStyle.load(plugin.getDataFolder().toPath());
		MockBukkit.unmock();
		Message.delivery = before;
	}

	private Path file(String name) {
		return plugin.getDataFolder().toPath().resolve(name);
	}

	private List<String> chat(org.bukkit.command.CommandSender to, String command) {
		List<String> lines = new ArrayList<>();
		server.dispatchCommand(to, command);
		Component line;
		while ((line = to == player ? player.nextComponentMessage() : server.getConsoleSender().nextComponentMessage()) != null) {
			lines.add(PlainTextComponentSerializer.plainText().serialize(line));
		}
		return lines;
	}

	private List<String> chat(String command) {
		return chat(player, command);
	}

	@Test
	void reloadAppliesTheStyleAndListsMistakes() throws Exception {
		assertEquals(List.of("[TLibs] Settings reloaded."), chat("tlibs messages reload"));
		Files.writeString(file("message-style.yml"), "palette: { success: gold, error: nope }");
		Files.writeString(file("messages.yml"), "a: 1\nb: 1\nc: 1\nd: 1\ne: 1\nf: 1\ng: 1\nh: 1\ni: 1\nj: 1\nk: 1\nl: 1");
		List<String> reply = chat("tlibs messages reload");
		assertEquals("gold", MessageStyle.current().palette(false).get("success"));
		assertEquals("[TLibs] message-style.yml: problems 1", reply.get(1));
		assertEquals("■ message-style.yml: palette.error: cannot use 'nope'", reply.get(2));
		assertEquals("[TLibs] TLibs: changed texts 12, problems 12", reply.get(3));
		assertEquals("■ 2 more in the server log", reply.get(14));
	}

	@Test
	void checkUsageAndCompletion() {
		assertEquals(List.of("[TLibs] message-style.yml: problems 0"), chat("tlibs messages check").subList(0, 1));
		assertTrue(chat("tlibs messages").get(0).startsWith("/tlibs messages reload - "));
		assertEquals(List.of("There is no sample called x."), chat("tlibs messages preview x"));
		assertEquals(List.of("messages"), server.getCommandTabComplete(player, "tlibs mess"));
		assertEquals(List.of("preview"), server.getCommandTabComplete(player, "tlibs messages p"));
		assertEquals(List.of("danger"), server.getCommandTabComplete(player, "tlibs messages preview da"));
		assertEquals(List.of(), server.getCommandTabComplete(player, "tlibs messages check d"));
		player.setOp(false);
		assertEquals(List.of(), server.getCommandTabComplete(player, "tlibs messages p"));
	}

	@Test
	void previewShowsEverySample() {
		List<String> lines = chat("tlibs messages preview");
		for (MessageType type : MessageType.values()) {
			assertTrue(lines.stream().anyMatch(line -> line.startsWith(type.id() + ": ")), type.id());
		}
		assertTrue(lines.contains("tip: TIP: Sneak to walk past without a sound."), lines.toString());
		assertTrue(lines.contains("broadcast: Riverhold has opened its gates."), lines.toString());
		assertTrue(lines.contains("broadcast with a topic: [War] Riverhold is under attack."), lines.toString());
		assertTrue(lines.contains("confirm: Trade with Aldric? [Confirm] [Cancel]"), lines.toString());
		assertTrue(lines.contains("action bar, waiting: Ready in 12s"), lines.toString());
		assertEquals(7, lines.stream().filter(line -> line.startsWith("rank: [")).count());
		assertEquals(3, lines.stream().filter(line -> line.startsWith("theme: ")).count());
		assertEquals("Locked | You need a key", actionBar());
		server.getScheduler().performTicks(60);
		assertEquals("Reloading | 3/6", actionBar());
		server.getScheduler().performTicks(240);
		assertInstanceOf(PreviewMenu.class, player.getOpenInventory().getTopInventory().getHolder());
	}

	private String actionBar() {
		return PlainTextComponentSerializer.plainText().serialize(player.nextActionBar());
	}

	@Test
	void singleSamplesUseTheirOwnPlace() {
		assertEquals(List.of("Riverhold has opened its gates.", "[War] Riverhold is under attack."), chat("tlibs messages preview broadcast"));
		assertEquals(List.of(), chat("tlibs messages preview denied"));
		assertEquals("Locked | You need a key", actionBar());
		assertEquals(5, chat("tlibs messages preview states").size());
		assertEquals(7, chat("tlibs messages preview ranks").size());
		assertEquals(3, chat("tlibs messages preview theme").size());
		assertEquals(List.of("menu title: Sample menu | Riverhold"), chat(server.getConsoleSender(), "tlibs messages preview menu"));
		assertTrue(chat(server.getConsoleSender(), "tlibs messages preview states").contains("Steady | Release to fire"));
	}

	@Test
	void previewStopsWhenThePlayerLeavesOrTheServerStops() {
		chat("tlibs messages preview states");
		actionBar();
		player.disconnect();
		server.getScheduler().performTicks(300);
		assertNull(player.nextActionBar());
		server.getPluginManager().disablePlugin(plugin);
		assertDoesNotThrow(() -> plugin.getMessageSystem().command(player, List.of("preview", "states")));
	}

	@Test
	void sampleMenuItemsStayInTheMenu() {
		chat("tlibs messages preview menu");
		var view = player.getOpenInventory();
		assertEquals("Back", PlainTextComponentSerializer.plainText().serialize(view.getTopInventory().getItem(0).getItemMeta().displayName()));
		InventoryClickEvent click = new InventoryClickEvent(view, InventoryType.SlotType.CONTAINER, 0, ClickType.LEFT, InventoryAction.PICKUP_ALL);
		InventoryDragEvent drag = new InventoryDragEvent(view, null, new ItemStack(Material.DIRT), false, java.util.Map.of(0, new ItemStack(Material.DIRT)));
		server.getPluginManager().callEvent(click);
		server.getPluginManager().callEvent(drag);
		assertTrue(click.isCancelled() && drag.isCancelled());
		player.closeInventory();
		var own = player.openInventory(server.createInventory(null, 9));
		InventoryClickEvent other = new InventoryClickEvent(own, InventoryType.SlotType.CONTAINER, 0, ClickType.LEFT, InventoryAction.PICKUP_ALL);
		InventoryDragEvent otherDrag = new InventoryDragEvent(own, null, new ItemStack(Material.DIRT), false, java.util.Map.of(0, new ItemStack(Material.DIRT)));
		server.getPluginManager().callEvent(other);
		server.getPluginManager().callEvent(otherDrag);
		assertFalse(other.isCancelled() || otherDrag.isCancelled());
	}
}
