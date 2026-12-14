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

    /** Oyuncuya bagli olmayan placeholderlar (bossbar vb.). */
    public static String applyGlobal(ChaosCore pl, String in) {
        if (in == null) return "";
        FileConfiguration c = pl.getConfig();
        ZoneId zone;
        try {
            zone = ZoneId.of(c.getString("timezone", "Europe/Istanbul"));
        } catch (RuntimeException e) {
            zone = ZoneId.systemDefault();
        }
        ZonedDateTime now = ZonedDateTime.now(zone);
        return in.replace("%online%", String.valueOf(pl.staff().visibleCount()))
                .replace("%max%", String.valueOf(Bukkit.getMaxPlayers()))
                .replace("%server%", c.getString("server-name", "CHAOS SMP"))
                .replace("%ip%", c.getString("server-ip", ""))
                .replace("%tps%", String.format(Locale.ROOT, "%.1f", Math.min(20.0, Bukkit.getTPS()[0])))
                .replace("%time%", now.format(DateTimeFormatter.ofPattern("HH:mm")))
                .replace("%date%", now.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")))
                .replace("%staff%", String.valueOf(pl.staff().staffCount()));
    }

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

        String out = in.replace("%player%", p.getName())
                .replace("%rank%", g.display)
                .replace("%prefix%", prefix)
                .replace("%suffix%", suffix)
                .replace("%max%", String.valueOf(Bukkit.getMaxPlayers()))
                .replace("%server%", c.getString("server-name", "CHAOS SMP"))
                .replace("%ip%", c.getString("server-ip", ""))
                .replace("%time%", now.format(DateTimeFormatter.ofPattern("HH:mm")))
                .replace("%date%", now.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")));

        // Asagidakiler oyuncu/sunucu durumuna dokunur; sadece metinde varsa hesaplanir
        // (sohbet formati asenkron thread'den cagrildigi icin gereksiz erisimden kacinilir).
        if (out.contains("%online%")) out = out.replace("%online%", String.valueOf(pl.staff().visibleCount()));
        if (out.contains("%staff%")) out = out.replace("%staff%", String.valueOf(pl.staff().staffCount()));
        if (out.contains("%ping%")) out = out.replace("%ping%", String.valueOf(p.getPing()));
        if (out.contains("%tps%")) {
            out = out.replace("%tps%", String.format(Locale.ROOT, "%.1f", Math.min(20.0, Bukkit.getTPS()[0])));
        }
        if (out.contains("%world%")) out = out.replace("%world%", p.getWorld().getName());
        if (out.contains("%kills%")) out = out.replace("%kills%", String.valueOf(p.getStatistic(Statistic.PLAYER_KILLS)));
        if (out.contains("%deaths%")) out = out.replace("%deaths%", String.valueOf(p.getStatistic(Statistic.DEATHS)));
        if (out.contains("%playtime%")) {
            long seconds = p.getStatistic(Statistic.PLAY_ONE_MINUTE) / 20L;
            out = out.replace("%playtime%", (seconds / 3600) + "sa " + ((seconds % 3600) / 60) + "dk");
        }
        return out;
    }
}
