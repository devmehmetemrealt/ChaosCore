package net.chaossmp.core.listener;

import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.manager.PermissionManager.Group;
import net.chaossmp.core.manager.PunishManager;
import net.chaossmp.core.util.Placeholders;
import net.chaossmp.core.util.Text;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class PlayerListener implements Listener {
    private final ChaosCore plugin;
    private final Set<UUID> started = ConcurrentHashMap.newKeySet();
    private final Set<UUID> firstJoin = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> lastChat = new ConcurrentHashMap<>();
    private final Map<UUID, String> lastText = new ConcurrentHashMap<>();

    public PlayerListener(ChaosCore plugin) {
        this.plugin = plugin;
    }

    /** Join ve /reload sonrasi ortak baslangic (yetkisiz gorsel kurulum + giris + paket). */
    public void handleJoin(Player p) {
        plugin.boards().create(p);
        plugin.nameTags().setup(p);
        plugin.nameTags().update(p);
        plugin.tabs().refresh(p);
        plugin.staff().applyVisibility(p);
        plugin.bossbar().show(p);
        plugin.packs().onJoin(p);
        plugin.auth().onJoin(p); // dogrulanirsa plugin.onAuthenticated(p) cagrilir
    }

    /**
     * Giris dogrulandi VE paket asamasi bitti ise karsilama akisini bir kez baslatir:
     * giris mesaji, karsilama ekrani, admin efekti ve ana menu.
     */
    public void tryStart(Player p) {
        UUID id = p.getUniqueId();
        if (!p.isOnline() || started.contains(id)) return;
        if (!plugin.auth().isAuthed(p) || !plugin.packs().isReady(p)) return;
        started.add(id);

        FileConfiguration c = plugin.getConfig();
        boolean first = firstJoin.remove(id);
        boolean admin = c.getBoolean("admin-join.enabled", true)
                && p.hasPermission(c.getString("admin-join.permission", "chaos.admin"));

        if (c.getBoolean("join-quit.custom", true) && !plugin.staff().isVanished(p)) {
            String msg = c.getString("join-quit.join", "");
            if (first && !c.getString("welcome.first-join-broadcast", "").isEmpty()) {
                msg = c.getString("welcome.first-join-broadcast", "")
                        .replace("%count%", String.valueOf(Bukkit.getOfflinePlayers().length));
            } else if (admin && !c.getString("admin-join.join-message", "").isEmpty()) {
                msg = c.getString("admin-join.join-message", "");
            }
            if (!msg.isEmpty()) Bukkit.broadcast(Text.c(Placeholders.apply(plugin, p, msg)));
        }

        long delay = c.getLong("welcome.delay-ticks", 20);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            plugin.welcome().show(p, first);
            if (admin) plugin.welcome().adminJoin(p);
            if (c.getBoolean("welcome.open-menu", true)) {
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (p.isOnline()) plugin.menus().hub(p);
                }, 40L);
            }
        }, delay);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        e.joinMessage(null); // giris mesaji dogrulamadan sonra tryStart icinde gonderilir
        if (!p.hasPlayedBefore()) firstJoin.add(p.getUniqueId());
        handleJoin(p);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        FileConfiguration c = plugin.getConfig();
        boolean announce = started.remove(p.getUniqueId());
        firstJoin.remove(p.getUniqueId());
        lastChat.remove(p.getUniqueId());
        lastText.remove(p.getUniqueId());
        if (c.getBoolean("join-quit.custom", true)) {
            String msg = c.getString("join-quit.quit", "");
            boolean hide = !announce || msg.isEmpty() || plugin.staff().isVanished(p);
            e.quitMessage(hide ? null : Text.c(Placeholders.apply(plugin, p, msg)));
        }
        plugin.nameTags().remove(p);
        plugin.boards().remove(p);
        plugin.staff().onQuit(p);
        plugin.packs().onQuit(p);
        plugin.auth().onQuit(p);
        plugin.permissions().unload(p);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        Player p = e.getPlayer();

        if (plugin.staff().isStaffChat(p)) {
            e.setCancelled(true);
            String msg = Text.plain(e.message());
            Bukkit.getScheduler().runTask(plugin, () -> plugin.staff().staffChat(p, msg));
            return;
        }

        // sustur
        PunishManager.Entry mute = plugin.punish().getMute(p.getName());
        if (mute != null) {
            e.setCancelled(true);
            Text.err(p, "Susturuldun! Sebep: " + mute.reason()
                    + (mute.permanent() ? "" : " (" + PunishManager.remaining(mute.until()) + ")"));
            return;
        }
        // sohbet kilidi
        if (plugin.chatLocked() && !p.hasPermission("chaos.staff")) {
            e.setCancelled(true);
            Text.err(p, "Sohbet şu an yetkililer tarafından kilitlenmiş.");
            return;
        }
        // spam korumasi
        FileConfiguration c = plugin.getConfig();
        if (c.getBoolean("chat.antispam.enabled", true) && !p.hasPermission("chaos.chat.bypass")) {
            long now = System.currentTimeMillis();
            long delay = c.getLong("chat.antispam.delay-ms", 1200);
            Long last = lastChat.get(p.getUniqueId());
            String text = Text.plain(e.message()).trim().toLowerCase(Locale.ROOT);
            if (last != null && now - last < delay) {
                e.setCancelled(true);
                Text.err(p, "Çok hızlı yazıyorsun, biraz yavaşla.");
                return;
            }
            if (text.equals(lastText.get(p.getUniqueId())) && last != null && now - last < 15_000) {
                e.setCancelled(true);
                Text.err(p, "Aynı mesajı tekrar gönderemezsin.");
                return;
            }
            lastChat.put(p.getUniqueId(), now);
            lastText.put(p.getUniqueId(), text);
        }

        // engellenen oyuncular mesajini gormesin
        e.viewers().removeIf(a -> a instanceof Player v && v != p && plugin.users().ignores(v, p));

        if (!c.getBoolean("chat.enabled", true)) return;
        Component head = Text.c(Placeholders.apply(plugin, p, c.getString("chat.format", "%prefix%%player%%suffix% &8» ")));
        Component message = e.message();
        if (p.hasPermission("chaos.chat.color")) message = Text.c(Text.plain(message));
        NamedTextColor color = NamedTextColor.NAMES.value(c.getString("chat.message-color", "gray").toLowerCase(Locale.ROOT));
        if (color != null) message = message.colorIfAbsent(color);

        final Component finalMessage = message;
        final Group group = plugin.permissions().getGroup(p.getUniqueId());
        e.renderer((source, name, msg, viewer) -> {
            Component out = head;
            // kaynak paketi yukluyse rutbe ikonu
            if (!group.icon.isEmpty() && viewer instanceof Player v && plugin.packs().isLoaded(v)) {
                out = Component.text(group.icon + " ").font(Key.key("chaos", "icons")).color(NamedTextColor.WHITE).append(head);
            }
            return out.append(finalMessage);
        });
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p && plugin.staff().isGod(p)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFood(FoodLevelChangeEvent e) {
        if (e.getEntity() instanceof Player p && plugin.staff().isGod(p)) e.setCancelled(true);
    }
}
