package net.chaossmp.core.manager;

import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.util.Text;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Bekleme sureli isinlanma + /tpa istekleri. */
public final class TeleportManager implements Listener {
    private record Pending(BukkitTask task) {}

    private record Request(UUID from, long expires) {}

    private final ChaosCore plugin;
    private final Map<UUID, Pending> pending = new HashMap<>();
    private final Map<UUID, Request> requests = new HashMap<>();

    public TeleportManager(ChaosCore plugin) {
        this.plugin = plugin;
    }

    public void teleport(Player p, Location dest, String what) {
        cancel(p);
        int sec = plugin.getConfig().getInt("teleport.warmup-seconds", 3);
        if (sec <= 0 || p.hasPermission("chaos.tp.bypass")) {
            go(p, dest, what);
            return;
        }
        Text.send(p, "&e" + what + " icin &6" + sec + " saniye &ebekle, hareket etme!");
        BukkitTask task = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            pending.remove(p.getUniqueId());
            if (p.isOnline()) go(p, dest, what);
        }, sec * 20L);
        pending.put(p.getUniqueId(), new Pending(task));
    }

    private void go(Player p, Location dest, String what) {
        p.teleportAsync(dest);
        Text.send(p, "&a" + what + " tamamlandi!");
    }

    private void cancel(Player p) {
        Pending old = pending.remove(p.getUniqueId());
        if (old != null) old.task().cancel();
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        if (!e.hasChangedBlock()) return;
        Pending pd = pending.remove(e.getPlayer().getUniqueId());
        if (pd == null) return;
        pd.task().cancel();
        Text.err(e.getPlayer(), "Hareket ettigin icin isinlanma iptal edildi.");
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        cancel(e.getPlayer());
        requests.remove(e.getPlayer().getUniqueId());
    }

    // ---------------------------------------------------------------- tpa

    public void request(Player from, Player to) {
        long timeout = plugin.getConfig().getLong("teleport.request-timeout-seconds", 60);
        requests.put(to.getUniqueId(), new Request(from.getUniqueId(), System.currentTimeMillis() + timeout * 1000L));
        Text.send(from, "&a" + to.getName() + " &7oyuncusuna isinlanma istegi gonderildi.");
        Text.send(to, "&e" + from.getName() + " &7sana isinlanmak istiyor.");
        to.sendMessage(Text.c("   &a&l[KABUL]").clickEvent(ClickEvent.runCommand("/tpaccept"))
                .append(Text.c("  &c&l[RED]").clickEvent(ClickEvent.runCommand("/tpdeny"))));
    }

    public void accept(Player target) {
        Request r = requests.remove(target.getUniqueId());
        if (r == null || r.expires() < System.currentTimeMillis()) {
            Text.err(target, "Bekleyen isinlanma istegin yok.");
            return;
        }
        Player from = Bukkit.getPlayer(r.from());
        if (from == null) {
            Text.err(target, "Istegi gonderen oyuncu cevrimdisi.");
            return;
        }
        Text.send(target, "&aIstek kabul edildi.");
        teleport(from, target.getLocation(), "Isinlanma");
    }

    public void deny(Player target) {
        Request r = requests.remove(target.getUniqueId());
        if (r == null) {
            Text.err(target, "Bekleyen isinlanma istegin yok.");
            return;
        }
        Text.send(target, "&cIstek reddedildi.");
        Player from = Bukkit.getPlayer(r.from());
        if (from != null) Text.err(from, target.getName() + " isinlanma istegini reddetti.");
    }
}
