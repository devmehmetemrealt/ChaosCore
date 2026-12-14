package net.chaossmp.core.command;

import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** /ac alerts | /ac info <oyuncu> | /ac toggle */
public final class AcCommand implements TabExecutor {
    private final ChaosCore plugin;

    public AcCommand(ChaosCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        switch (sub) {
            case "alerts" -> {
                if (!(s instanceof Player p)) {
                    Text.err(s, "Bu komut sadece oyuncular içindir.");
                    return true;
                }
                Text.send(p, plugin.ac().toggleAlerts(p) ? "&aHile uyarıları &2AÇIK" : "&cHile uyarıları KAPALI");
            }
            case "toggle" -> {
                plugin.setAcEnabled(!plugin.acEnabled());
                Text.send(s, "&7Hile koruması: " + (plugin.acEnabled() ? "&aAÇIK" : "&cKAPALI"));
            }
            case "info" -> {
                if (args.length < 2) {
                    Text.err(s, "Kullanım: /ac info <oyuncu>");
                    return true;
                }
                Player t = Bukkit.getPlayerExact(args[1]);
                if (t == null) {
                    Text.err(s, "Oyuncu bulunamadı.");
                    return true;
                }
                Map<String, Double> vl = plugin.ac().violations(t);
                Text.send(s, "&e" + t.getName() + " &7ihlal puanları (VL):");
                if (vl.isEmpty()) Text.raw(s, "  &8temiz");
                for (Map.Entry<String, Double> e : vl.entrySet()) {
                    Text.raw(s, "  &c" + e.getKey() + " &7- &f" + String.format(Locale.ROOT, "%.1f", e.getValue()));
                }
            }
            default -> {
                Text.send(s, "&c/ac alerts &7- uyarıları aç/kapat &8| &c/ac info <oyuncu> &8| &c/ac toggle");
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) out.addAll(List.of("alerts", "info", "toggle"));
        if (args.length == 2 && args[0].equalsIgnoreCase("info")) {
            for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
        }
        String last = args[args.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(x -> !x.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }
}
