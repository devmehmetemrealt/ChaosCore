package net.chaossmp.core;

import net.chaossmp.core.command.*;
import net.chaossmp.core.listener.PlayerListener;
import net.chaossmp.core.manager.*;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;

public final class ChaosCore extends JavaPlugin {
    private static ChaosCore instance;

    private DataStore data;
    private PermissionManager permissions;
    private NameTagManager nameTags;
    private BoardManager boards;
    private TabManager tabs;
    private PvManager vaults;
    private StaffManager staff;
    private TeleportManager teleports;
    private WelcomeManager welcome;
    private PlayerListener listener;

    public static ChaosCore get() {
        return instance;
    }

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        saveIfMissing("groups.yml");
        saveIfMissing("tab.yml");

        data = new DataStore(this);
        permissions = new PermissionManager(this);
        nameTags = new NameTagManager(this);
        boards = new BoardManager(this);
        tabs = new TabManager(this);
        vaults = new PvManager(this);
        staff = new StaffManager(this);
        teleports = new TeleportManager(this);
        welcome = new WelcomeManager(this);
        listener = new PlayerListener(this);

        Bukkit.getPluginManager().registerEvents(listener, this);
        Bukkit.getPluginManager().registerEvents(vaults, this);
        Bukkit.getPluginManager().registerEvents(teleports, this);

        registerCommands();

        // saniyede bir: tab, scoreboard ve vanish actionbar
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            staff.tick();
            tabs.refreshAll();
            boards.updateAll();
        }, 20L, 20L);

        // /reload veya eklenti sonradan yuklenirse cevrimici oyunculari kur
        for (Player p : Bukkit.getOnlinePlayers()) listener.setup(p);
        getLogger().info("ChaosCore aktif - CHAOS SMP");
    }

    @Override
    public void onDisable() {
        if (vaults != null) vaults.closeAll();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (permissions != null) permissions.unload(p);
            if (Bukkit.getScoreboardManager() != null) p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
        }
        if (data != null) data.save();
    }

    private void saveIfMissing(String name) {
        if (!new File(getDataFolder(), name).exists()) saveResource(name, false);
    }

    private void bind(String name, TabExecutor executor) {
        PluginCommand cmd = getCommand(name);
        if (cmd == null) {
            getLogger().warning("plugin.yml icinde komut bulunamadi: " + name);
            return;
        }
        cmd.setExecutor(executor);
        cmd.setTabCompleter(executor);
    }

    private void registerCommands() {
        bind("chaos", new ChaosCommand(this));
        bind("rank", new RankCommand(this));
        bind("tab", new TabCommand(this));
        bind("pv", new PvCommand(this));

        InfoCommand info = new InfoCommand(this);
        for (String n : new String[]{"kurallar", "discord", "magaza"}) bind(n, info);

        TeleportCommands tp = new TeleportCommands(this);
        for (String n : new String[]{"spawn", "setspawn", "home", "sethome", "delhome", "homes", "tpa", "tpaccept", "tpdeny"}) bind(n, tp);

        UtilCommands util = new UtilCommands(this);
        for (String n : new String[]{"vanish", "fly", "god", "heal", "feed", "gm", "invsee", "ec", "clearchat",
                "broadcast", "staffchat", "staffmode", "stafflist", "ping", "speed", "sb"}) bind(n, util);
    }

    /** Rutbe / yetki degisince her seyi yeniler. */
    public void refreshEverything() {
        permissions.applyAll();
        nameTags.updateAll();
        tabs.refreshAll();
        boards.updateAll();
    }

    /** /chaos reload */
    public void reloadAll() {
        reloadConfig();
        permissions.load();
        tabs.load();
        boards.reload();
        refreshEverything();
    }

    public DataStore data() { return data; }
    public PermissionManager permissions() { return permissions; }
    public NameTagManager nameTags() { return nameTags; }
    public BoardManager boards() { return boards; }
    public TabManager tabs() { return tabs; }
    public PvManager vaults() { return vaults; }
    public StaffManager staff() { return staff; }
    public TeleportManager teleports() { return teleports; }
    public WelcomeManager welcome() { return welcome; }
}
