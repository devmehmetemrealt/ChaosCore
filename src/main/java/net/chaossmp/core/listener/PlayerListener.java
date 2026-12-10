package net.chaossmp.core.listener;

import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.util.Placeholders;
import net.chaossmp.core.util.Text;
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

public final class PlayerListener implements Listener {
    private final ChaosCore plugin;

    public PlayerListener(ChaosCore plugin) {
        this.plugin = plugin;
    }

    /** Join ve /reload sonrasi ortak kurulum. */
    public void setup(Player p) {
        plugin.permissions().touchUser(p.getUniqueId(), p.getName());
        plugin.permissions().apply(p);
        plugin.boards().create(p);
        plugin.nameTags().setup(p);
        plugin.nameTags().update(p);
        plugin.tabs().refresh(p);
        plugin.staff().applyVisibility(p);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        FileConfiguration c = plugin.getConfig();
        boolean first = !p.hasPlayedBefore();
        setup(p);

        boolean admin = c.getBoolean("admin-join.enabled", true)
                && p.hasPermission(c.getString("admin-join.permission", "chaos.admin"));

        if (c.getBoolean("join-quit.custom", true)) {
            String msg = c.getString("join-quit.join", "");
            if (first && !c.getString("welcome.first-join-broadcast", "").isEmpty()) {
                msg = c.getString("welcome.first-join-broadcast", "")
                        .replace("%count%", String.valueOf(Bukkit.getOfflinePlayers().length));
            } else if (admin && !c.getString("admin-join.join-message", "").isEmpty()) {
                msg = c.getString("admin-join.join-message", "");
            }
            e.joinMessage(msg.isEmpty() ? null : Text.c(Placeholders.apply(plugin, p, msg)));
        }

        long delay = c.getLong("welcome.delay-ticks", 20);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            plugin.welcome().show(p, first);
            if (admin) plugin.welcome().adminJoin(p);
        }, delay);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        FileConfiguration c = plugin.getConfig();
        if (c.getBoolean("join-quit.custom", true)) {
            String msg = c.getString("join-quit.quit", "");
            boolean hide = msg.isEmpty() || plugin.staff().isVanished(p);
            e.quitMessage(hide ? null : Text.c(Placeholders.apply(plugin, p, msg)));
        }
        plugin.nameTags().remove(p);
        plugin.boards().remove(p);
        plugin.staff().onQuit(p);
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

        FileConfiguration c = plugin.getConfig();
        if (!c.getBoolean("chat.enabled", true)) return;

        Component head = Text.c(Placeholders.apply(plugin, p, c.getString("chat.format", "%prefix%%player%%suffix% &8» ")));
        Component message = e.message();
        if (p.hasPermission("chaos.chat.color")) message = Text.c(Text.plain(message));
        NamedTextColor color = NamedTextColor.NAMES.value(c.getString("chat.message-color", "gray").toLowerCase(Locale.ROOT));
        if (color != null) message = message.colorIfAbsent(color);

        final Component finalMessage = message;
        e.renderer(ChatRenderer.viewerUnaware((source, name, msg) -> head.append(finalMessage)));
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
