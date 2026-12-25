package dev.arcsmp.oneplayersleep;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerBedEnterEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class OnePlayerSleep extends JavaPlugin implements Listener, TabExecutor {

    private long delayTicks;
    private boolean clearWeather;
    private String skipMessage;

    // worlds that already have a skip scheduled (stops several sleepers from scheduling many tasks)
    private final Set<UUID> pendingWorlds = new HashSet<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        readConfig();
        getServer().getPluginManager().registerEvents(this, this);
        var cmd = getCommand("oneplayersleep");
        if (cmd != null) {
            cmd.setExecutor(this);
            cmd.setTabCompleter(this);
        }
    }

    private void readConfig() {
        reloadConfig();
        delayTicks = Math.max(0, getConfig().getInt("sleep-delay-seconds", 5)) * 20L;
        clearWeather = getConfig().getBoolean("clear-weather", true);
        skipMessage = getConfig().getString("skip-message", "");
    }

    @EventHandler
    public void onBedEnter(PlayerBedEnterEvent e) {
        // Only when the bed was accepted (it's night or storming, no monsters nearby, etc.)
        if (e.getBedEnterResult() != PlayerBedEnterEvent.BedEnterResult.OK) return;

        Player sleeper = e.getPlayer();
        World world = sleeper.getWorld();
        if (world.getEnvironment() != World.Environment.NORMAL) return;
        if (!pendingWorlds.add(world.getUID())) return;

        getServer().getScheduler().runTaskLater(this, () -> {
            pendingWorlds.remove(world.getUID());
            // Cancel if they got out of bed or left during the delay
            if (!sleeper.isOnline() || !sleeper.isSleeping()) return;

            world.setTime(0); // setting a lower time moves the clock to the next morning
            if (clearWeather && (world.hasStorm() || world.isThundering())) {
                world.setStorm(false);
                world.setThundering(false);
            }
            if (skipMessage != null && !skipMessage.isBlank()) {
                Component msg = LegacyComponentSerializer.legacyAmpersand()
                        .deserialize(skipMessage.replace("%player%", sleeper.getName()));
                for (Player p : world.getPlayers()) p.sendMessage(msg);
            }
        }, delayTicks);
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (a.length >= 1 && a[0].equalsIgnoreCase("reload")) {
            readConfig();
            s.sendMessage(Component.text("OnePlayerSleep config reloaded.", NamedTextColor.GREEN));
        } else {
            s.sendMessage(Component.text("Usage: /oneplayersleep reload", NamedTextColor.RED));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        return a.length == 1 && "reload".startsWith(a[0].toLowerCase()) ? List.of("reload") : List.of();
    }
}
