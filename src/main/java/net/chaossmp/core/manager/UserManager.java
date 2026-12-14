package net.chaossmp.core.manager;

import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** msg/reply, ignore, afk, back konumu ve oyuncu bazli kucuk durumlar. */
public final class UserManager implements Listener {
    private final ChaosCore plugin;
    private final Map<UUID, UUID> lastMessage = new ConcurrentHashMap<>();
    private final Map<UUID, Set<UUID>> ignores = new ConcurrentHashMap<>();
    private final Set<UUID> afk = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> lastActive = new ConcurrentHashMap<>();
    private final Map<UUID, Location> back = new ConcurrentHashMap<>();
    private final Map<UUID, Long> cooldowns = new ConcurrentHashMap<>();

    public UserManager(ChaosCore plugin) {
        this.plugin = plugin;
    }

    // ---------------------------------------------------------------- msg / reply

    public void setLastMessage(Player a, Player b) {
        lastMessage.put(a.getUniqueId(), b.getUniqueId());
        lastMessage.put(b.getUniqueId(), a.getUniqueId());
    }

    public Player lastMessageOf(Player p) {
        UUID id = lastMessage.get(p.getUniqueId());
        return id == null ? null : Bukkit.getPlayer(id);
    }

    // ---------------------------------------------------------------- ignore

    public void loadIgnores(Player p) {
        YamlConfiguration raw = plugin.data().raw();
        Set<UUID> set = ConcurrentHashMap.newKeySet();
        for (String s : raw.getStringList("ignore." + p.getUniqueId())) {
            try {
                set.add(UUID.fromString(s));
            } catch (IllegalArgumentException ignored) {
                // bozuk kayit
            }
        }
        ignores.put(p.getUniqueId(), set);
    }

    /** viewer, source'u yok sayiyor mu? */
    public boolean ignores(Player viewer, Player source) {
        Set<UUID> set = ignores.get(viewer.getUniqueId());
        return set != null && set.contains(source.getUniqueId());
    }

    /** @return true = artik yok sayiliyor */
    public boolean toggleIgnore(Player p, Player target) {
        Set<UUID> set = ignores.computeIfAbsent(p.getUniqueId(), k -> ConcurrentHashMap.newKeySet());
        boolean added = set.add(target.getUniqueId());
        if (!added) set.remove(target.getUniqueId());
        List<String> out = set.stream().map(UUID::toString).toList();
        plugin.data().raw().set("ignore." + p.getUniqueId(), out);
        plugin.data().save();
        return added;
    }

    // ---------------------------------------------------------------- afk

    public boolean isAfk(Player p) {
        return afk.contains(p.getUniqueId());
    }

    public boolean toggleAfk(Player p) {
        boolean on;
        if (afk.remove(p.getUniqueId())) {
            on = false;
        } else {
            afk.add(p.getUniqueId());
            on = true;
        }
        lastActive.put(p.getUniqueId(), System.currentTimeMillis());
        plugin.nameTags().update(p);
        return on;
    }

    private void activity(Player p) {
        lastActive.put(p.getUniqueId(), System.currentTimeMillis());
        if (afk.remove(p.getUniqueId())) {
            plugin.nameTags().update(p);
            Text.send(p, "&7Artık AFK değilsin.");
        }
    }

    /** Saniyede bir: otomatik AFK. */
    public void tick() {
        long limit = plugin.getConfig().getLong("afk.auto-minutes", 5) * 60_000L;
        if (limit <= 0) return;
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            Long last = lastActive.get(p.getUniqueId());
            if (last == null) {
                lastActive.put(p.getUniqueId(), now);
            } else if (!afk.contains(p.getUniqueId()) && now - last > limit && !p.hasPermission("chaos.afk.exempt")) {
                afk.add(p.getUniqueId());
                plugin.nameTags().update(p);
                Text.send(p, "&7AFK moduna geçtin.");
            }
        }
    }

    // ---------------------------------------------------------------- back

    public void setBack(Player p, Location loc) {
        back.put(p.getUniqueId(), loc.clone());
    }

    public Location getBack(Player p) {
        return back.get(p.getUniqueId());
    }

    // ---------------------------------------------------------------- bekleme sureleri

    /** @return kalan saniye (0 = kullanilabilir). Kullanilabilirse suresi baslatir. */
    public long cooldown(Player p, String key, long seconds) {
        long now = System.currentTimeMillis();
        String k = p.getUniqueId() + ":" + key;
        UUID mapKey = UUID.nameUUIDFromBytes(k.getBytes());
        Long until = cooldowns.get(mapKey);
        if (until != null && until > now) return (until - now) / 1000 + 1;
        cooldowns.put(mapKey, now + seconds * 1000L);
        return 0;
    }

    // ---------------------------------------------------------------- olaylar

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (e.hasChangedBlock()) activity(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        if (!e.getMessage().toLowerCase().startsWith("/afk")) activity(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        Location from = e.getFrom();
        Location to = e.getTo();
        if (to == null) return;
        if (from.getWorld() != to.getWorld() || from.distanceSquared(to) > 25) setBack(e.getPlayer(), from);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        setBack(e.getEntity(), e.getEntity().getLocation());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        lastMessage.remove(id);
        ignores.remove(id);
        afk.remove(id);
        lastActive.remove(id);
        back.remove(id);
    }

    /** Aktif oyuncu seti (kopya). */
    public Set<UUID> afkPlayers() {
        return new HashSet<>(afk);
    }
}
