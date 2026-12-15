package net.tfminecraft.tlibs.feedback;

import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/** The sample menu of the preview: a title on the light background and the shared button words. */
final class PreviewMenu implements InventoryHolder {
	private static final List<String> BUTTONS = List.of("back", "next", "close", "confirm", "cancel", "click");

	private final Inventory inventory;

	private PreviewMenu(Message title, PluginMessages messages) {
		inventory = Bukkit.createInventory(this, 9, title.component());
		for (String button : BUTTONS) {
			ItemStack item = new ItemStack(Material.PAPER);
			Message name = messages.button(button, Arg.text("action", messages.get("preview.menu.open", MessageType.INFO).plain()));
			item.editMeta(meta -> meta.displayName(name.item()));
			inventory.addItem(item);
		}
	}

	static void open(Player player, Message title, PluginMessages messages) {
		player.openInventory(new PreviewMenu(title, messages).getInventory());
	}

	@Override
	public Inventory getInventory() {
		return inventory;
	}

	/** Keeps the sample items in the menu, and the player's own items out of it. */
	static final class ClickGuard implements Listener {
		@EventHandler
		public void onClick(InventoryClickEvent event) {
			if (event.getView().getTopInventory().getHolder() instanceof PreviewMenu) {
				event.setCancelled(true);
			}
		}

		@EventHandler
		public void onDrag(InventoryDragEvent event) {
			if (event.getView().getTopInventory().getHolder() instanceof PreviewMenu) {
				event.setCancelled(true);
			}
		}
	}
}
