package net.tfminecraft.tlibs.listener;

import java.util.Collection;
import java.util.logging.Logger;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.EntitiesLoadEvent;

public class FurnitureRepairListener implements Listener {

    public static boolean HIDE_ITEMSADDER_FURNITURE_STANDS = true;

    private final Logger logger;

    public FurnitureRepairListener(Logger logger) {
        this.logger = logger;
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        if (!HIDE_ITEMSADDER_FURNITURE_STANDS) return;

        int hidden = repair(event.getEntities());
        if (hidden > 0) {
            Chunk chunk = event.getChunk();
            logger.info("Hid " + hidden + " visible ItemsAdder_furniture nametag(s) in "
                    + chunk.getWorld().getName() + " chunk " + chunk.getX() + "," + chunk.getZ() + ".");
        }
    }

    /** One pass over chunks whose entities are already loaded. */
    public void sweepLoaded() {
        if (!HIDE_ITEMSADDER_FURNITURE_STANDS) return;

        int hidden = 0;
        for (World world : Bukkit.getWorlds()) {
            hidden += repair(world.getEntitiesByClass(ArmorStand.class));
        }
        if (hidden > 0) {
            logger.info("Hid " + hidden + " visible ItemsAdder_furniture nametag(s) in loaded worlds.");
        }
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    static int repair(Collection<? extends Entity> entities) {
        int hidden = 0;
        for (Entity entity : entities) {
            if (!(entity instanceof ArmorStand armorStand)) continue;
            if (!armorStand.isCustomNameVisible()) continue;
            if ("ItemsAdder_furniture".equals(armorStand.getCustomName())) {
                armorStand.setCustomNameVisible(false);
                hidden++;
            }
        }
        return hidden;
    }
}
