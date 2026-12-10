package net.chaossmp.core.manager;

import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Vanish, god, staff chat ve staff modu. */
public final class StaffManager {
    private final ChaosCore plugin;
    private final Set<UUID> vanished = ConcurrentHashMap.newKeySet();
    private final Set<UUID> god = ConcurrentHashMap.newKeySet();
    private final Set<UUID> staffChatMode = ConcurrentHashMap.newKeySet();

    public StaffManager(ChaosCore plugin) {
        this.plugin = plugin;
    }

    // ---------------------------------------------------------------- vanish

    public boolean isVanished(Player p) {
        return vanished.contains(p.getUniqueId());
    }

    public void setVanish(Player p, boolean on) {
        if (on) {
            vanished.add(p.getUniqueId());
            for (Player o : Bukkit.getOnlinePlayers()) {
                if (o != p && !o.hasPermission("chaos.vanish.see")) o.hidePlayer(plugin, p);
            }
        } else {
            vanished.remove(p.getUniqueId());
            for (Player o : Bukkit.getOnlinePlayers()) {
                if (o != p) o.showPlayer(plugin, p);
            }
        }
    }

    /** Yeni giren oyuncudan vanish'li yetkilileri gizle. */
    public void applyVisibility(Player viewer) {
        if (viewer.hasPermission("chaos.vanish.see")) return;
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o != viewer && isVanished(o)) viewer.hidePlayer(plugin, o);
        }
    }

    public int visibleCount() {
        int n = 0;
        for (Player p : Bukkit.getOnlinePlayers()) if (!isVanished(p)) n++;
        return n;
    }

    public int staffCount() {
        int n = 0;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.hasPermission("chaos.staff") && !isVanished(p)) n++;
        }
        return n;
    }

    // ---------------------------------------------------------------- god

    public boolean isGod(Player p) {
        return god.contains(p.getUniqueId());
    }

    public boolean toggleGod(Player p) {
        if (!god.remove(p.getUniqueId())) {
            god.add(p.getUniqueId());
            return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- staff chat

    public boolean isStaffChat(Player p) {
        return staffChatMode.contains(p.getUniqueId());
    }

    public boolean toggleStaffChat(Player p) {
        if (!staffChatMode.remove(p.getUniqueId())) {
            staffChatMode.add(p.getUniqueId());
            return true;
        }
        return false;
    }

    public void staffChat(Player from, String message) {
        String line = "&8[&cSC&8] &f" + from.getName() + "&8: &7" + message.replace("<", "\\<");
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.hasPermission("chaos.staffchat")) p.sendMessage(Text.c(line));
        }
        plugin.getLogger().info("[StaffChat] " + from.getName() + ": " + message);
    }

    // ---------------------------------------------------------------- staff modu

    /** Vanish + fly + god birlikte acilir/kapanir. */
    public boolean toggleStaffMode(Player p) {
        boolean on = !isVanished(p);
        setVanish(p, on);
        if (on) {
            god.add(p.getUniqueId());
            p.setAllowFlight(true);
        } else {
            god.remove(p.getUniqueId());
            if (p.getGameMode() == org.bukkit.GameMode.SURVIVAL || p.getGameMode() == org.bukkit.GameMode.ADVENTURE) {
                p.setFlying(false);
                p.setAllowFlight(false);
            }
        }
        return on;
    }

    public void onQuit(Player p) {
        vanished.remove(p.getUniqueId());
        god.remove(p.getUniqueId());
        staffChatMode.remove(p.getUniqueId());
    }

    /** Saniyede bir: vanish'li yetkililere actionbar hatirlatmasi. */
    public void tick() {
        for (UUID id : vanished) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) p.sendActionBar(Text.c("&c&lVANISH &7aktif"));
        }
    }
}
