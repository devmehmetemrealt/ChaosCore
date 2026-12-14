package net.chaossmp.core.manager;

import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.util.Placeholders;
import net.chaossmp.core.util.Text;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

/** Ekranin ustunde sunucu IP'sini (ve donen duyurulari) gosteren bossbar. */
public final class BossBarManager {
    private final ChaosCore plugin;
    private BossBar bar;
    private int index;
    private long lastSwitch = System.currentTimeMillis();

    public BossBarManager(ChaosCore plugin) {
        this.plugin = plugin;
        rebuild();
    }

    private boolean enabled() {
        return plugin.getConfig().getBoolean("bossbar.enabled", true);
    }

    private List<String> messages() {
        List<String> list = plugin.getConfig().getStringList("bossbar.messages");
        return list.isEmpty() ? List.of("&c&l%ip%") : list;
    }

    /** Config degisince yeniden kur ve cevrimici herkese goster. */
    public void rebuild() {
        if (bar != null) {
            for (Player p : Bukkit.getOnlinePlayers()) p.hideBossBar(bar);
        }
        BossBar.Color color;
        BossBar.Overlay overlay;
        try {
            color = BossBar.Color.valueOf(plugin.getConfig().getString("bossbar.color", "RED").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            color = BossBar.Color.RED;
        }
        try {
            overlay = BossBar.Overlay.valueOf(plugin.getConfig().getString("bossbar.overlay", "PROGRESS").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            overlay = BossBar.Overlay.PROGRESS;
        }
        index = 0;
        lastSwitch = System.currentTimeMillis();
        bar = BossBar.bossBar(Text.c(Placeholders.applyGlobal(plugin, messages().get(0))), 1.0f, color, overlay);
        if (enabled()) for (Player p : Bukkit.getOnlinePlayers()) p.showBossBar(bar);
    }

    public void show(Player p) {
        if (enabled()) p.showBossBar(bar);
    }

    public void hide(Player p) {
        p.hideBossBar(bar);
    }

    /** Saniyede bir: metin yenile, ilerleme cubugu ve donusum. */
    public void tick() {
        if (!enabled()) return;
        List<String> msgs = messages();
        long interval = Math.max(2, plugin.getConfig().getLong("bossbar.interval-seconds", 10)) * 1000L;
        long now = System.currentTimeMillis();
        if (now - lastSwitch >= interval) {
            lastSwitch = now;
            index = (index + 1) % msgs.size();
        }
        float progress = Math.max(0f, Math.min(1f, 1f - (float) (now - lastSwitch) / interval));
        bar.name(Text.c(Placeholders.applyGlobal(plugin, msgs.get(index % msgs.size()))));
        bar.progress(progress);
    }
}
