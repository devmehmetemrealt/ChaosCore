package net.chaossmp.core.manager;

import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;

import java.io.File;
import java.io.IOException;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Ban, tempban, mute, freeze, warn. Kayitlar punish.yml icinde isim (kucuk harf) bazli tutulur. */
public final class PunishManager implements Listener {
    public record Entry(String name, String reason, String by, long until) {
        public boolean permanent() {
            return until <= 0;
        }

        public boolean expired() {
            return until > 0 && until < System.currentTimeMillis();
        }
    }

    private final ChaosCore plugin;
    private final File file;
    private final YamlConfiguration cfg;
    private final Map<String, Entry> bans = new ConcurrentHashMap<>();
    private final Map<String, Entry> mutes = new ConcurrentHashMap<>();
    private final Set<UUID> frozen = ConcurrentHashMap.newKeySet();

    public PunishManager(ChaosCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "punish.yml");
        this.cfg = YamlConfiguration.loadConfiguration(file);
        load("bans", bans);
        load("mutes", mutes);
    }

    private void load(String section, Map<String, Entry> target) {
        ConfigurationSection sec = cfg.getConfigurationSection(section);
        if (sec == null) return;
        for (String key : sec.getKeys(false)) {
            ConfigurationSection s = sec.getConfigurationSection(key);
            if (s == null) continue;
            Entry e = new Entry(s.getString("name", key), s.getString("reason", "-"), s.getString("by", "?"), s.getLong("until", 0));
            if (!e.expired()) target.put(key, e);
        }
    }

    private void persist(String section, Map<String, Entry> map) {
        cfg.set(section, null);
        for (Map.Entry<String, Entry> me : map.entrySet()) {
            Entry e = me.getValue();
            String b = section + "." + me.getKey() + ".";
            cfg.set(b + "name", e.name());
            cfg.set(b + "reason", e.reason());
            cfg.set(b + "by", e.by());
            cfg.set(b + "until", e.until());
        }
        try {
            cfg.save(file);
        } catch (IOException ex) {
            plugin.getLogger().severe("punish.yml kaydedilemedi: " + ex.getMessage());
        }
    }

    private static String key(String n) {
        return n.toLowerCase(Locale.ROOT);
    }

    // ---------------------------------------------------------------- ban

    public void ban(String name, String reason, String by, long until) {
        bans.put(key(name), new Entry(name, reason, by, until));
        persist("bans", bans);
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) online.kick(banScreen(bans.get(key(name))));
    }

    public boolean unban(String name) {
        boolean had = bans.remove(key(name)) != null;
        if (had) persist("bans", bans);
        return had;
    }

    public Entry getBan(String name) {
        Entry e = bans.get(key(name));
        if (e != null && e.expired()) {
            bans.remove(key(name));
            persist("bans", bans);
            return null;
        }
        return e;
    }

    private net.kyori.adventure.text.Component banScreen(Entry e) {
        return Text.c("&c&lSunucudan yasaklandın!\n\n&7Sebep: &f" + e.reason()
                + "\n&7Yetkili: &f" + e.by()
                + "\n&7Süre: &f" + (e.permanent() ? "Kalıcı" : remaining(e.until()))
                + "\n\n&7İtiraz için Discord: &e" + plugin.getConfig().getString("discord-link", "discord"));
    }

    // ---------------------------------------------------------------- mute

    public void mute(String name, String reason, String by, long until) {
        mutes.put(key(name), new Entry(name, reason, by, until));
        persist("mutes", mutes);
    }

    public boolean unmute(String name) {
        boolean had = mutes.remove(key(name)) != null;
        if (had) persist("mutes", mutes);
        return had;
    }

    public Entry getMute(String name) {
        Entry e = mutes.get(key(name));
        if (e != null && e.expired()) {
            mutes.remove(key(name));
            persist("mutes", mutes);
            return null;
        }
        return e;
    }

    // ---------------------------------------------------------------- freeze

    public boolean toggleFreeze(Player p) {
        if (!frozen.remove(p.getUniqueId())) {
            frozen.add(p.getUniqueId());
            return true;
        }
        return false;
    }

    public boolean isFrozen(Player p) {
        return frozen.contains(p.getUniqueId());
    }

    // ---------------------------------------------------------------- warn

    /** Uyari ekler, toplam uyari sayisini dondurur. Esikte otomatik tempban uygular. */
    public int warn(String name, String reason, String by) {
        List<String> list = new ArrayList<>(cfg.getStringList("warns." + key(name)));
        list.add(by + "|" + System.currentTimeMillis() + "|" + reason);
        cfg.set("warns." + key(name), list);
        try {
            cfg.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("punish.yml kaydedilemedi: " + e.getMessage());
        }
        int threshold = plugin.getConfig().getInt("punishments.warn-ban-threshold", 3);
        if (threshold > 0 && list.size() >= threshold) {
            long hours = plugin.getConfig().getLong("punishments.warn-ban-hours", 24);
            ban(name, list.size() + " uyarıya ulaştı", "Otomatik", System.currentTimeMillis() + hours * 3_600_000L);
        }
        return list.size();
    }

    public List<String> warnings(String name) {
        List<String> out = new ArrayList<>();
        ZoneId zone;
        try {
            zone = ZoneId.of(plugin.getConfig().getString("timezone", "Europe/Istanbul"));
        } catch (RuntimeException e) {
            zone = ZoneId.systemDefault();
        }
        for (String raw : cfg.getStringList("warns." + key(name))) {
            String[] parts = raw.split("\\|", 3);
            if (parts.length < 3) continue;
            String when = "?";
            try {
                when = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(Long.parseLong(parts[1])), zone)
                        .format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"));
            } catch (NumberFormatException ignored) {
                // bozuk kayit
            }
            out.add("&8[" + when + "] &f" + parts[2] + " &7(" + parts[0] + ")");
        }
        return out;
    }

    public void clearWarnings(String name) {
        cfg.set("warns." + key(name), null);
        try {
            cfg.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("punish.yml kaydedilemedi: " + e.getMessage());
        }
    }

    // ---------------------------------------------------------------- sure yardimcilari

    /** "30s 10m 2h 7d 1w" -> milisaniye, gecersizse -1. */
    public static long parseDuration(String s) {
        if (s == null || s.length() < 2) return -1;
        char unit = Character.toLowerCase(s.charAt(s.length() - 1));
        long n;
        try {
            n = Long.parseLong(s.substring(0, s.length() - 1));
        } catch (NumberFormatException e) {
            return -1;
        }
        if (n <= 0) return -1;
        return switch (unit) {
            case 's' -> n * 1000L;
            case 'm' -> n * 60_000L;
            case 'h' -> n * 3_600_000L;
            case 'd' -> n * 86_400_000L;
            case 'w' -> n * 604_800_000L;
            default -> -1;
        };
    }

    public static String remaining(long until) {
        long sec = Math.max(0, (until - System.currentTimeMillis()) / 1000);
        long d = sec / 86400;
        long h = (sec % 86400) / 3600;
        long m = (sec % 3600) / 60;
        if (d > 0) return d + "g " + h + "sa";
        if (h > 0) return h + "sa " + m + "dk";
        return Math.max(1, m) + "dk";
    }

    // ---------------------------------------------------------------- olaylar

    @EventHandler(priority = EventPriority.LOW)
    public void onPreLogin(AsyncPlayerPreLoginEvent e) {
        if (e.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) return;
        Entry ban = getBan(e.getName());
        if (ban != null) {
            e.disallow(AsyncPlayerPreLoginEvent.Result.KICK_BANNED, banScreen(ban));
            return;
        }
        if (plugin.maintenance() && !plugin.permissions().has(e.getUniqueId(), "chaos.staff")) {
            e.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER,
                    Text.c("&e&lBakım Modu\n\n&7Sunucu şu an bakımda, lütfen daha sonra tekrar dene."));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (frozen.contains(e.getPlayer().getUniqueId()) && e.hasChangedPosition()) {
            e.setTo(e.getFrom());
            e.getPlayer().sendActionBar(Text.c("&b&lDONDURULDUN &7- yetkili ile iletişime geç"));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (frozen.contains(e.getPlayer().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (frozen.contains(e.getPlayer().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent e) {
        if (frozen.contains(e.getPlayer().getUniqueId())) e.setCancelled(true);
    }
}
