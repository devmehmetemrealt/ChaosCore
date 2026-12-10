package net.chaossmp.core.util;

import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachmentInfo;

/** "chaos.homes.5" gibi sayisal yetkileri okur. */
public final class Perms {
    private Perms() {}

    public static int max(Player p, String prefix, int def, int cap) {
        int best = def;
        for (PermissionAttachmentInfo info : p.getEffectivePermissions()) {
            if (!info.getValue()) continue;
            String s = info.getPermission();
            if (!s.startsWith(prefix)) continue;
            try {
                best = Math.max(best, Integer.parseInt(s.substring(prefix.length())));
            } catch (NumberFormatException ignored) {
                // sayi degil
            }
        }
        return Math.min(best, cap);
    }
}
