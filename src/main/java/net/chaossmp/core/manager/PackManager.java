package net.chaossmp.core.manager;

import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Sunucu kaynak paketini girisle birlikte otomatik gonderir ve yuklenme durumunu takip eder. */
public final class PackManager implements Listener {
    private final ChaosCore plugin;
    private final Set<UUID> loaded = ConcurrentHashMap.newKeySet();
    private final Set<UUID> ready = ConcurrentHashMap.newKeySet();

    public PackManager(ChaosCore plugin) {
        this.plugin = plugin;
    }

    public boolean enabled() {
        return plugin.getConfig().getBoolean("resource-pack.enabled", true)
                && !plugin.getConfig().getString("resource-pack.url", "").isBlank();
    }

    /** Paket yuklendi mi? (GUI zeminleri, ikonlar ve font ikonlari icin) */
    public boolean isLoaded(Player p) {
        return loaded.contains(p.getUniqueId());
    }

    /** Paket asamasi bitti mi (yuklendi, reddedildi, basarisiz ya da paket kapali)? */
    public boolean isReady(Player p) {
        return !enabled() || ready.contains(p.getUniqueId());
    }

    public void onJoin(Player p) {
        if (!enabled()) return;
        send(p);
        long timeout = plugin.getConfig().getLong("resource-pack.ready-timeout-seconds", 25);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline() && ready.add(p.getUniqueId())) plugin.listener().tryStart(p);
        }, timeout * 20L);
    }

    public void onQuit(Player p) {
        loaded.remove(p.getUniqueId());
        ready.remove(p.getUniqueId());
    }

    public void send(Player p) {
        if (!enabled()) return;
        String url = plugin.getConfig().getString("resource-pack.url", "");
        String sha = plugin.getConfig().getString("resource-pack.sha1", "").trim();
        byte[] hash = hex(sha);
        UUID id = UUID.nameUUIDFromBytes(("chaoscore:" + url + sha).getBytes());
        boolean required = plugin.getConfig().getBoolean("resource-pack.required", true);
        String prompt = plugin.getConfig().getString("resource-pack.prompt", "&cCHAOS SMP &7kaynak paketi gerekli!");
        p.setResourcePack(id, url, hash, Text.c(prompt), required);
    }

    private static byte[] hex(String s) {
        if (s == null || !s.matches("[0-9a-fA-F]{40}")) return null;
        byte[] out = new byte[20];
        for (int i = 0; i < 20; i++) out[i] = (byte) Integer.parseInt(s.substring(i * 2, i * 2 + 2), 16);
        return out;
    }

    @EventHandler
    public void onStatus(PlayerResourcePackStatusEvent e) {
        Player p = e.getPlayer();
        PlayerResourcePackStatusEvent.Status st = e.getStatus();
        if (st == PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED) {
            loaded.add(p.getUniqueId());
            plugin.nameTags().update(p);
            plugin.nameTags().updateAll();
            plugin.boards().render(p);
            plugin.tabs().refresh(p);
            if (ready.add(p.getUniqueId())) plugin.listener().tryStart(p);
        } else if (st != PlayerResourcePackStatusEvent.Status.ACCEPTED && st != PlayerResourcePackStatusEvent.Status.DOWNLOADED) {
            // reddedildi / indirilemedi: paketsiz devam (zorunluysa istemci zaten baglantiyi keser)
            if (ready.add(p.getUniqueId())) plugin.listener().tryStart(p);
        }
    }
}
