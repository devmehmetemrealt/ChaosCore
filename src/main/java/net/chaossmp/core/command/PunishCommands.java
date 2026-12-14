package net.chaossmp.core.command;

import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.manager.PunishManager;
import net.chaossmp.core.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** at (kick), yasakla (ban), tempban, unban, mute, unmute, freeze, warn, warnings */
public final class PunishCommands implements TabExecutor {
    private final ChaosCore plugin;

    public PunishCommands(ChaosCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
        PunishManager pm = plugin.punish();
        String by = s.getName();
        switch (cmd.getName()) {
            case "at" -> {
                if (args.length < 1) return usage(s, "/at <oyuncu> [sebep]");
                Player t = Bukkit.getPlayerExact(args[0]);
                if (t == null) return notFound(s, args[0]);
                String reason = reason(args, 1, "Kural ihlali");
                t.kick(Text.c("&c&lSunucudan atıldın!\n\n&7Sebep: &f" + reason + "\n&7Yetkili: &f" + by));
                broadcastStaff("&e" + t.getName() + " &7atıldı &8(&f" + reason + "&8) &7- " + by);
            }
            case "yasakla" -> {
                if (args.length < 1) return usage(s, "/yasakla <oyuncu> [sebep]");
                String reason = reason(args, 1, "Kural ihlali");
                pm.ban(args[0], reason, by, 0);
                broadcastStaff("&c" + args[0] + " &7kalıcı yasaklandı &8(&f" + reason + "&8) &7- " + by);
            }
            case "tempban" -> {
                if (args.length < 2) return usage(s, "/tempban <oyuncu> <süre: 30m|2h|7d> [sebep]");
                long ms = PunishManager.parseDuration(args[1]);
                if (ms < 0) return err(s, "Geçersiz süre. Örnek: 30m, 2h, 7d, 1w");
                String reason = reason(args, 2, "Kural ihlali");
                pm.ban(args[0], reason, by, System.currentTimeMillis() + ms);
                broadcastStaff("&c" + args[0] + " &7" + args[1] + " yasaklandı &8(&f" + reason + "&8) &7- " + by);
            }
            case "unban" -> {
                if (args.length < 1) return usage(s, "/unban <oyuncu>");
                Text.send(s, pm.unban(args[0]) ? "&a" + args[0] + " yasağı kaldırıldı." : "&cBu oyuncu yasaklı değil.");
            }
            case "mute" -> {
                if (args.length < 1) return usage(s, "/mute <oyuncu> [süre] [sebep]");
                long until = 0;
                int reasonFrom = 1;
                if (args.length > 1) {
                    long ms = PunishManager.parseDuration(args[1]);
                    if (ms > 0) {
                        until = System.currentTimeMillis() + ms;
                        reasonFrom = 2;
                    }
                }
                String reason = reason(args, reasonFrom, "Kural ihlali");
                pm.mute(args[0], reason, by, until);
                Player online = Bukkit.getPlayerExact(args[0]);
                if (online != null) {
                    Text.send(online, "&cSusturuldun! &7Sebep: &f" + reason + (until > 0 ? " &8(" + PunishManager.remaining(until) + ")" : ""));
                }
                broadcastStaff("&e" + args[0] + " &7susturuldu &8(&f" + reason + "&8) &7- " + by);
            }
            case "unmute" -> {
                if (args.length < 1) return usage(s, "/unmute <oyuncu>");
                boolean had = pm.unmute(args[0]);
                Text.send(s, had ? "&a" + args[0] + " susturması kaldırıldı." : "&cBu oyuncu susturulmamış.");
                Player online = Bukkit.getPlayerExact(args[0]);
                if (had && online != null) Text.send(online, "&aSusturman kaldırıldı.");
            }
            case "freeze" -> {
                if (args.length < 1) return usage(s, "/freeze <oyuncu>");
                Player t = Bukkit.getPlayerExact(args[0]);
                if (t == null) return notFound(s, args[0]);
                boolean on = pm.toggleFreeze(t);
                Text.send(t, on ? "&bDondurulduğun için hareket edemezsin." : "&aArtık hareket edebilirsin.");
                Text.send(s, "&e" + t.getName() + " &7- dondurma: " + (on ? "&aAÇIK" : "&cKAPALI"));
            }
            case "warn" -> {
                if (args.length < 2) return usage(s, "/warn <oyuncu> <sebep>");
                String reason = reason(args, 1, "-");
                int count = pm.warn(args[0], reason, by);
                Player online = Bukkit.getPlayerExact(args[0]);
                if (online != null) Text.send(online, "&e&lUYARI! &7Sebep: &f" + reason + " &8(" + count + ". uyarı)");
                broadcastStaff("&e" + args[0] + " &7uyarıldı &8(&f" + reason + "&8) &7- " + by + " &8[" + count + "]");
            }
            case "warnings" -> {
                if (args.length < 1) return usage(s, "/warnings <oyuncu> [clear]");
                if (args.length > 1 && args[1].equalsIgnoreCase("clear")) {
                    pm.clearWarnings(args[0]);
                    Text.send(s, "&a" + args[0] + " uyarıları temizlendi.");
                    return true;
                }
                List<String> list = pm.warnings(args[0]);
                Text.send(s, "&e" + args[0] + " &7uyarıları &8(" + list.size() + ")&7:");
                for (String line : list) Text.raw(s, "  " + line);
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private static String reason(String[] args, int from, String def) {
        if (args.length <= from) return def;
        return String.join(" ", Arrays.copyOfRange(args, from, args.length));
    }

    private void broadcastStaff(String msg) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.hasPermission("chaos.staff")) Text.send(p, msg);
        }
        plugin.getLogger().info(net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText()
                .serialize(Text.c(msg)));
    }

    private static boolean usage(CommandSender s, String u) {
        Text.err(s, "Kullanım: " + u);
        return true;
    }

    private static boolean err(CommandSender s, String m) {
        Text.err(s, m);
        return true;
    }

    private static boolean notFound(CommandSender s, String n) {
        Text.err(s, "Oyuncu bulunamadı (çevrimiçi olmalı): " + n);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
        if (args.length == 2 && cmd.getName().equals("tempban")) out.addAll(List.of("30m", "2h", "1d", "7d"));
        if (args.length == 2 && cmd.getName().equals("mute")) out.addAll(List.of("10m", "1h", "1d"));
        String last = args[args.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(x -> !x.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }
}
