package net.chaossmp.core.command;

import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.util.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Yetkililerin isini kolaylastiran kucuk komutlar. */
public final class UtilCommands implements TabExecutor {
    private final ChaosCore plugin;

    public UtilCommands(ChaosCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
        switch (cmd.getName()) {
            case "vanish" -> {
                Player p = player(s);
                if (p == null) return true;
                boolean on = !plugin.staff().isVanished(p);
                plugin.staff().setVanish(p, on);
                Text.send(p, on ? "&aArtik gorunmezsin." : "&cArtik gorunursun.");
            }
            case "staffmode" -> {
                Player p = player(s);
                if (p == null) return true;
                boolean on = plugin.staff().toggleStaffMode(p);
                Text.send(p, on ? "&aStaff modu &2ACIK &7(vanish + fly + god)" : "&cStaff modu KAPALI");
            }
            case "fly" -> {
                Player t = target(s, args, 0, "chaos.fly.others");
                if (t == null) return true;
                boolean on = !t.getAllowFlight();
                t.setAllowFlight(on);
                if (!on) t.setFlying(false);
                notify(s, t, "Ucma", on);
            }
            case "god" -> {
                Player t = target(s, args, 0, "chaos.god.others");
                if (t == null) return true;
                notify(s, t, "God modu", plugin.staff().toggleGod(t));
            }
            case "heal" -> {
                Player t = target(s, args, 0, "chaos.heal.others");
                if (t == null) return true;
                AttributeInstance max = t.getAttribute(Attribute.MAX_HEALTH);
                t.setHealth(max != null ? max.getValue() : 20.0);
                t.setFoodLevel(20);
                t.setSaturation(20f);
                t.setFireTicks(0);
                Text.send(t, "&aCanin ve acligin dolduruldu.");
                if (t != s) Text.send(s, "&a" + t.getName() + " &7iyilestirildi.");
            }
            case "feed" -> {
                Player t = target(s, args, 0, "chaos.heal.others");
                if (t == null) return true;
                t.setFoodLevel(20);
                t.setSaturation(20f);
                Text.send(t, "&aAcligin dolduruldu.");
                if (t != s) Text.send(s, "&a" + t.getName() + " &7doyuruldu.");
            }
            case "gm" -> gamemode(s, args);
            case "invsee" -> {
                Player p = player(s);
                if (p == null) return true;
                if (args.length < 1) return usage(s, "/invsee <oyuncu>");
                Player t = Bukkit.getPlayerExact(args[0]);
                if (t == null) return notFound(s, args[0]);
                p.openInventory(t.getInventory());
            }
            case "ec" -> {
                Player p = player(s);
                if (p == null) return true;
                Player t = args.length > 0 && p.hasPermission("chaos.ec.others") ? Bukkit.getPlayerExact(args[0]) : p;
                if (t == null) return notFound(s, args[0]);
                p.openInventory(t.getEnderChest());
            }
            case "clearchat" -> {
                Component blank = Component.empty();
                for (Player o : Bukkit.getOnlinePlayers()) {
                    if (o.hasPermission("chaos.staff")) continue;
                    for (int i = 0; i < 100; i++) o.sendMessage(blank);
                }
                Bukkit.broadcast(Text.c("&8[&c&lCHAOS&8] &7Sohbet &e" + s.getName() + " &7tarafindan temizlendi."));
            }
            case "broadcast" -> {
                if (args.length == 0) return usage(s, "/broadcast <mesaj>");
                String msg = String.join(" ", args).replace("<", "\\<");
                String format = plugin.getConfig().getString("broadcast-format", "&8[&c&lDUYURU&8] &f%msg%");
                Bukkit.broadcast(Text.c(format.replace("%msg%", msg)));
            }
            case "staffchat" -> {
                Player p = player(s);
                if (p == null) return true;
                if (args.length == 0) {
                    boolean on = plugin.staff().toggleStaffChat(p);
                    Text.send(p, on ? "&aStaff sohbeti &2ACIK &7(mesajlarin sadece yetkililere gider)" : "&cStaff sohbeti KAPALI");
                } else {
                    plugin.staff().staffChat(p, String.join(" ", args));
                }
            }
            case "stafflist" -> {
                List<String> names = new ArrayList<>();
                boolean seeAll = s.hasPermission("chaos.vanish.see");
                for (Player o : Bukkit.getOnlinePlayers()) {
                    if (!o.hasPermission("chaos.staff")) continue;
                    if (plugin.staff().isVanished(o) && !seeAll) continue;
                    String rank = plugin.permissions().getGroup(o.getUniqueId()).display;
                    names.add("&e" + o.getName() + " &8(&7" + rank + "&8)" + (plugin.staff().isVanished(o) ? " &c[V]" : ""));
                }
                Text.send(s, "&7Cevrimici yetkililer &8(" + names.size() + ")&7: " + (names.isEmpty() ? "&8yok" : String.join("&7, ", names)));
            }
            case "ping" -> {
                Player t = args.length > 0 && s.hasPermission("chaos.ping.others") ? Bukkit.getPlayerExact(args[0]) : s instanceof Player pl ? pl : null;
                if (t == null) return notFound(s, args.length > 0 ? args[0] : "?");
                Text.send(s, "&e" + t.getName() + " &7ping: &a" + t.getPing() + "ms");
            }
            case "speed" -> speed(s, args);
            case "sb" -> {
                Player p = player(s);
                if (p == null) return true;
                Text.send(p, plugin.boards().toggle(p) ? "&aScoreboard acildi." : "&cScoreboard kapatildi.");
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private void gamemode(CommandSender s, String[] args) {
        if (args.length < 1) {
            usage(s, "/gm <0|1|2|3|s|c|a|sp> [oyuncu]");
            return;
        }
        GameMode mode = switch (args[0].toLowerCase(Locale.ROOT)) {
            case "0", "s", "survival" -> GameMode.SURVIVAL;
            case "1", "c", "creative" -> GameMode.CREATIVE;
            case "2", "a", "adventure" -> GameMode.ADVENTURE;
            case "3", "sp", "spectator" -> GameMode.SPECTATOR;
            default -> null;
        };
        if (mode == null) {
            Text.err(s, "Gecersiz mod. 0/1/2/3 veya s/c/a/sp kullan.");
            return;
        }
        Player t = target(s, args, 1, "chaos.gamemode.others");
        if (t == null) return;
        t.setGameMode(mode);
        Text.send(t, "&7Oyun modun: &e" + mode.name().toLowerCase(Locale.ROOT));
        if (t != s) Text.send(s, "&e" + t.getName() + " &7oyun modu: &e" + mode.name().toLowerCase(Locale.ROOT));
    }

    private void speed(CommandSender s, String[] args) {
        Player p = player(s);
        if (p == null) return;
        if (args.length < 1) {
            usage(s, "/speed <1-10|reset>");
            return;
        }
        if (args[0].equalsIgnoreCase("reset")) {
            p.setFlySpeed(0.1f);
            p.setWalkSpeed(0.2f);
            Text.send(p, "&aHizlar sifirlandi.");
            return;
        }
        int n;
        try {
            n = Integer.parseInt(args[0]);
        } catch (NumberFormatException e) {
            n = 0;
        }
        if (n < 1 || n > 10) {
            Text.err(p, "Hiz 1 ile 10 arasinda olmali.");
            return;
        }
        float v = n / 10f;
        if (p.isFlying()) {
            p.setFlySpeed(v);
            Text.send(p, "&aUcus hizi: &e" + n);
        } else {
            p.setWalkSpeed(v);
            Text.send(p, "&aYuruyus hizi: &e" + n);
        }
    }

    // ---------------------------------------------------------------- yardimcilar

    private Player player(CommandSender s) {
        if (s instanceof Player p) return p;
        Text.err(s, "Bu komut sadece oyuncular icindir.");
        return null;
    }

    /** args[idx] varsa ve yetki varsa o oyuncu, yoksa komutu yazan oyuncu. */
    private Player target(CommandSender s, String[] args, int idx, String othersPerm) {
        if (args.length > idx) {
            if (!s.hasPermission(othersPerm)) {
                Text.err(s, "Baskalari uzerinde kullanma yetkin yok.");
                return null;
            }
            Player t = Bukkit.getPlayerExact(args[idx]);
            if (t == null) notFound(s, args[idx]);
            return t;
        }
        return player(s);
    }

    private void notify(CommandSender s, Player t, String what, boolean on) {
        String state = on ? "&aACIK" : "&cKAPALI";
        Text.send(t, "&7" + what + ": " + state);
        if (t != s) Text.send(s, "&e" + t.getName() + " &7- " + what + ": " + state);
    }

    private static boolean usage(CommandSender s, String u) {
        Text.err(s, "Kullanim: " + u);
        return true;
    }

    private static boolean notFound(CommandSender s, String name) {
        Text.err(s, "Oyuncu bulunamadi: " + name);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] args) {
        List<String> out = new ArrayList<>();
        String name = cmd.getName();
        String last = args[args.length - 1].toLowerCase(Locale.ROOT);
        if (name.equals("gm") && args.length == 1) {
            out.addAll(Arrays.asList("0", "1", "2", "3", "survival", "creative", "adventure", "spectator"));
        } else if (name.equals("speed") && args.length == 1) {
            out.addAll(Arrays.asList("1", "2", "3", "5", "10", "reset"));
        } else if ((args.length == 1 && Arrays.asList("fly", "god", "heal", "feed", "invsee", "ec", "ping").contains(name))
                || (name.equals("gm") && args.length == 2)) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (!plugin.staff().isVanished(p) || s.hasPermission("chaos.vanish.see")) out.add(p.getName());
            }
        }
        out.removeIf(x -> !x.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }
}
