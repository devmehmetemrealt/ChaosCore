package net.chaossmp.core.command;

import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.util.Text;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;

import java.util.List;

/** /kurallar /discord /magaza - metinler config.yml > info bolumunden gelir. */
public final class InfoCommand implements TabExecutor {
    private final ChaosCore plugin;

    public InfoCommand(ChaosCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
        List<String> lines = plugin.getConfig().getStringList("info." + cmd.getName());
        if (lines.isEmpty()) {
            Text.err(s, "Bu bilgi henuz ayarlanmamis.");
            return true;
        }
        for (String line : lines) Text.raw(s, line);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] args) {
        return List.of();
    }
}
