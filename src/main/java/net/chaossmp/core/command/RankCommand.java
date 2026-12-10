package net.chaossmp.core.command;

import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.manager.PermissionManager;
import net.chaossmp.core.manager.PermissionManager.Group;
import net.chaossmp.core.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.*;

/** LuckPerms benzeri rutbe / yetki yonetimi: /rank */
public final class RankCommand implements TabExecutor {
    private static final List<String> SUBS = List.of("list", "info", "create", "delete", "setprefix", "setsuffix",
            "setdisplay", "setcolor", "setweight", "setdefault", "addperm", "delperm", "addparent", "delparent",
            "set", "user", "reload");

    private final ChaosCore plugin;
    private final PermissionManager pm;

    public RankCommand(ChaosCore plugin) {
        this.plugin = plugin;
        this.pm = plugin.permissions();
    }

    private void help(CommandSender s) {
        Text.raw(s, "&8&m                    &r &c&lRank Sistemi &8&m                    ");
        Text.raw(s, "&c/rank list &8| &c/rank info <grup>");
        Text.raw(s, "&c/rank create <grup> [agirlik] &8| &c/rank delete <grup>");
        Text.raw(s, "&c/rank setprefix|setsuffix|setdisplay <grup> <yazi|none>");
        Text.raw(s, "&c/rank setcolor <grup> <renk> &8| &c/rank setweight <grup> <sayi> &8| &c/rank setdefault <grup>");
        Text.raw(s, "&c/rank addperm|delperm <grup> <yetki> &7(basina - koy = yasakla)");
        Text.raw(s, "&c/rank addparent|delparent <grup> <miras-grup>");
        Text.raw(s, "&c/rank set <oyuncu> <grup>");
        Text.raw(s, "&c/rank user <oyuncu> <info|set|addperm|delperm> [..]");
        Text.raw(s, "&c/rank reload");
    }

    private void changed() {
        pm.saveGroups();
        plugin.refreshEverything();
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
        if (args.length == 0) {
            help(s);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "list" -> {
                List<Group> list = new ArrayList<>(pm.groups());
                list.sort(Comparator.comparingInt((Group g) -> g.weight).reversed());
                Text.send(s, "&eRutbeler:");
                for (Group g : list) {
                    Text.raw(s, "  &c" + g.name + " &8(" + g.weight + ")" + (g.isDefault ? " &a[varsayilan]" : "") + " &r" + g.prefix);
                }
            }
            case "info" -> {
                Group g = need(s, args, 1);
                if (g == null) return true;
                Text.send(s, "&eGrup: &c" + g.name + " &7| gorunen ad: &f" + g.display + " &7| agirlik: &f" + g.weight);
                Text.raw(s, "  &7Prefix: &r" + g.prefix + " &8| &7Suffix: &r" + g.suffix + " &8| &7Renk: &f" + g.nameColor);
                Text.raw(s, "  &7Miras: &f" + (g.parents.isEmpty() ? "-" : String.join(", ", g.parents)));
                Text.raw(s, "  &7Yetkiler: &f" + (g.permissions.isEmpty() ? "-" : String.join(", ", g.permissions)));
            }
            case "create" -> {
                if (args.length < 2) return usage(s, "/rank create <grup> [agirlik]");
                if (pm.group(args[1]) != null) {
                    Text.err(s, "Bu grup zaten var.");
                    return true;
                }
                int w = args.length > 2 ? parseInt(args[2], 0) : 0;
                pm.createGroup(args[1], w);
                changed();
                Text.send(s, "&aGrup olusturuldu: &c" + args[1].toLowerCase());
            }
            case "delete" -> {
                Group g = need(s, args, 1);
                if (g == null) return true;
                if (!pm.deleteGroup(g.name)) {
                    Text.err(s, "Varsayilan grup silinemez.");
                    return true;
                }
                changed();
                Text.send(s, "&aGrup silindi: &c" + g.name);
            }
            case "setprefix", "setsuffix", "setdisplay", "setcolor" -> {
                Group g = need(s, args, 1);
                if (g == null) return true;
                if (args.length < 3) return usage(s, "/rank " + sub + " <grup> <deger|none>");
                String v = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
                if (v.equalsIgnoreCase("none") || v.equals("-")) v = "";
                switch (sub) {
                    case "setprefix" -> g.prefix = v;
                    case "setsuffix" -> g.suffix = v;
                    case "setcolor" -> g.nameColor = v.toLowerCase(Locale.ROOT);
                    default -> g.display = v.isEmpty() ? g.name : v;
                }
                changed();
                Text.send(s, "&aGuncellendi: &c" + g.name + " &7-> &r" + v);
            }
            case "setweight" -> {
                Group g = need(s, args, 1);
                if (g == null) return true;
                if (args.length < 3) return usage(s, "/rank setweight <grup> <sayi>");
                g.weight = parseInt(args[2], g.weight);
                changed();
                Text.send(s, "&aAgirlik: &c" + g.name + " &7-> &f" + g.weight);
            }
            case "setdefault" -> {
                Group g = need(s, args, 1);
                if (g == null) return true;
                pm.setDefault(g);
                changed();
                Text.send(s, "&aVarsayilan grup: &c" + g.name);
            }
            case "addperm", "delperm" -> {
                Group g = need(s, args, 1);
                if (g == null) return true;
                if (args.length < 3) return usage(s, "/rank " + sub + " <grup> <yetki>");
                editPerm(g.permissions, args[2].toLowerCase(Locale.ROOT), sub.equals("addperm"));
                changed();
                Text.send(s, "&a" + g.name + " &7yetkileri guncellendi: &f" + args[2]);
            }
            case "addparent", "delparent" -> {
                Group g = need(s, args, 1);
                if (g == null) return true;
                Group p = args.length > 2 ? pm.group(args[2]) : null;
                if (p == null) {
                    Text.err(s, "Miras alinacak grup bulunamadi.");
                    return true;
                }
                if (p == g) {
                    Text.err(s, "Bir grup kendinden miras alamaz.");
                    return true;
                }
                if (sub.equals("addparent")) {
                    if (!g.parents.contains(p.name)) g.parents.add(p.name);
                } else {
                    g.parents.remove(p.name);
                }
                changed();
                Text.send(s, "&a" + g.name + " &7miras listesi: &f" + g.parents);
            }
            case "set" -> {
                if (args.length < 3) return usage(s, "/rank set <oyuncu> <grup>");
                setUserGroup(s, args[1], args[2]);
            }
            case "user" -> user(s, args);
            case "reload" -> {
                pm.load();
                plugin.refreshEverything();
                Text.send(s, "&aRutbeler yeniden yuklendi.");
            }
            default -> help(s);
        }
        return true;
    }

