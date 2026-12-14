package net.chaossmp.core.manager;

import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.util.Fx;
import net.chaossmp.core.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.io.File;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Cracked (online-mode=false) sunucular icin kayit / giris sistemi.
 * Sifreler PBKDF2-HMAC-SHA256 (120k tur) + rastgele tuz ile saklanir, hash islemi ana thread'i bloklamaz.
 */
public final class AuthManager {
    private static final int ITERATIONS = 120_000;

    private final ChaosCore plugin;
    private final File file;
    private final YamlConfiguration cfg;
    private final Set<UUID> authed = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Integer> attempts = new ConcurrentHashMap<>();
    private final Map<UUID, Long> joined = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();

    public AuthManager(ChaosCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "auth.yml");
        this.cfg = YamlConfiguration.loadConfiguration(file);
    }

    public boolean enabled() {
        return plugin.getConfig().getBoolean("auth.enabled", true);
    }

    public boolean isAuthed(Player p) {
        return !enabled() || authed.contains(p.getUniqueId());
    }

    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }

    public boolean isRegistered(String name) {
        return cfg.contains("users." + key(name) + ".hash");
    }

    /** Kayitli ismin buyuk/kucuk harf haliyle yazimi (yoksa null). */
    public String registeredName(String name) {
        return cfg.getString("users." + key(name) + ".name");
    }

    private static String ip(Player p) {
        return p.getAddress() != null ? p.getAddress().getAddress().getHostAddress() : "";
    }

    private void save() {
        try {
            cfg.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("auth.yml kaydedilemedi: " + e.getMessage());
        }
    }

    // ---------------------------------------------------------------- akis

    public void onJoin(Player p) {
        if (!enabled()) {
            authed.add(p.getUniqueId());
            plugin.onAuthenticated(p);
            return;
        }
        long now = System.currentTimeMillis();
        joined.put(p.getUniqueId(), now);
        String k = "users." + key(p.getName());
        long session = plugin.getConfig().getLong("auth.session-minutes", 30) * 60_000L;
        if (session > 0 && cfg.contains(k + ".hash") && ip(p).equals(cfg.getString(k + ".ip"))
                && now - cfg.getLong(k + ".last-login") < session) {
            authenticate(p);
            Text.send(p, "&aOturumun devam ediyor, tekrar giris yapmana gerek yok.");
            return;
        }
        p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 20 * 3600, 1, false, false, false));
        prompt(p);
    }

    public void onQuit(Player p) {
        authed.remove(p.getUniqueId());
        joined.remove(p.getUniqueId());
        attempts.remove(p.getUniqueId());
    }

    private void prompt(Player p) {
        boolean reg = isRegistered(p.getName());
        Fx.title(p, Text.c(reg ? "&c&lGiriş Yap" : "&e&lKayıt Ol"),
                Text.c(reg ? "&7/login <şifre>" : "&7/register <şifre> <şifre>"), 5, 100, 10);
        Text.send(p, reg ? "&eHesabına giriş yap: &f/login <şifre>" : "&eKayıt ol: &f/register <şifre> <şifre>");
    }

    /** Saniyede bir: giris yapmamislara hatirlatma + zaman asimi. */
    public void tick() {
        if (!enabled()) return;
        long timeout = plugin.getConfig().getLong("auth.login-timeout-seconds", 60) * 1000L;
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (authed.contains(p.getUniqueId())) continue;
            Long t = joined.get(p.getUniqueId());
            if (t != null && timeout > 0 && now - t > timeout) {
                p.kick(Text.c("&cZamanında giriş yapmadığın için atıldın."));
                continue;
            }
            p.sendActionBar(Text.c(isRegistered(p.getName())
                    ? "&c&l/login <şifre> &7yazarak giriş yap"
                    : "&e&l/register <şifre> <şifre> &7yazarak kayıt ol"));
        }
    }

    private void authenticate(Player p) {
        UUID id = p.getUniqueId();
        authed.add(id);
        joined.remove(id);
        attempts.remove(id);
        p.removePotionEffect(PotionEffectType.BLINDNESS);
        String k = "users." + key(p.getName());
        if (cfg.contains(k + ".hash")) {
            cfg.set(k + ".ip", ip(p));
            cfg.set(k + ".last-login", System.currentTimeMillis());
            save();
        }
        plugin.onAuthenticated(p);
    }

    // ---------------------------------------------------------------- komutlar

    public void register(Player p, String pass, String confirm) {
        if (isAuthed(p) && enabled() && isRegistered(p.getName())) {
            Text.err(p, "Zaten kayıtlısın ve giriş yaptın.");
            return;
        }
        if (isRegistered(p.getName())) {
            Text.err(p, "Bu isim zaten kayıtlı. /login <şifre> kullan.");
            return;
        }
        if (!pass.equals(confirm)) {
            Text.err(p, "Şifreler uyuşmuyor.");
            return;
        }
        int min = plugin.getConfig().getInt("auth.min-password-length", 6);
        if (pass.length() < min) {
            Text.err(p, "Şifre en az " + min + " karakter olmalı.");
            return;
        }
        if (pass.equalsIgnoreCase(p.getName())) {
            Text.err(p, "Şifren kullanıcı adınla aynı olamaz.");
            return;
        }
        int maxPerIp = plugin.getConfig().getInt("auth.max-accounts-per-ip", 3);
        if (maxPerIp > 0 && countByIp(ip(p)) >= maxPerIp) {
            Text.err(p, "Bu IP adresinden en fazla " + maxPerIp + " hesap açılabilir.");
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            byte[] salt = new byte[16];
            random.nextBytes(salt);
            byte[] hash = hash(pass, salt);
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!p.isOnline() || isRegistered(p.getName())) return;
                String k = "users." + key(p.getName());
                cfg.set(k + ".name", p.getName());
                cfg.set(k + ".salt", Base64.getEncoder().encodeToString(salt));
                cfg.set(k + ".hash", Base64.getEncoder().encodeToString(hash));
                cfg.set(k + ".ip", ip(p));
                cfg.set(k + ".registered", System.currentTimeMillis());
                save();
                authenticate(p);
                Text.send(p, "&aKayıt başarılı! Şifreni kimseyle paylaşma.");
            });
        });
    }

    public void login(Player p, String pass) {
        if (authed.contains(p.getUniqueId())) {
            Text.err(p, "Zaten giriş yaptın.");
            return;
        }
        String k = "users." + key(p.getName());
        if (!cfg.contains(k + ".hash")) {
            Text.err(p, "Önce kayıt olmalısın: /register <şifre> <şifre>");
            return;
        }
        byte[] salt = Base64.getDecoder().decode(cfg.getString(k + ".salt", ""));
        byte[] expected = Base64.getDecoder().decode(cfg.getString(k + ".hash", ""));
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            boolean ok = MessageDigest.isEqual(expected, hash(pass, salt));
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!p.isOnline()) return;
                if (ok) {
                    authenticate(p);
                    Text.send(p, "&aBaşarıyla giriş yaptın!");
                    return;
                }
                int n = attempts.merge(p.getUniqueId(), 1, Integer::sum);
                int max = plugin.getConfig().getInt("auth.max-attempts", 5);
                if (n >= max) {
                    p.kick(Text.c("&cÇok fazla hatalı şifre denemesi."));
                } else {
                    Text.err(p, "Yanlış şifre! (" + n + "/" + max + ")");
                }
            });
        });
    }

    public void changePassword(Player p, String oldPass, String newPass) {
        String k = "users." + key(p.getName());
        if (!cfg.contains(k + ".hash") || !authed.contains(p.getUniqueId())) {
            Text.err(p, "Önce giriş yapmalısın.");
            return;
        }
        int min = plugin.getConfig().getInt("auth.min-password-length", 6);
        if (newPass.length() < min) {
            Text.err(p, "Yeni şifre en az " + min + " karakter olmalı.");
            return;
        }
        byte[] oldSalt = Base64.getDecoder().decode(cfg.getString(k + ".salt", ""));
        byte[] oldHash = Base64.getDecoder().decode(cfg.getString(k + ".hash", ""));
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            boolean ok = MessageDigest.isEqual(oldHash, hash(oldPass, oldSalt));
            byte[] salt = new byte[16];
            random.nextBytes(salt);
            byte[] fresh = ok ? hash(newPass, salt) : null;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!ok) {
                    Text.err(p, "Eski şifre yanlış.");
                    return;
                }
                cfg.set(k + ".salt", Base64.getEncoder().encodeToString(salt));
                cfg.set(k + ".hash", Base64.getEncoder().encodeToString(fresh));
                save();
                Text.send(p, "&aŞifren değiştirildi.");
            });
        });
    }

    /** Yonetici: hesabi siler (oyuncu tekrar /register ile kayit olur). */
    public boolean unregister(String name) {
        String k = "users." + key(name);
        if (!cfg.contains(k)) return false;
        cfg.set(k, null);
        save();
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) online.kick(Text.c("&eHesabın yönetici tarafından sıfırlandı. Tekrar girip kayıt ol."));
        return true;
    }

    private int countByIp(String ip) {
        ConfigurationSection sec = cfg.getConfigurationSection("users");
        if (sec == null) return 0;
        int n = 0;
        for (String key : sec.getKeys(false)) if (ip.equals(sec.getString(key + ".ip"))) n++;
        return n;
    }

    private static byte[] hash(String pass, byte[] salt) {
        try {
            SecretKeyFactory f = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            return f.generateSecret(new PBEKeySpec(pass.toCharArray(), salt, ITERATIONS, 256)).getEncoded();
        } catch (Exception e) {
            throw new IllegalStateException("Sifre hash islemi basarisiz", e);
        }
    }
}
