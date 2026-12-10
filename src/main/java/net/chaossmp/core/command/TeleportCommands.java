package net.chaossmp.core.command;

import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.util.Perms;
import net.chaossmp.core.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** spawn, ev (home) ve tpa komutlari. */
public final class TeleportCommands implements TabExecutor {
    private final ChaosCore plugin;

    public TeleportCommands(ChaosCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
        if (!(s instanceof Player p)) {
            Text.err(s, "Bu komut sadece oyuncular icindir.");
            return true;
        }
        switch (cmd.getName()) {
            case "spawn" -> {
                Location spawn = plugin.data().getSpawn();
                if (spawn == null) spawn = p.getWorld().getSpawnLocation();
                plugin.teleports().teleport(p, spawn, "Spawn'a isinlanma");
            }
            case "setspawn" -> {
                plugin.data().setSpawn(p.getLocation());
                Text.send(p, "&aSpawn noktasi ayarlandi.");
            }
            case "sethome" -> {
                String name = homeName(args);
                if (name == null) {
                    Text.err(p, "Ev ismi sadece harf, rakam, _ ve - icerebilir.");
                    return true;
                }
                Map<String, Location> homes = plugin.data().homes(p.getUniqueId());
                int limit = Perms.max(p, "chaos.homes.", plugin.getConfig().getInt("homes.default-limit", 2), 100);
                if (!homes.containsKey(name) && homes.size() >= limit) {
                    Text.err(p, "Ev limitine ulastin (" + limit + ").");
                    return true;
                }
                plugin.data().setHome(p.getUniqueId(), name, p.getLocation());
                Text.send(p, "&aEv ayarlandi: &e" + name);
            }
            case "home" -> {
                String name = homeName(args);
                Map<String, Location> homes = plugin.data().homes(p.getUniqueId());
                if (name == null || !homes.containsKey(name)) {
                    Text.err(p, homes.isEmpty() ? "Hic evin yok. /sethome ile ayarla."
                            : "Ev bulunamadi. Evlerin: " + String.join(", ", homes.keySet()));
                    return true;
                }
                plugin.teleports().teleport(p, homes.get(name), "Eve isinlanma");
            }
            case "delhome" -> {
                String name = args.length > 0 ? homeName(args) : null;
                if (name == null || !plugin.data().delHome(p.getUniqueId(), name)) {
                    Text.err(p, "Ev bulunamadi.");
                    return true;
                }
                Text.send(p, "&aEv silindi: &e" + name);
            }
            case "homes" -> {
                Map<String, Location> homes = plugin.data().homes(p.getUniqueId());
                int limit = Perms.max(p, "chaos.homes.", plugin.getConfig().getInt("homes.default-limit", 2), 100);
                Text.send(p, "&7Evlerin &8(" + homes.size() + "/" + limit + ")&7: &e"
                        + (homes.isEmpty() ? "-" : String.join("&7, &e", homes.keySet())));
            }
            case "tpa" -> {
                if (args.length < 1) {
                    Text.err(p, "Kullanim: /tpa <oyuncu>");
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[0]);
                if (target == null || plugin.staff().isVanished(target) && !p.hasPermission("chaos.vanish.see")) {
                    Text.err(p, "Oyuncu bulunamadi.");
                    return true;
                }
                if (target == p) {
                    Text.err(p, "Kendine isinlanamazsin.");
                    return true;
                }
                plugin.teleports().request(p, target);
            }
            case "tpaccept" -> plugin.teleports().accept(p);
            case "tpdeny" -> plugin.teleports().deny(p);
            default -> {
                return false;
            }
        }
        return true;
    }

    private static String homeName(String[] args) {
        String n = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "home";
        return n.matches("[a-z0-9_-]{1,16}") ? n : null;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length != 1 || !(s instanceof Player p)) return out;
        switch (cmd.getName()) {
            case "home", "delhome" -> out.addAll(plugin.data().homes(p.getUniqueId()).keySet());
            case "tpa" -> {
                for (Player o : Bukkit.getOnlinePlayers()) {
                    if (o != p && !plugin.staff().isVanished(o)) out.add(o.getName());
                }
            }
            default -> {
            }
        }
        out.removeIf(x -> !x.toLowerCase(Locale.ROOT).startsWith(args[0].toLowerCase(Locale.ROOT)));
        return out;
    }
}
