package net.tfminecraft.tlibs;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

import net.tfminecraft.tlibs.armour.ArmorEquipEvent;
import net.tfminecraft.tlibs.armour.CosmeticHelmetListener;
import net.tfminecraft.tlibs.armour.FalseBreakRepair;
import net.tfminecraft.tlibs.armour.equipment.EquipmentAssetListener;
import net.tfminecraft.tlibs.armour.equipment.EquipmentAssets;
import net.tfminecraft.tlibs.armour.equipment.ItemsAdderEquipmentListener;
import net.tfminecraft.tlibs.command.TLibsCommand;
import net.tfminecraft.tlibs.config.RebuildConfig;
import net.tfminecraft.tlibs.config.SocketTierConfig;
import net.tfminecraft.tlibs.enums.APIType;
import net.tfminecraft.tlibs.feedback.MessageSystem;
import net.tfminecraft.tlibs.itemscan.ItemScanService;
import net.tfminecraft.tlibs.listener.FurnitureRepairListener;
import net.tfminecraft.tlibs.listener.LeftoverHologramSweep;
import net.tfminecraft.tlibs.mmoitem.GemApplyPrimer;
import net.tfminecraft.tlibs.mmoitem.MMOItemRebuildRegistrar;
import net.tfminecraft.tlibs.objects.TLibAPI;
import net.tfminecraft.tlibs.objects.api.BlockAPI;
import net.tfminecraft.tlibs.objects.api.ItemAPI;
import net.tfminecraft.tlibs.utils.RebuildDebug;

public class TLibs extends JavaPlugin {
	private static TLibs instance;
	private static final BlockAPI bApi = new BlockAPI();
	private static final ItemAPI iApi = new ItemAPI();
	private final RebuildConfig rebuildConfig = new RebuildConfig();
	private final SocketTierConfig socketTierConfig = new SocketTierConfig();
	private final TLibsCommand tlibsCommand = new TLibsCommand();
	private final MMOItemRebuildRegistrar rebuildRegistrar = new MMOItemRebuildRegistrar();
	private EquipmentAssets equipmentAssets;
	private EquipmentAssetListener equipmentListener;
	private FurnitureRepairListener furnitureRepairListener;
	private MessageSystem messageSystem;

	@Override
	public void onEnable() {
		instance = this;
		Bukkit.getLogger().info("[TLibs] Initializing...");
		equipmentAssets = new EquipmentAssets(getLogger());

		messageSystem = MessageSystem.start(this);
		saveDefaultConfig();
		reloadPluginConfig();
		initializeAPIs();
		ItemScanService.start(this);
		ItemScanService.get().subscribe(new FalseBreakRepair());
		GemApplyPrimer.init(this);
		ArmorEquipEvent.registerListener(this);
		Bukkit.getPluginManager().registerEvents(new CosmeticHelmetListener(), this);
		furnitureRepairListener = new FurnitureRepairListener(getLogger());
		Bukkit.getPluginManager().registerEvents(furnitureRepairListener, this);
		furnitureRepairListener.sweepLoaded();
		LeftoverHologramSweep hologramSweep = new LeftoverHologramSweep(getLogger());
		Bukkit.getPluginManager().registerEvents(hologramSweep, this);
		hologramSweep.sweepLoaded();
		registerEquipmentAssets();
		registerRebuildBridge();
		RebuildDebug.logAlways("startup complete bridgeRegistered=" + rebuildRegistrar.isRegistered());

		var tlibsCmd = getCommand("tlibs");
		if (tlibsCmd != null) {
			tlibsCmd.setExecutor(tlibsCommand);
			tlibsCmd.setTabCompleter(tlibsCommand);
		}

		Bukkit.getLogger().info("[TLibs] Complete!");
	}

	@Override
	public void onDisable() {
		if (ItemScanService.get() != null) {
			ItemScanService.get().stop();
		}
	}

	private void registerEquipmentAssets() {
		equipmentListener = new EquipmentAssetListener(this, equipmentAssets);
		Bukkit.getPluginManager().registerEvents(equipmentListener, this);
		if (Bukkit.getPluginManager().getPlugin("ItemsAdder") != null) {
			Bukkit.getPluginManager().registerEvents(
					new ItemsAdderEquipmentListener(this, equipmentAssets, equipmentListener), this);
		}
	}

	private void registerRebuildBridge() {
		getServer().getPluginManager().registerEvents(rebuildRegistrar, this);
		rebuildRegistrar.tryRegister();
	}

	public void reloadPluginConfig() {
		reloadConfig();
		rebuildConfig.reload(getConfig());
		socketTierConfig.reload(getConfig());
		FurnitureRepairListener.HIDE_ITEMSADDER_FURNITURE_STANDS =
				getConfig().getBoolean("furniture-repair.hide-itemsadder-nametags", true);
		if (furnitureRepairListener != null) {
			furnitureRepairListener.sweepLoaded();
		}
		equipmentAssets.reload(getConfig(), getDataFolder().toPath().toAbsolutePath().getParent());
		// Worn armour keeps an asset that was just switched off (or gains a new one) until it is resynchronised.
		if (equipmentListener != null) {
			equipmentListener.resyncAll();
		}
		RebuildDebug.logAlways("config reloaded enabled=" + rebuildConfig.isEnabled()
				+ " debug-nbt=" + rebuildConfig.debugNbt()
				+ " tiered-sockets=" + socketTierConfig.isEnabled());
		rebuildRegistrar.tryRegister();
	}

	private void initializeAPIs() {
		bApi.setup(getServer());
		iApi.setup(getServer());
	}

	@Deprecated
	public static TLibAPI getApiInstance(APIType t) {
        return switch (t) {
            case ITEM_API -> iApi;
            case BLOCK_API -> bApi;
        };
	}

	public static TLibs getInstance() {
		return instance;
	}

	public static RebuildConfig getRebuildConfig() {
		return instance.rebuildConfig;
	}

	public static SocketTierConfig getSocketTierConfig() {
		return instance.socketTierConfig;
	}

	public EquipmentAssets getEquipmentAssets() {
		return equipmentAssets;
	}

	public EquipmentAssetListener getEquipmentListener() {
		return equipmentListener;
	}

	public MessageSystem getMessageSystem() {
		return messageSystem;
	}

	public static ItemAPI getItemAPI() {
		return iApi;
	}

	public static BlockAPI getBlockAPI() {
		return bApi;
	}
}
