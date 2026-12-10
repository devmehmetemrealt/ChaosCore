package net.chaossmp.core.manager;

import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.util.Fx;
import net.chaossmp.core.util.Placeholders;
import net.chaossmp.core.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.List;

/** Karsilama ekrani (title + ses + sohbet kutusu) ve admin giris efekti. */
public final class WelcomeManager {
    private final ChaosCore plugin;

    public WelcomeManager(ChaosCore plugin) {
        this.plugin = plugin;
    }

    /** Her oyuncuya: title, ses ve sohbet mesajlari. */
    public void show(Player p, boolean first) {
        ConfigurationSection s = plugin.getConfig().getConfigurationSection("welcome");
        if (s == null || !s.getBoolean("enabled", true)) return;

        String title = s.getString(first ? "first-title" : "title", "&c&lCHAOS SMP");
        String sub = s.getString(first ? "first-subtitle" : "subtitle", "&7Hos geldin, &e%player%&7!");
        Fx.title(p,
                Text.c(Placeholders.apply(plugin, p, title)),
                Text.c(Placeholders.apply(plugin, p, sub)),
                s.getInt("fade-in", 10), s.getInt("stay", 60), s.getInt("fade-out", 20));
        Fx.play(p, s.getString("sound", ""), s.getDouble("volume", 1.0), s.getDouble("pitch", 1.0));

        for (String line : s.getStringList("lines")) {
            p.sendMessage(Text.c(Placeholders.apply(plugin, p, line.replace("%count%", String.valueOf(Bukkit.getOfflinePlayers().length)))));
        }
    }

    /** Admin girince: herkesin ekraninda adminin ismi + hos geldin, ses calar. */
    public void adminJoin(Player admin) {
        ConfigurationSection s = plugin.getConfig().getConfigurationSection("admin-join");
        if (s == null || !s.getBoolean("enabled", true)) return;

        Collection<? extends Player> audience = "self".equalsIgnoreCase(s.getString("audience", "all"))
                ? List.of(admin) : Bukkit.getOnlinePlayers();

        var title = Text.c(Placeholders.apply(plugin, admin, s.getString("title", "&c&l%player%")));
        var sub = Text.c(Placeholders.apply(plugin, admin, s.getString("subtitle", "&eHos geldin, Yonetici!")));
        for (Player viewer : audience) {
            Fx.title(viewer, title, sub, s.getInt("fade-in", 10), s.getInt("stay", 70), s.getInt("fade-out", 20));
            Fx.play(viewer, s.getString("sound", ""), s.getDouble("volume", 1.0), s.getDouble("pitch", 1.0));
        }
    }
}
