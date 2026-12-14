package net.chaossmp.core.command;

import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.util.Text;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** /ozelcubukal ve // komutlari (//set, //replace, //walls, //sphere, //cyl, //copy, //paste, //undo, //redo ...). */
public final class WandCommands implements TabExecutor {
    private static final List<String> BLOCKS = List.of("stone", "air", "dirt", "grass_block", "oak_planks", "glass",
            "cobblestone", "sand", "water", "lava", "obsidian", "bedrock", "stone,dirt", "50%stone,50%air");

    private final ChaosCore plugin;

    public WandCommands(ChaosCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
        if (!(s instanceof Player p)) {
            Text.err(s, "Bu komut sadece oyuncular içindir.");
            return true;
        }
        if (!p.hasPermission("chaos.wand")) {
            Text.err(p, "Yetkin yok.");
            return true;
        }
        var w = plugin.wand();
        switch (cmd.getName()) {
            case "ozelcubukal" -> w.give(p);
            case "/pos1" -> w.pos(p, 1);
            case "/pos2" -> w.pos(p, 2);
            case "/desel" -> w.deselect(p);
            case "/size" -> w.size(p);
            case "/set" -> {
                if (args.length < 1) return usage(p, "//set <blok[,blok]>");
                w.set(p, args[0]);
            }
            case "/replace" -> {
                if (args.length < 2) return usage(p, "//replace <eski[,eski]> <yeni[,yeni]>");
                w.replace(p, args[0], args[1]);
            }
            case "/walls" -> {
                if (args.length < 1) return usage(p, "//walls <blok>");
                w.walls(p, args[0]);
            }
            case "/sphere" -> {
                if (args.length < 2) return usage(p, "//sphere <blok> <yarıçap> [hollow]");
                Integer r = num(args[1]);
                if (r == null) return usage(p, "//sphere <blok> <yarıçap> [hollow]");
                w.sphere(p, args[0], r, args.length > 2 && args[2].equalsIgnoreCase("hollow"));
            }
            case "/cyl" -> {
                if (args.length < 3) return usage(p, "//cyl <blok> <yarıçap> <yükseklik> [hollow]");
                Integer r = num(args[1]);
                Integer h = num(args[2]);
                if (r == null || h == null) return usage(p, "//cyl <blok> <yarıçap> <yükseklik> [hollow]");
                w.cyl(p, args[0], r, h, args.length > 3 && args[3].equalsIgnoreCase("hollow"));
            }
            case "/copy" -> w.copy(p);
            case "/paste" -> w.paste(p, args.length > 0 && args[0].equalsIgnoreCase("-a"));
            case "/undo" -> w.undo(p);
            case "/redo" -> w.redo(p);
            default -> {
                return false;
            }
        }
        return true;
    }

    private static Integer num(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static boolean usage(Player p, String u) {
        Text.err(p, "Kullanım: " + u);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] args) {
        List<String> out = new ArrayList<>();
        String n = cmd.getName();
        boolean blockArg = (args.length == 1 && (n.equals("/set") || n.equals("/replace") || n.equals("/walls")
                || n.equals("/sphere") || n.equals("/cyl")))
                || (args.length == 2 && n.equals("/replace"));
        if (blockArg) out.addAll(BLOCKS);
        if (args.length == 1 && n.equals("/paste")) out.add("-a");
        String last = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(x -> !x.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }
}
