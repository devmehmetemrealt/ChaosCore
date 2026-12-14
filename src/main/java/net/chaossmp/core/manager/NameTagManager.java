package net.chaossmp.core.manager;

import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.manager.PermissionManager.Group;
import net.chaossmp.core.util.Text;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.Locale;

/** Kafa ustu rutbe (name tag), isim rengi ve tab listesi ismi + siralamasi. */
public final class NameTagManager {
    private final ChaosCore plugin;

    public NameTagManager(ChaosCore plugin) {
        this.plugin = plugin;
    }

    private boolean enabled() {
        return plugin.getConfig().getBoolean("nametags.enabled", true);
    }

    /** Oyuncunun kendi tahtasina herkesi ekler. */
    public void setup(Player viewer) {
        if (!enabled()) return;
        Scoreboard board = viewer.getScoreboard();
        for (Player target : Bukkit.getOnlinePlayers()) assign(viewer, board, target);
    }

    /** Hedef oyuncuyu tum izleyicilerin tahtasinda guncelle + tab ismini ayarla. */
    public void update(Player target) {
        if (!enabled()) return;
        for (Player viewer : Bukkit.getOnlinePlayers()) assign(viewer, viewer.getScoreboard(), target);
        target.playerListName(listName(target));
    }

    public void updateAll() {
        if (!enabled()) return;
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            for (Player target : Bukkit.getOnlinePlayers()) assign(viewer, viewer.getScoreboard(), target);
        }
        for (Player p : Bukkit.getOnlinePlayers()) p.playerListName(listName(p));
    }

    public void remove(Player target) {
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            Team t = viewer.getScoreboard().getEntryTeam(target.getName());
            if (t != null && isTagTeam(t)) {
                t.removeEntry(target.getName());
                if (t.getEntries().isEmpty()) t.unregister();
            }
        }
    }

    private Component listName(Player p) {
        Group g = plugin.permissions().getGroup(p.getUniqueId());
        Component name = Component.text(p.getName());
        NamedTextColor color = color(g);
        if (color != null) name = name.color(color);
        Component out = Component.empty();
        if (plugin.users().isAfk(p)) out = out.append(Text.c("&7[AFK] "));
        if (!g.prefix.isEmpty()) out = out.append(Text.c(g.prefix + " "));
        out = out.append(name);
        if (!g.suffix.isEmpty()) out = out.append(Text.c(" " + g.suffix));
        return out;
    }

    private void assign(Player viewer, Scoreboard board, Player target) {
        Group g = plugin.permissions().getGroup(target.getUniqueId());
        String teamName = teamName(g);
        Team team = board.getTeam(teamName);
        if (team == null) team = board.registerNewTeam(teamName);

        Component prefix = g.prefix.isEmpty() ? Component.empty() : Text.c(g.prefix + " ");
        if (!g.icon.isEmpty() && plugin.packs().isLoaded(viewer)) {
            prefix = Component.text(g.icon + " ").font(Key.key("chaos", "icons")).color(NamedTextColor.WHITE).append(prefix);
        }
        team.prefix(prefix);
        team.suffix(g.suffix.isEmpty() ? Component.empty() : Text.c(" " + g.suffix));
        NamedTextColor color = color(g);
        team.color(color != null ? color : NamedTextColor.WHITE);

        String entry = target.getName();
        Team old = board.getEntryTeam(entry);
        if (old != null && !old.getName().equals(teamName)) {
            old.removeEntry(entry);
            if (isTagTeam(old) && old.getEntries().isEmpty()) old.unregister();
        }
        if (!team.hasEntry(entry)) team.addEntry(entry);
    }

    private static NamedTextColor color(Group g) {
        if (g.nameColor == null || g.nameColor.isBlank()) return null;
        return NamedTextColor.NAMES.value(g.nameColor.toLowerCase(Locale.ROOT));
    }

    /** Agirlik buyuk olan grup tab listesinde ustte cikar (takim adi alfabetik siralanir). */
    private static String teamName(Group g) {
        int order = Math.max(0, Math.min(999, 999 - g.weight));
        String safe = g.name.replaceAll("[^a-z0-9]", "");
        if (safe.length() > 12) safe = safe.substring(0, 12);
        return String.format("%03d%s", order, safe);
    }

    private static boolean isTagTeam(Team t) {
        String n = t.getName();
        return n.length() >= 3 && Character.isDigit(n.charAt(0)) && Character.isDigit(n.charAt(1)) && Character.isDigit(n.charAt(2));
    }
}
