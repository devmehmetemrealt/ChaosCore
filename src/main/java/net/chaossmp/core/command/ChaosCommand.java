package net.chaossmp.core.command;

import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.util.Text;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;

import java.util.List;

public final class ChaosCommand implements TabExecutor {
    private final ChaosCore plugin;

    public ChaosCommand(ChaosCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            if (!s.hasPermission("chaos.reload")) {
                Text.err(s, "Yetkin yok.");
                return true;
            }
            plugin.reloadAll();
            Text.send(s, "&aChaosCore yeniden yuklendi.");
            return true;
        }
        Text.send(s, "&cChaosCore &7v" + plugin.getPluginMeta().getVersion() + " &8- &f" + plugin.getConfig().getString("server-name", "CHAOS SMP"));
        Text.send(s, "&7Komutlar: &f/chaos reload");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] args) {
        return args.length == 1 && s.hasPermission("chaos.reload") ? List.of("reload") : List.of();
    }
}
