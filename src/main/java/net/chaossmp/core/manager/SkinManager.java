package net.chaossmp.core.manager;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Cracked sunucuda skin secimi: /skin <premium-isim> ilgili hesabin skinini Mojang'dan ceker,
 * kaydeder ve her giriste tekrar uygular. (Sunucunun internet erisimi gerekir.)
 */
public final class SkinManager {
    private final ChaosCore plugin;
    private final File file;
    private final YamlConfiguration cfg;
    private final Map<String, ProfileProperty> cache = new ConcurrentHashMap<>();
    private final Map<UUID, Long> cooldown = new ConcurrentHashMap<>();

    public SkinManager(ChaosCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "skins.yml");
        this.cfg = YamlConfiguration.loadConfiguration(file);
    }

    private void save() {
        try {
            cfg.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("skins.yml kaydedilemedi: " + e.getMessage());
        }
    }

    public boolean has(Player p) {
        return cfg.contains("skins." + p.getUniqueId() + ".value");
    }

    /** Giriste kayitli skini uygula. */
    public void applySaved(Player p) {
        String base = "skins." + p.getUniqueId();
        String value = cfg.getString(base + ".value");
        if (value == null) return;
        apply(p, new ProfileProperty("textures", value, cfg.getString(base + ".signature")));
    }

    private void apply(Player p, ProfileProperty prop) {
        PlayerProfile profile = p.getPlayerProfile();
        profile.setProperty(prop);
        p.setPlayerProfile(profile);
    }

    /** premiumName hesabinin skinini al ve oyuncuya uygula. */
    public void setFromName(Player p, String premiumName) {
        if (!premiumName.matches("[A-Za-z0-9_]{3,16}")) {
            Text.err(p, "Geçersiz Minecraft kullanıcı adı.");
            return;
        }
        long now = System.currentTimeMillis();
        long wait = plugin.getConfig().getLong("skin.cooldown-seconds", 30) * 1000L;
        Long last = cooldown.get(p.getUniqueId());
        if (last != null && now - last < wait && !p.hasPermission("chaos.skin.bypass")) {
            Text.err(p, "Skin değiştirmek için " + ((wait - (now - last)) / 1000 + 1) + " saniye beklemelisin.");
            return;
        }
        cooldown.put(p.getUniqueId(), now);

        String key = premiumName.toLowerCase();
        ProfileProperty cached = cache.get(key);
        if (cached != null) {
            finish(p, premiumName, cached);
            return;
        }
        Text.send(p, "&7Skin aranıyor: &e" + premiumName + "&7 ...");
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            ProfileProperty found = null;
            try {
                PlayerProfile fetched = Bukkit.createProfile(premiumName);
                if (fetched.complete(true)) {
                    for (ProfileProperty prop : fetched.getProperties()) {
                        if (prop.getName().equals("textures")) {
                            found = prop;
                            break;
                        }
                    }
                }
            } catch (RuntimeException e) {
                plugin.getLogger().warning("Skin alinamadi (" + premiumName + "): " + e.getMessage());
            }
            ProfileProperty result = found;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!p.isOnline()) return;
                if (result == null) {
                    Text.err(p, "Bu isimde bir Minecraft hesabı bulunamadı veya Mojang'a ulaşılamadı.");
                    return;
                }
                cache.put(key, result);
                finish(p, premiumName, result);
            });
        });
    }

    private void finish(Player p, String name, ProfileProperty prop) {
        String base = "skins." + p.getUniqueId();
        cfg.set(base + ".source", name);
        cfg.set(base + ".value", prop.getValue());
        cfg.set(base + ".signature", prop.getSignature());
        save();
        apply(p, prop);
        Text.send(p, "&aSkinin &e" + name + " &ahesabının skiniyle değiştirildi!");
    }

    public void reset(Player p) {
        cfg.set("skins." + p.getUniqueId(), null);
        save();
        PlayerProfile profile = p.getPlayerProfile();
        profile.removeProperty("textures");
        p.setPlayerProfile(profile);
        Text.send(p, "&aSkinin varsayılana döndürüldü.");
    }
}
