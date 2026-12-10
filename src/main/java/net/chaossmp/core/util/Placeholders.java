package net.chaossmp.core.util;

import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.manager.PermissionManager.Group;
import org.bukkit.Bukkit;
import org.bukkit.Statistic;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class Placeholders {
    private Placeholders() {}

    public static String apply(ChaosCore pl, Player p, String in) {
        if (in == null) return "";
        if (in.indexOf('%') < 0) return in;
        FileConfiguration c = pl.getConfig();
        Group g = pl.permissions().getGroup(p.getUniqueId());
        String prefix = g.prefix.isEmpty() ? "" : g.prefix + " ";
        String suffix = g.suffix.isEmpty() ? "" : " " + g.suffix;

        ZoneId zone;
        try {
            zone = ZoneId.of(c.getString("timezone", "Europe/Istanbul"));
        } catch (RuntimeException e) {
            zone = ZoneId.systemDefault();
        }
        ZonedDateTime now = ZonedDateTime.now(zone);

        long seconds = p.getStatistic(Statistic.PLAY_ONE_MINUTE) / 20L;
        String playtime = (seconds / 3600) + "sa " + ((seconds % 3600) / 60) + "dk";
        double tps = Math.min(20.0, Bukkit.getTPS()[0]);

        return in.replace("%player%", p.getName())
                .replace("%rank%", g.display)
                .replace("%prefix%", prefix)
                .replace("%suffix%", suffix)
                .replace("%online%", String.valueOf(pl.staff().visibleCount()))
                .replace("%max%", String.valueOf(Bukkit.getMaxPlayers()))
                .replace("%ping%", String.valueOf(p.getPing()))
                .replace("%tps%", String.format(Locale.ROOT, "%.1f", tps))
                .replace("%server%", c.getString("server-name", "CHAOS SMP"))
                .replace("%ip%", c.getString("server-ip", ""))
                .replace("%world%", p.getWorld().getName())
                .replace("%kills%", String.valueOf(p.getStatistic(Statistic.PLAYER_KILLS)))
                .replace("%deaths%", String.valueOf(p.getStatistic(Statistic.DEATHS)))
                .replace("%playtime%", playtime)
                .replace("%time%", now.format(DateTimeFormatter.ofPattern("HH:mm")))
                .replace("%date%", now.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")))
                .replace("%staff%", String.valueOf(pl.staff().staffCount()));
    }
}
