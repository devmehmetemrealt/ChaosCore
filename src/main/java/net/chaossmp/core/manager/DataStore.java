package net.chaossmp.core.manager;

import net.chaossmp.core.ChaosCore;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** spawn ve ev konumlarini data.yml icinde tutar. */
public final class DataStore {
    private final ChaosCore plugin;
    private final File file;
    private final YamlConfiguration cfg;

    public DataStore(ChaosCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "data.yml");
        this.cfg = YamlConfiguration.loadConfiguration(file);
    }

    public void save() {
        try {
            cfg.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("data.yml kaydedilemedi: " + e.getMessage());
        }
    }

    public Location getSpawn() {
        return cfg.getLocation("spawn");
    }

    public void setSpawn(Location loc) {
        cfg.set("spawn", loc);
        save();
    }

    public YamlConfiguration raw() {
        return cfg;
    }

    public boolean flag(String key, boolean def) {
        return cfg.getBoolean("state." + key, def);
    }

    public void setFlag(String key, boolean value) {
        cfg.set("state." + key, value);
        save();
    }

    public Map<String, Location> warps() {
        Map<String, Location> out = new LinkedHashMap<>();
        ConfigurationSection sec = cfg.getConfigurationSection("warps");
        if (sec == null) return out;
        for (String key : sec.getKeys(false)) {
            Location l = sec.getLocation(key);
            if (l != null) out.put(key, l);
        }
        return out;
    }

    public void setWarp(String name, Location loc) {
        cfg.set("warps." + name, loc);
        save();
    }

    public boolean delWarp(String name) {
        if (!cfg.contains("warps." + name)) return false;
        cfg.set("warps." + name, null);
        save();
        return true;
    }

    public Map<String, Location> homes(UUID id) {
        Map<String, Location> out = new LinkedHashMap<>();
        ConfigurationSection sec = cfg.getConfigurationSection("homes." + id);
        if (sec == null) return out;
        for (String key : sec.getKeys(false)) {
            Location l = sec.getLocation(key);
            if (l != null) out.put(key, l);
        }
        return out;
    }

    public void setHome(UUID id, String name, Location loc) {
        cfg.set("homes." + id + "." + name, loc);
        save();
    }

    public boolean delHome(UUID id, String name) {
        if (!cfg.contains("homes." + id + "." + name)) return false;
        cfg.set("homes." + id + "." + name, null);
        save();
        return true;
    }
}
