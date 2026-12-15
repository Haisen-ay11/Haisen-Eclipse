package com.server.lagreducer;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Silent Paper server lag reducer: never broadcasts chat messages or announcements.
 */
public final class PaperLagReducerPlugin extends JavaPlugin {

    private BukkitTask monitorTask;

    private double msptTrigger;
    private double msptRecover;

    private boolean viewDistanceEnabled;
    private int minViewDistance;
    private int maxViewDistance;
    private int minSimulationDistance;
    private int maxSimulationDistance;

    private boolean cleanupEnabled;
    private int maxDroppedItemsPerWorld;
    private int maxMobsPerChunk;
    private boolean unloadUnusedChunks;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadValues();

        // Check server tick time every 5 seconds (100 ticks) silently
        this.monitorTask = Bukkit.getScheduler().runTaskTimer(this, this::runOptimizationPass, 100L, 100L);

        Command cmd = new Command("lagreducer", "Inspect or reload silent PaperLagReducer", "/lagreducer <status|clean|reload>", List.of("plr")) {
            @Override
            public boolean execute(@NotNull CommandSender sender, @NotNull String label, @NotNull String[] args) {
                if (!sender.hasPermission("paperlagreducer.admin")) {
                    sender.sendMessage(Component.text("Denied.", NamedTextColor.RED));
                    return true;
                }
                if (args.length == 0) {
                    sender.sendMessage(Component.text("/lagreducer <status|clean|reload>", NamedTextColor.YELLOW));
                    return true;
                }
                switch (args[0].toLowerCase()) {
                    case "status" -> {
                        double mspt = Bukkit.getServer().getAverageTickTime();
                        sender.sendMessage(Component.text("MSPT: " + String.format("%.2f", mspt) + "ms | Trigger: " + msptTrigger + "ms", NamedTextColor.AQUA));
                    }
                    case "clean" -> {
                        int removed = cleanWorlds(true);
                        sender.sendMessage(Component.text("Cleaned " + removed + " excess entities.", NamedTextColor.GREEN));
                    }
                    case "reload" -> {
                        reloadConfig();
                        loadValues();
                        sender.sendMessage(Component.text("Reloaded PaperLagReducer config.", NamedTextColor.GREEN));
                    }
                    default -> sender.sendMessage(Component.text("/lagreducer <status|clean|reload>", NamedTextColor.YELLOW));
                }
                return true;
            }
        };
        cmd.setPermission("paperlagreducer.admin");
        getServer().getCommandMap().register("paperlagreducer", cmd);
    }

    @Override
    public void onDisable() {
        if (monitorTask != null) {
            monitorTask.cancel();
            monitorTask = null;
        }
    }

    private void loadValues() {
        this.msptTrigger = getConfig().getDouble("mspt-trigger", 38.0);
        this.msptRecover = getConfig().getDouble("mspt-recover", 30.0);

        this.viewDistanceEnabled = getConfig().getBoolean("view-distance.enabled", true);
        this.minViewDistance = Math.max(2, getConfig().getInt("view-distance.min-view-distance", 5));
        this.maxViewDistance = Math.max(minViewDistance, getConfig().getInt("view-distance.max-view-distance", 10));
        this.minSimulationDistance = Math.max(2, getConfig().getInt("view-distance.min-simulation-distance", 4));
        this.maxSimulationDistance = Math.max(minSimulationDistance, getConfig().getInt("view-distance.max-simulation-distance", 8));

        this.cleanupEnabled = getConfig().getBoolean("cleanup.enabled", true);
        this.maxDroppedItemsPerWorld = Math.max(50, getConfig().getInt("cleanup.max-dropped-items-per-world", 400));
        this.maxMobsPerChunk = Math.max(4, getConfig().getInt("cleanup.max-mobs-per-chunk", 24));
        this.unloadUnusedChunks = getConfig().getBoolean("cleanup.unload-unused-chunks", true);
    }

    private void runOptimizationPass() {
        double mspt = Bukkit.getServer().getAverageTickTime();
        boolean highLoad = mspt >= msptTrigger;
        boolean recovered = mspt <= msptRecover;

        if (viewDistanceEnabled) {
            for (World world : Bukkit.getWorlds()) {
                int currentView = world.getViewDistance();
                int currentSim = world.getSimulationDistance();
                if (highLoad) {
                    if (currentView > minViewDistance) {
                        world.setViewDistance(currentView - 1);
                    }
                    if (currentSim > minSimulationDistance) {
                        world.setSimulationDistance(currentSim - 1);
                    }
                } else if (recovered) {
                    if (currentView < maxViewDistance) {
                        world.setViewDistance(currentView + 1);
                    }
                    if (currentSim < maxSimulationDistance) {
                        world.setSimulationDistance(currentSim + 1);
                    }
                }
            }
        }

        if (cleanupEnabled && highLoad) {
            cleanWorlds(false);
        }
    }

    private int cleanWorlds(boolean forceItemSweep) {
        int removedCount = 0;
        for (World world : Bukkit.getWorlds()) {
            List<Item> items = world.getEntitiesByClass(Item.class).stream().toList();
            if (forceItemSweep || items.size() > maxDroppedItemsPerWorld) {
                int toRemove = forceItemSweep ? items.size() : (items.size() - maxDroppedItemsPerWorld);
                for (int i = 0; i < toRemove && i < items.size(); i++) {
                    Item item = items.get(i);
                    if (item.isValid() && item.getCustomName() == null) {
                        item.remove();
                        removedCount++;
                    }
                }
            }

            for (Chunk chunk : world.getLoadedChunks()) {
                Entity[] entities = chunk.getEntities();
                int livingCount = 0;
                for (Entity entity : entities) {
                    if (entity instanceof LivingEntity living && !(entity instanceof Player)) {
                        livingCount++;
                        if (livingCount > maxMobsPerChunk && living.getCustomName() == null && !living.isLeashed()) {
                            living.remove();
                            removedCount++;
                        }
                    }
                }

                if (unloadUnusedChunks && !chunk.isForceLoaded() && entities.length == 0) {
                    chunk.unload(true);
                }
            }
        }
        return removedCount;
    }
}
