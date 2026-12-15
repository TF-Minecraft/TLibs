package net.tfminecraft.tlibs.feedback;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** Puts messages on a screen. {@link SentMessages} replaces it in tests. */
interface MessageDelivery {
	void deliver(CommandSender to, Message message);

	void hideBossBar(Player player, String id);
}
