package net.chaossmp.core.command;

import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.util.Text;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Adminlerin tab menusu yazilarini komutla duzenledigi komut. */
public final class TabCommand implements TabExecutor {
    private final ChaosCore plugin;

    public TabCommand(ChaosCore plugin) {
        this.plugin = plugin;
    }

    private void help(CommandSender s) {
        Text.raw(s, "&8&m                    &r &c&lTab Menusu &8&m                    ");
        Text.raw(s, "&c/tab <header|footer> list &8- &7satirlari goster");
        Text.raw(s, "&c/tab <header|footer> add <yazi> &8- &7satir ekle");
        Text.raw(s, "&c/tab <header|footer> set <no> <yazi> &8- &7satiri degistir");
        Text.raw(s, "&c/tab <header|footer> remove <no> &8- &7satiri sil");
        Text.raw(s, "&c/tab <header|footer> clear &8- &7hepsini sil");
        Text.raw(s, "&c/tab reload &8- &7tab.yml'i yeniden oku");
        Text.raw(s, "&7Renk: &f&&c &7| Placeholder: &f%player% %online% %ping% %tps% %rank% %server%");
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
        if (args.length == 0) {
            help(s);
            return true;
        }
        String first = args[0].toLowerCase();
        if (first.equals("reload")) {
            plugin.tabs().load();
            plugin.tabs().refreshAll();
            Text.send(s, "&aTab menusu yeniden yuklendi.");
            return true;
        }
        if (!first.equals("header") && !first.equals("footer")) {
            help(s);
            return true;
        }
        if (args.length < 2) {
            help(s);
            return true;
        }

        List<String> lines = plugin.tabs().lines(first);
        String action = args[1].toLowerCase();
        switch (action) {
            case "list" -> {
                Text.send(s, "&e" + first + " &7satirlari:");
                if (lines.isEmpty()) Text.raw(s, "  &8(bos)");
                for (int i = 0; i < lines.size(); i++) {
                    Text.raw(s, "  &c" + (i + 1) + "&8. &r" + lines.get(i));
                }
                return true;
            }
            case "add" -> {
                if (args.length < 3) {
                    Text.err(s, "Kullanim: /tab " + first + " add <yazi>");
                    return true;
                }
                lines.add(join(args, 2));
            }
            case "set" -> {
                if (args.length < 4) {
                    Text.err(s, "Kullanim: /tab " + first + " set <no> <yazi>");
                    return true;
                }
                int idx = index(args[2], lines.size());
                if (idx < 0) {
                    Text.err(s, "Gecersiz satir numarasi (1-" + lines.size() + ").");
                    return true;
                }
                lines.set(idx, join(args, 3));
            }
            case "remove" -> {
                if (args.length < 3) {
                    Text.err(s, "Kullanim: /tab " + first + " remove <no>");
                    return true;
                }
                int idx = index(args[2], lines.size());
                if (idx < 0) {
                    Text.err(s, "Gecersiz satir numarasi (1-" + lines.size() + ").");
                    return true;
                }
                lines.remove(idx);
            }
            case "clear" -> lines.clear();
            default -> {
                help(s);
                return true;
            }
        }
        plugin.tabs().setLines(first, lines);
        plugin.tabs().refreshAll();
        Text.send(s, "&aTab " + first + " guncellendi.");
        return true;
    }

    private static String join(String[] args, int from) {
        return String.join(" ", Arrays.copyOfRange(args, from, args.length));
    }

    private static int index(String raw, int size) {
        try {
            int n = Integer.parseInt(raw) - 1;
            return n >= 0 && n < size ? n : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] args) {
        if (args.length == 1) return filter(List.of("header", "footer", "reload"), args[0]);
        if (args.length == 2 && !args[0].equalsIgnoreCase("reload")) {
            return filter(List.of("list", "add", "set", "remove", "clear"), args[1]);
        }
        if (args.length == 3 && (args[1].equalsIgnoreCase("set") || args[1].equalsIgnoreCase("remove"))) {
            List<String> nums = new ArrayList<>();
            int n = plugin.tabs().lines(args[0].toLowerCase()).size();
            for (int i = 1; i <= n; i++) nums.add(String.valueOf(i));
            return nums;
        }
        return List.of();
    }

    private static List<String> filter(List<String> options, String prefix) {
        List<String> out = new ArrayList<>();
        for (String o : options) if (o.startsWith(prefix.toLowerCase())) out.add(o);
        return out;
    }
}