    private void user(CommandSender s, String[] args) {
        if (args.length < 3) {
            usage(s, "/rank user <oyuncu> <info|set|addperm|delperm> [..]");
            return;
        }
        OfflinePlayer t = resolve(s, args[1]);
        if (t == null) return;
        String action = args[2].toLowerCase(Locale.ROOT);
        switch (action) {
            case "info" -> {
                Group g = pm.getGroup(t.getUniqueId());
                Text.send(s, "&e" + args[1] + " &7grubu: &c" + g.name + " &7| kisisel yetkiler: &f" + pm.getUserPerms(t.getUniqueId()));
            }
            case "set" -> {
                if (args.length < 4) {
                    usage(s, "/rank user <oyuncu> set <grup>");
                    return;
                }
                setUserGroup(s, args[1], args[3]);
            }
            case "addperm", "delperm" -> {
                if (args.length < 4) {
                    usage(s, "/rank user <oyuncu> " + action + " <yetki>");
                    return;
                }
                editPerm(pm.getUserPerms(t.getUniqueId()), args[3].toLowerCase(Locale.ROOT), action.equals("addperm"));
                pm.touchUser(t.getUniqueId(), t.getName() != null ? t.getName() : args[1]);
                pm.saveUsers();
                refreshOnline(t);
                Text.send(s, "&a" + args[1] + " &7kisisel yetkileri guncellendi: &f" + args[3]);
            }
            default -> usage(s, "/rank user <oyuncu> <info|set|addperm|delperm> [..]");
        }
    }

    private void setUserGroup(CommandSender s, String playerName, String groupName) {
        OfflinePlayer t = resolve(s, playerName);
        if (t == null) return;
        Group g = pm.group(groupName);
        if (g == null) {
            Text.err(s, "Grup bulunamadi: " + groupName);
            return;
        }
        pm.setUserGroup(t.getUniqueId(), g.name, t.getName() != null ? t.getName() : playerName);
        refreshOnline(t);
        Text.send(s, "&a" + playerName + " &7artik &c" + g.name + " &7grubunda.");
        Player online = t.getPlayer();
        if (online != null) Text.send(online, "&7Rutben &c" + g.display + " &7olarak degistirildi!");
    }

    private void refreshOnline(OfflinePlayer t) {
        Player p = t.getPlayer();
        if (p == null) return;
        pm.apply(p);
        plugin.nameTags().update(p);
        plugin.tabs().refresh(p);
        plugin.boards().render(p);
    }

    @SuppressWarnings("deprecation")
    private OfflinePlayer resolve(CommandSender s, String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return online;
        OfflinePlayer off = Bukkit.getOfflinePlayer(name);
        if (!off.hasPlayedBefore()) {
            Text.err(s, "Oyuncu bulunamadi: " + name);
            return null;
        }
        return off;
    }

    private static void editPerm(List<String> list, String perm, boolean add) {
        String bare = perm.startsWith("-") ? perm.substring(1) : perm;
        list.removeIf(x -> x.equals(bare) || x.equals("-" + bare));
        if (add) list.add(perm);
    }

    private Group need(CommandSender s, String[] args, int idx) {
        if (args.length <= idx) {
            Text.err(s, "Grup adi yazmalisin.");
            return null;
        }
        Group g = pm.group(args[idx]);
        if (g == null) Text.err(s, "Grup bulunamadi: " + args[idx]);
        return g;
    }

    private static boolean usage(CommandSender s, String u) {
        Text.err(s, "Kullanim: " + u);
        return true;
    }

    private static int parseInt(String raw, int def) {
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            return def;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] args) {
        List<String> out = new ArrayList<>();
        String last = args[args.length - 1].toLowerCase(Locale.ROOT);
        if (args.length == 1) {
            out.addAll(SUBS);
        } else if (args.length == 2) {
            if (args[0].equalsIgnoreCase("set") || args[0].equalsIgnoreCase("user")) {
                for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
            } else {
                for (Group g : pm.groups()) out.add(g.name);
            }
        } else if (args.length == 3) {
            String a = args[0].toLowerCase(Locale.ROOT);
            if (a.equals("set") || a.equals("addparent") || a.equals("delparent")) {
                for (Group g : pm.groups()) out.add(g.name);
            } else if (a.equals("user")) {
                out.addAll(List.of("info", "set", "addperm", "delperm"));
            }
        } else if (args.length == 4 && args[0].equalsIgnoreCase("user") && args[2].equalsIgnoreCase("set")) {
            for (Group g : pm.groups()) out.add(g.name);
        }
        out.removeIf(x -> !x.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }
}
