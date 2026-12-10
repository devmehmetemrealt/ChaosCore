package net.chaossmp.core.command;

import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.util.Perms;
import net.chaossmp.core.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/** /pv [numara] veya /pv <oyuncu> [numara] */
public final class PvCommand implements TabExecutor {
    private final ChaosCore plugin;

    public PvCommand(ChaosCore plugin) {
        this.plugin = plugin;
    }

    private int maxVaults(Player p) {
        int cap = plugin.getConfig().getInt("pv.max-vaults", 20);
        if (p.hasPermission("chaos.pv.unlimited")) return cap;
        return Perms.max(p, "chaos.pv.", plugin.getConfig().getInt("pv.default-vaults", 1), cap);
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
        if (!(s instanceof Player p)) {
            Text.err(s, "Bu komut sadece oyuncular icindir.");
            return true;
        }
        int max = maxVaults(p);

        if (args.length == 0) {
            if (max == 1) {
                plugin.vaults().open(p, p.getUniqueId(), p.getName(), 1);
                return true;
            }
            Text.send(p, "&7Kasalarin: &e/pv 1 &7... &e/pv " + max);
            return true;
        }

        Integer num = parse(args[0]);
        if (num != null) {
            if (num < 1 || num > max) {
                Text.err(p, "Sadece 1-" + max + " arasi kasalarin var.");
                return true;
            }
            plugin.vaults().open(p, p.getUniqueId(), p.getName(), num);
            return true;
        }

        if (!p.hasPermission("chaos.pv.others")) {
            Text.err(p, "Baska oyuncularin kasasini acma yetkin yok.");
            return true;
        }
        OfflinePlayer target = Bukkit.getPlayerExact(args[0]);
        if (target == null) target = Bukkit.getOfflinePlayer(args[0]);
        if (!target.isOnline() && !target.hasPlayedBefore()) {
            Text.err(p, "Oyuncu bulunamadi: " + args[0]);
            return true;
        }
        int n = args.length > 1 && parse(args[1]) != null ? parse(args[1]) : 1;
        if (n < 1 || n > plugin.getConfig().getInt("pv.max-vaults", 20)) {
            Text.err(p, "Gecersiz kasa numarasi.");
            return true;
        }
        String name = target.getName() != null ? target.getName() : args[0];
        plugin.vaults().open(p, target.getUniqueId(), name, n);
        return true;
    }

    private static Integer parse(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1 && s instanceof Player p) {
            for (int i = 1; i <= maxVaults(p); i++) out.add(String.valueOf(i));
            if (p.hasPermission("chaos.pv.others")) {
                for (Player o : Bukkit.getOnlinePlayers()) out.add(o.getName());
            }
        }
        return out;
    }
}
