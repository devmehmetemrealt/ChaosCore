package net.chaossmp.core.manager;

import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.util.Placeholders;
import net.chaossmp.core.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Ozel tab menusu (header / footer). Satirlar /tab komutuyla duzenlenir ve tab.yml'e kaydedilir. */
public final class TabManager {
    private final ChaosCore plugin;
    private final File file;
    private YamlConfiguration cfg;

    public TabManager(ChaosCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "tab.yml");
        load();
    }

    public void load() {
        cfg = YamlConfiguration.loadConfiguration(file);
    }

    public List<String> lines(String section) {
        return new ArrayList<>(cfg.getStringList(section));
    }

    public void setLines(String section, List<String> lines) {
        cfg.set(section, lines);
        try {
            cfg.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("tab.yml kaydedilemedi: " + e.getMessage());
        }
    }

    private Component build(Player p, String section) {
        List<Component> parts = new ArrayList<>();
        String key = plugin.packs().isLoaded(p) && cfg.contains(section + "-pack") ? section + "-pack" : section;
        for (String line : cfg.getStringList(key)) {
            parts.add(Text.c(Placeholders.apply(plugin, p, line)));
        }
        return Component.join(JoinConfiguration.newlines(), parts);
    }

    public void refresh(Player p) {
        p.sendPlayerListHeaderAndFooter(build(p, "header"), build(p, "footer"));
    }

    public void refreshAll() {
        for (Player p : Bukkit.getOnlinePlayers()) refresh(p);
    }
}
