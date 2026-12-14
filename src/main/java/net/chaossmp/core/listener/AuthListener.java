package net.chaossmp.core.listener;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.util.Text;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Giris yapmamis oyuncularin her seyini kilitler + isim / bot korumasi. */
public final class AuthListener implements Listener {
    private static final List<String> ALLOWED = List.of("login", "l", "register", "reg");

    private final ChaosCore plugin;
    private final Map<String, Deque<Long>> joinsByIp = new ConcurrentHashMap<>();

    public AuthListener(ChaosCore plugin) {
        this.plugin = plugin;
    }

    private boolean locked(Player p) {
        return !plugin.auth().isAuthed(p);
    }

    // ---------------------------------------------------------------- giris kontrolleri

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPreLogin(AsyncPlayerPreLoginEvent e) {
        String name = e.getName();
        if (!name.matches("[A-Za-z0-9_]{3,16}")) {
            e.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER,
                    Text.c("&cGeçersiz kullanıcı adı!\n&7Sadece harf, rakam ve _ kullanabilirsin (3-16 karakter)."));
            return;
        }
        if (plugin.auth().enabled()) {
            String reg = plugin.auth().registeredName(name);
            if (reg != null && !reg.equals(name)) {
                e.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER,
                        Text.c("&cBu hesap büyük/küçük harfe duyarlıdır.\n&7Doğru kullanıcı adı: &e" + reg));
                return;
            }
        }
        // bot korumasi: ayni IP'den kisa surede cok baglanti
        int limit = plugin.getConfig().getInt("security.max-joins-per-10s", 5);
        if (limit > 0) {
            String ip = e.getAddress().getHostAddress();
            long now = System.currentTimeMillis();
            Deque<Long> q = joinsByIp.computeIfAbsent(ip, k -> new ArrayDeque<>());
            synchronized (q) {
                while (!q.isEmpty() && now - q.peekFirst() > 10_000L) q.pollFirst();
                q.addLast(now);
                if (q.size() > limit) {
                    e.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER,
                            Text.c("&cÇok hızlı bağlanıyorsun, lütfen biraz bekle."));
                }
            }
        }
    }

    // ---------------------------------------------------------------- kilitler

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (locked(e.getPlayer()) && e.hasChangedPosition()) e.setTo(e.getFrom());
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        if (locked(e.getPlayer())) {
            e.setCancelled(true);
            Text.err(e.getPlayer(), "Önce giriş yapmalısın.");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        if (!locked(e.getPlayer())) return;
        String msg = e.getMessage().toLowerCase();
        String label = msg.startsWith("/") ? msg.substring(1).split(" ")[0] : msg;
        if (label.startsWith("chaoscore:")) label = label.substring("chaoscore:".length());
        if (!ALLOWED.contains(label)) {
            e.setCancelled(true);
            Text.err(e.getPlayer(), "Önce giriş yapmalısın.");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent e) {
        if (locked(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        if (locked(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (locked(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (locked(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        if (locked(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent e) {
        if (locked(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent e) {
        if (e.getEntity() instanceof Player p && locked(p)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onClick(InventoryClickEvent e) {
        if (e.getWhoClicked() instanceof Player p && locked(p)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent e) {
        if (e.getPlayer() instanceof Player p && locked(p)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p && locked(p)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDamageBy(EntityDamageByEntityEvent e) {
        if (e.getDamager() instanceof Player p && locked(p)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onFood(FoodLevelChangeEvent e) {
        if (e.getEntity() instanceof Player p && locked(p)) e.setCancelled(true);
    }
}
