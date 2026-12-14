package net.chaossmp.core;

import net.chaossmp.core.command.*;
import net.chaossmp.core.gui.MenuListener;
import net.chaossmp.core.gui.Menus;
import net.chaossmp.core.listener.AuthListener;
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
    private AuthManager auth;
    private SkinManager skins;
    private PunishManager punish;
    private AntiCheatManager ac;
    private UserManager users;
    private GuideManager guide;
    private WandManager wand;
    private PackManager packs;
    private BossBarManager bossbar;
    private Menus menus;

    private volatile boolean maintenance;
    private volatile boolean chatLocked;
    private volatile boolean acEnabled;

    public static ChaosCore get() {
        return instance;
    }

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        saveIfMissing("groups.yml");
        saveIfMissing("tab.yml");
        saveIfMissing("guide.yml");

        data = new DataStore(this);
        maintenance = data.flag("maintenance", false);
        chatLocked = data.flag("chatlock", false);
        acEnabled = data.flag("anticheat", true);

        permissions = new PermissionManager(this);
        nameTags = new NameTagManager(this);
        boards = new BoardManager(this);
        tabs = new TabManager(this);
        vaults = new PvManager(this);
        staff = new StaffManager(this);
        teleports = new TeleportManager(this);
        welcome = new WelcomeManager(this);
        auth = new AuthManager(this);
        skins = new SkinManager(this);
        punish = new PunishManager(this);
        ac = new AntiCheatManager(this);
        users = new UserManager(this);
        guide = new GuideManager(this);
        wand = new WandManager(this);
        packs = new PackManager(this);
        bossbar = new BossBarManager(this);
        menus = new Menus(this);
        listener = new PlayerListener(this);

        var pm = Bukkit.getPluginManager();
        pm.registerEvents(new AuthListener(this), this);
        pm.registerEvents(listener, this);
        pm.registerEvents(vaults, this);
        pm.registerEvents(teleports, this);
        pm.registerEvents(punish, this);
        pm.registerEvents(ac, this);
        pm.registerEvents(users, this);
        pm.registerEvents(wand, this);
        pm.registerEvents(packs, this);
        pm.registerEvents(new MenuListener(), this);

        registerCommands();
        wand.start();

        // saniyede bir: giris hatirlatma, AFK, tab, scoreboard, bossbar, vanish actionbar
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            auth.tick();
            users.tick();
            staff.tick();
            bossbar.tick();
            tabs.refreshAll();
            boards.updateAll();
        }, 20L, 20L);

        // /reload veya eklenti sonradan yuklenirse cevrimici oyunculari kur
        for (Player p : Bukkit.getOnlinePlayers()) listener.handleJoin(p);
        getLogger().info("ChaosCore aktif - CHAOS SMP");
    }

    @Override
    public void onDisable() {
        if (vaults != null) vaults.closeAll();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (permissions != null) permissions.unload(p);
            if (bossbar != null) bossbar.hide(p);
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

    private void bindAll(TabExecutor executor, String... names) {
        for (String n : names) bind(n, executor);
    }

    private void registerCommands() {
        bind("chaos", new ChaosCommand(this));
        bind("rank", new RankCommand(this));
        bind("tab", new TabCommand(this));
        bind("pv", new PvCommand(this));
        bind("ac", new AcCommand(this));

        bindAll(new InfoCommand(this), "kurallar", "discord", "magaza");
        bindAll(new AuthCommands(this), "register", "login", "changepassword", "unregister");
        bindAll(new PunishCommands(this), "at", "yasakla", "tempban", "unban", "mute", "unmute", "freeze", "warn", "warnings");
        bindAll(new TeleportCommands(this), "spawn", "setspawn", "home", "sethome", "delhome", "homes", "tpa", "tpaccept", "tpdeny");
        bindAll(new UtilCommands(this), "vanish", "fly", "god", "heal", "feed", "gm", "invsee", "ec", "clearchat",
                "broadcast", "staffchat", "staffmode", "stafflist", "ping", "speed", "sb");
        bindAll(new MoreCommands(this), "msg", "r", "ignore", "afk", "near", "back", "rtp", "warp", "warps", "setwarp",
                "delwarp", "hat", "trash", "workbench", "seen", "playtime", "list", "report", "rehber", "komutlar",
                "menu", "panel", "skin", "paket");
        bindAll(new WandCommands(this), "ozelcubukal", "/pos1", "/pos2", "/desel", "/size", "/set", "/replace",
                "/walls", "/sphere", "/cyl", "/copy", "/paste", "/undo", "/redo");
    }

    /** Giris (veya oturum) dogrulandiktan sonra: yetkiler, skin ve gorseller. */
    public void onAuthenticated(Player p) {
        permissions.apply(p);
        users.loadIgnores(p);
        skins.applySaved(p);
        nameTags.update(p);
        tabs.refresh(p);
        boards.render(p);
        listener.tryStart(p);
    }

    /** Rutbe / yetki degisince her seyi yeniler. */
    public void refreshEverything() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (auth.isAuthed(p)) permissions.apply(p);
        }
        nameTags.updateAll();
        tabs.refreshAll();
        boards.updateAll();
    }

    /** /chaos reload */
    public void reloadAll() {
        reloadConfig();
        permissions.load();
        tabs.load();
        guide.load();
        bossbar.rebuild();
        boards.reload();
        refreshEverything();
    }

    // ---------------------------------------------------------------- calisma zamani bayraklari

    public boolean maintenance() { return maintenance; }

    public void setMaintenance(boolean v) {
        maintenance = v;
        data.setFlag("maintenance", v);
    }

    public boolean chatLocked() { return chatLocked; }

    public void setChatLocked(boolean v) {
        chatLocked = v;
        data.setFlag("chatlock", v);
    }

    public boolean acEnabled() { return acEnabled; }

    public void setAcEnabled(boolean v) {
        acEnabled = v;
        data.setFlag("anticheat", v);
    }

    // ---------------------------------------------------------------- erisimciler

    public DataStore data() { return data; }
    public PermissionManager permissions() { return permissions; }
    public NameTagManager nameTags() { return nameTags; }
    public BoardManager boards() { return boards; }
    public TabManager tabs() { return tabs; }
    public PvManager vaults() { return vaults; }
    public StaffManager staff() { return staff; }
    public TeleportManager teleports() { return teleports; }
    public WelcomeManager welcome() { return welcome; }
    public PlayerListener listener() { return listener; }
    public AuthManager auth() { return auth; }
    public SkinManager skins() { return skins; }
    public PunishManager punish() { return punish; }
    public AntiCheatManager ac() { return ac; }
    public UserManager users() { return users; }
    public GuideManager guide() { return guide; }
    public WandManager wand() { return wand; }
    public PackManager packs() { return packs; }
    public BossBarManager bossbar() { return bossbar; }
    public Menus menus() { return menus; }
}
