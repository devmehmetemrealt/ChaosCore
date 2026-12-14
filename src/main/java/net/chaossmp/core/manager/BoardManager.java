package net.chaossmp.core.manager;

import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.util.Placeholders;
import net.chaossmp.core.util.Text;
import net.kyori.adventure.text.Component;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Her oyuncuya ozel sag taraftaki scoreboard (CHAOS SMP) + name tag icin kisisel tahta. */
public final class BoardManager {
    private static final int MAX_LINES = 15;
    private static final String[] ENTRIES = new String[MAX_LINES];

    static {
        for (int i = 0; i < MAX_LINES; i++) ENTRIES[i] = "§" + Integer.toHexString(i);
    }

    private static final class State {
        Scoreboard board;
        Objective obj;
        boolean visible = true;
    }

    private final ChaosCore plugin;
    private final Map<UUID, State> states = new HashMap<>();

    public BoardManager(ChaosCore plugin) {
        this.plugin = plugin;
    }

    public void create(Player p) {
        State s = new State();
        s.board = Bukkit.getScoreboardManager().getNewScoreboard();
        states.put(p.getUniqueId(), s);
        p.setScoreboard(s.board);
        render(p);
    }

    public void remove(Player p) {
        states.remove(p.getUniqueId());
    }

    public boolean toggle(Player p) {
        State s = states.get(p.getUniqueId());
        if (s == null) return false;
        s.visible = !s.visible;
        render(p);
        return s.visible;
    }

    /** Config degisince cizgileri sifirdan kurar. */
    public void reload() {
        for (State s : states.values()) {
            if (s.obj != null) {
                s.obj.unregister();
                s.obj = null;
            }
            clearTeams(s);
        }
        updateAll();
    }

    public void updateAll() {
        for (Player p : Bukkit.getOnlinePlayers()) render(p);
    }

    private void clearTeams(State s) {
        for (int i = 0; i < MAX_LINES; i++) {
            Team t = s.board.getTeam("ln" + i);
            if (t != null) t.unregister();
        }
    }

    public void render(Player p) {
        State s = states.get(p.getUniqueId());
        if (s == null) return;
        FileConfiguration c = plugin.getConfig();

        boolean on = c.getBoolean("scoreboard.enabled", true) && s.visible;
        if (!on) {
            if (s.obj != null) {
                s.obj.unregister();
                s.obj = null;
            }
            clearTeams(s);
            return;
        }

        boolean pack = plugin.packs().isLoaded(p);
        String rawTitle = pack && c.contains("scoreboard.title-pack")
                ? c.getString("scoreboard.title-pack", "")
                : c.getString("scoreboard.title", "&c&lCHAOS SMP");
        Component title = Text.c(Placeholders.apply(plugin, p, rawTitle));
        if (s.obj == null) {
            s.obj = s.board.registerNewObjective("chaos", Criteria.DUMMY, title);
            s.obj.setDisplaySlot(DisplaySlot.SIDEBAR);
            s.obj.numberFormat(NumberFormat.blank());
        } else {
            s.obj.displayName(title);
        }

        List<String> lines = pack && c.contains("scoreboard.lines-pack")
                ? c.getStringList("scoreboard.lines-pack")
                : c.getStringList("scoreboard.lines");
        int n = Math.min(lines.size(), MAX_LINES);
        for (int i = 0; i < MAX_LINES; i++) {
            Team t = s.board.getTeam("ln" + i);
            if (i < n) {
                if (t == null) {
                    t = s.board.registerNewTeam("ln" + i);
                    t.addEntry(ENTRIES[i]);
                }
                String text = Placeholders.apply(plugin, p, lines.get(i));
                t.prefix(text.isEmpty() ? Component.empty() : Text.c(text));
                s.obj.getScore(ENTRIES[i]).setScore(n - i);
            } else {
                if (t != null) t.unregister();
                s.board.resetScores(ENTRIES[i]);
            }
        }
    }
}
