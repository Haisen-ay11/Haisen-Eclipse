package com.vexbot.guard;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.atomic.AtomicInteger;

public final class VexBotLagGuardPlugin extends JavaPlugin {

    private final Queue<String> spawnQueue = new ArrayDeque<>();
    private final AtomicInteger counter = new AtomicInteger(1);
    private BukkitTask queueTask;

    private double msptLimit;
    private int botsPerTick;
    private int maxQueue;
    private String spawnCommand;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadValues();

        this.queueTask = Bukkit.getScheduler().runTaskTimer(this, this::tickQueue, 1L, 1L);

        Command cmd = new Command("lagguard", "Control paced bot spawning and MSPT guard", "/lagguard <status|spawn <n>|clear|reload>", List.of("vlg")) {
            @Override
            public boolean execute(@NotNull CommandSender sender, @NotNull String label, @NotNull String[] args) {
                if (!sender.hasPermission("vexbotlagguard.admin")) {
                    sender.sendMessage(Component.text("No permission.", NamedTextColor.RED));
                    return true;
                }
                if (args.length == 0) {
                    sender.sendMessage(Component.text("Usage: /lagguard <status|spawn <n>|clear|reload>", NamedTextColor.YELLOW));
                    return true;
                }
                switch (args[0].toLowerCase()) {
                    case "status" -> {
                        double mspt = Bukkit.getServer().getAverageTickTime();
                        sender.sendMessage(Component.text("MSPT: " + String.format("%.2f", mspt) + "ms | Queued: " + spawnQueue.size() + " | Bots/Tick: " + botsPerTick, NamedTextColor.AQUA));
                    }
                    case "spawn" -> {
                        if (args.length < 2) {
                            sender.sendMessage(Component.text("Usage: /lagguard spawn <count>", NamedTextColor.RED));
                            return true;
                        }
                        try {
                            int requested = Integer.parseInt(args[1]);
                            if (requested <= 0) {
                                sender.sendMessage(Component.text("Count must be positive.", NamedTextColor.RED));
                                return true;
                            }
                            int allowed = Math.max(0, maxQueue - spawnQueue.size());
                            int toAdd = Math.min(requested, allowed);
                            for (int i = 0; i < toAdd; i++) {
                                spawnQueue.add(spawnCommand.replace("%index%", String.valueOf(counter.getAndIncrement())));
                            }
                            sender.sendMessage(Component.text("Queued " + toAdd + " spawns (" + spawnQueue.size() + " total).", NamedTextColor.GREEN));
                        } catch (NumberFormatException ex) {
                            sender.sendMessage(Component.text("Invalid number: " + args[1], NamedTextColor.RED));
                        }
                    }
                    case "clear" -> {
                        int size = spawnQueue.size();
                        spawnQueue.clear();
                        sender.sendMessage(Component.text("Cleared " + size + " queued spawns.", NamedTextColor.YELLOW));
                    }
                    case "reload" -> {
                        reloadConfig();
                        loadValues();
                        sender.sendMessage(Component.text("Reloaded VexBotLagGuard config.", NamedTextColor.GREEN));
                    }
                    default -> sender.sendMessage(Component.text("Usage: /lagguard <status|spawn <n>|clear|reload>", NamedTextColor.YELLOW));
                }
                return true;
            }
        };
        cmd.setPermission("vexbotlagguard.admin");
        getServer().getCommandMap().register("vexbotlagguard", cmd);
    }

    @Override
    public void onDisable() {
        if (queueTask != null) {
            queueTask.cancel();
            queueTask = null;
        }
        spawnQueue.clear();
    }

    private void loadValues() {
        this.msptLimit = getConfig().getDouble("mspt-limit", 38.0);
        this.botsPerTick = Math.max(1, getConfig().getInt("bots-per-tick", 10));
        this.maxQueue = Math.max(1, getConfig().getInt("max-queue", 5000));
        this.spawnCommand = getConfig().getString("spawn-command", "vexbot spawn bot_%index%");
    }

    private void tickQueue() {
        if (spawnQueue.isEmpty()) {
            return;
        }
        if (Bukkit.getServer().getAverageTickTime() > msptLimit) {
            return;
        }
        long start = System.nanoTime();
        int sent = 0;
        while (sent < botsPerTick && !spawnQueue.isEmpty()) {
            if (System.nanoTime() - start > 5_000_000L) {
                break;
            }
            String nextCmd = spawnQueue.poll();
            if (nextCmd != null) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), nextCmd);
                sent++;
            }
        }
    }
}
