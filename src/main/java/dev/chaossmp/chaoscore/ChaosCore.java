package dev.chaossmp.chaoscore;

import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.NamespacedKey;

import java.io.File;
import java.sql.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class ChaosCore extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {
    private Connection db;
    private final Map<UUID, UUID> replies = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> openVaults = new ConcurrentHashMap<>();
    private final Map<UUID, Scoreboard> boards = new ConcurrentHashMap<>();
    private NamespacedKey menuKey;

    @Override public void onEnable() {
        saveDefaultConfig();
        menuKey = new NamespacedKey(this, "menu_action");
        try { openDatabase(); } catch (SQLException e) { getLogger().severe("SQLite açılamadı: " + e.getMessage()); getServer().getPluginManager().disablePlugin(this); return; }
        for (String cmd : List.of("chaos","pv","msg","r","spawn","setspawn","sethome","home","delhome","bal","pay","eco")) {
            PluginCommand c = getCommand(cmd);
            if (c != null) { c.setExecutor(this); c.setTabCompleter(this); }
        }
        getServer().getPluginManager().registerEvents(this, this);
        long refresh = Math.max(20, getConfig().getLong("tab.refresh-ticks", 40));
        getServer().getScheduler().runTaskTimer(this, this::refreshOnline, 20L, refresh);
        getLogger().info("ChaosCore etkin. CHAOS SMP yönetim altyapısı hazır.");
    }
    @Override public void onDisable() { try { if (db != null && !db.isClosed()) db.close(); } catch (SQLException ignored) {} }

    private void openDatabase() throws SQLException {
        File f = new File(getDataFolder(), "chaoscore.db");
        getDataFolder().mkdirs();
        db = DriverManager.getConnection("jdbc:sqlite:" + f.getAbsolutePath());
        try (Statement s = db.createStatement()) {
            s.executeUpdate("CREATE TABLE IF NOT EXISTS users(uuid TEXT PRIMARY KEY, name TEXT NOT NULL, group_name TEXT NOT NULL DEFAULT 'default', balance REAL NOT NULL DEFAULT 250)");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS permissions(uuid TEXT NOT NULL, node TEXT NOT NULL, value INTEGER NOT NULL, PRIMARY KEY(uuid,node))");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS vaults(uuid TEXT NOT NULL, page INTEGER NOT NULL, contents TEXT NOT NULL, PRIMARY KEY(uuid,page))");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS homes(uuid TEXT NOT NULL, name TEXT NOT NULL, world TEXT NOT NULL, x REAL,y REAL,z REAL,yaw REAL,pitch REAL, PRIMARY KEY(uuid,name))");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS settings(key TEXT PRIMARY KEY, value TEXT NOT NULL)");
        }
    }
    private void ensureUser(Player p) {
        try (PreparedStatement q=db.prepareStatement("INSERT OR IGNORE INTO users(uuid,name,group_name,balance) VALUES(?,?, 'default', ?)")) {
            q.setString(1,p.getUniqueId().toString()); q.setString(2,p.getName()); q.setDouble(3,getConfig().getDouble("economy.starting-balance",250)); q.executeUpdate();
        } catch(SQLException e){ getLogger().warning(e.getMessage()); }
        try(PreparedStatement q=db.prepareStatement("UPDATE users SET name=? WHERE uuid=?")){q.setString(1,p.getName());q.setString(2,p.getUniqueId().toString());q.executeUpdate();}catch(SQLException ignored){}
    }
    private String group(UUID id) {
        try(PreparedStatement q=db.prepareStatement("SELECT group_name FROM users WHERE uuid=?")){q.setString(1,id.toString());try(ResultSet r=q.executeQuery()){if(r.next())return r.getString(1);}}catch(SQLException ignored){}
        return "default";
    }
    private double balance(UUID id) {
        try(PreparedStatement q=db.prepareStatement("SELECT balance FROM users WHERE uuid=?")){q.setString(1,id.toString());try(ResultSet r=q.executeQuery()){if(r.next())return r.getDouble(1);}}catch(SQLException ignored){}
        return 0;
    }
    private boolean hasNode(Player p,String node) {
        if(p.isOp() || p.hasPermission("chaos.admin")) return true;
        try(PreparedStatement q=db.prepareStatement("SELECT value FROM permissions WHERE uuid=? AND node=?")){q.setString(1,p.getUniqueId().toString());q.setString(2,node);try(ResultSet r=q.executeQuery()){if(r.next())return r.getInt(1)==1;}}catch(SQLException ignored){}
        String g=group(p.getUniqueId());
        return getConfig().getStringList("permissions."+g).contains(node);
    }
    private String prefix(String group) { return color(getConfig().getString("groups."+group+".prefix","&7OYUNCU")); }
    private String color(String s) { return ChatColor.translateAlternateColorCodes('&', s == null ? "" : s); }
    private String fmt(String s, Player p) {
        return color(s.replace("%player%",p.getName()).replace("%online%",String.valueOf(Bukkit.getOnlinePlayers().size()))
            .replace("%max%",String.valueOf(Bukkit.getMaxPlayers())).replace("%group%",ChatColor.stripColor(prefix(group(p.getUniqueId()))))
            .replace("%balance%",String.format(Locale.US,"%.2f",balance(p.getUniqueId()))));
    }
    private void refreshOnline() {
        for(Player p:Bukkit.getOnlinePlayers()) {
            List<String> h=getConfig().getStringList("tab.header"), f=getConfig().getStringList("tab.footer");
            p.setPlayerListHeaderFooter(h.stream().map(x->fmt(x,p)).reduce((a,b)->a+"\n"+b).orElse(""),
                f.stream().map(x->fmt(x,p)).reduce((a,b)->a+"\n"+b).orElse(""));
            p.setPlayerListName(prefix(group(p.getUniqueId()))+" "+ChatColor.WHITE+p.getName());
            updateBoard(p);
        }
    }
    private void updateBoard(Player p) {
        if(!getConfig().getBoolean("scoreboard.enabled",true)) return;
        Scoreboard b=Bukkit.getScoreboardManager().getNewScoreboard();
        Objective o=b.registerNewObjective("chaos","dummy",color(getConfig().getString("scoreboard.title","&5&lCHAOS SMP")));
        o.setDisplaySlot(DisplaySlot.SIDEBAR);
        String g=group(p.getUniqueId());
        Team nameTeam=b.registerNewTeam("cc_"+g.replaceAll("[^a-zA-Z0-9_]",""));
        nameTeam.setPrefix(prefix(g)+" "+ChatColor.WHITE);
        nameTeam.addEntry(p.getName());
        List<String> lines=getConfig().getStringList("scoreboard.lines");
        int score=lines.size(); Set<String> used=new HashSet<>();
        for(String raw:lines) {
            String line=fmt(raw,p); if(line.length()> entryLimit()) line=line.substring(0,entryLimit());
            while(!used.add(line)) line=line+"§r";
            o.getScore(line).setScore(score--);
        }
        p.setScoreboard(b); boards.put(p.getUniqueId(),b);
    }
    private int entryLimit(){return 40;}

    @EventHandler public void onJoin(PlayerJoinEvent e) {
        Player p=e.getPlayer(); boolean firstJoin=!p.hasPlayedBefore(); ensureUser(p);
        e.setJoinMessage(color("&8[&a+&8] &f"+p.getName()));
        boolean admin=p.isOp() || p.hasPermission("chaos.admin") || group(p.getUniqueId()).equalsIgnoreCase("owner") || group(p.getUniqueId()).equalsIgnoreCase("admin");
        String title=getConfig().getString("welcome.title","&5&lCHAOS SMP");
        String sub=getConfig().getString("welcome.subtitle","&fHoş geldin, &d%player%&f!");
        p.sendTitle(fmt(title,p),fmt(sub,p),10,65,20);
        try { p.playSound(p.getLocation(),Sound.valueOf(getConfig().getString(admin?"welcome.admin-sound":"welcome.player-sound",admin?"ENTITY_ENDER_DRAGON_GROWL":"BLOCK_NOTE_BLOCK_PLING")),1f,1f); } catch(IllegalArgumentException ignored){}
        if(firstJoin) {
            p.sendTitle(fmt(getConfig().getString("welcome.first-join-title","&dHoş geldin"),p),fmt(getConfig().getString("welcome.first-join-subtitle","&fKuralları oku."),p),10,100,20);
            Bukkit.getScheduler().runTaskLater(this,()->openWelcome(p),40L);
        }
        Bukkit.getScheduler().runTaskLater(this,()->refreshOnline(),2L);
    }
    @EventHandler public void onQuit(PlayerQuitEvent e){ e.setQuitMessage(color("&8[&c-&8] &f"+e.getPlayer().getName())); replies.remove(e.getPlayer().getUniqueId()); }
    @EventHandler public void onInventoryClick(InventoryClickEvent e) {
        if(!(e.getWhoClicked() instanceof Player p))return;
        if(openVaults.containsKey(p.getUniqueId()) && e.getView().getTitle().startsWith(color("&5&lCHAOS SMP &8- &dPV"))) {
            int page=openVaults.get(p.getUniqueId());
            Bukkit.getScheduler().runTask(this,()->saveVault(p,page,e.getView().getTopInventory()));
            return;
        }
        if(e.getView().getTitle().equals(color(getConfig().getString("menu.title","&5&lCHAOS SMP &8- &dMenü")))) {
            e.setCancelled(true);
            ItemStack item=e.getCurrentItem(); if(item==null||!item.hasItemMeta())return;
            String action=item.getItemMeta().getPersistentDataContainer().get(menuKey,PersistentDataType.STRING);
            if("rules".equals(action)) p.sendMessage(color("&5CHAOS SMP &7- Sunucu kurallarına web/Discord kanalından ulaşabilirsin."));
            if("commands".equals(action)) p.sendMessage(color("&dKomutlar: &f/spawn, /pv, /sethome, /home, /msg"));
            if("discord".equals(action)) p.sendMessage(color("&dDiscord: &f"+getConfig().getString("menu.discord","discord.gg/chaossmp")));
            p.closeInventory();
        }
    }
    @EventHandler public void onClose(InventoryCloseEvent e) {
        if(e.getPlayer() instanceof Player p && openVaults.containsKey(p.getUniqueId()) && e.getView().getTitle().startsWith(color("&5&lCHAOS SMP &8- &dPV"))) {
            saveVault(p,openVaults.remove(p.getUniqueId()),e.getView().getTopInventory());
        }
    }
    private void saveVault(Player p,int page,Inventory inv) {
        try {
            String data=InventoryCodec.encode(inv.getContents());
            try(PreparedStatement q=db.prepareStatement("INSERT INTO vaults(uuid,page,contents) VALUES(?,?,?) ON CONFLICT(uuid,page) DO UPDATE SET contents=excluded.contents")){
                q.setString(1,p.getUniqueId().toString());q.setInt(2,page);q.setString(3,data);q.executeUpdate();
            }
        }catch(Exception ex){getLogger().warning("PV kaydedilemedi: "+ex.getMessage());}
    }
    private void openVault(Player p,int page) {
        if(page<1||page>getConfig().getInt("vault.max-pages",5)){p.sendMessage(color("&cPV sayfası 1-5 arasında olmalı."));return;}
        Inventory inv=Bukkit.createInventory(p,Math.max(9,Math.min(6,getConfig().getInt("vault.rows",6))*9),color("&5&lCHAOS SMP &8- &dPV #"+page));
        try(PreparedStatement q=db.prepareStatement("SELECT contents FROM vaults WHERE uuid=? AND page=?")){q.setString(1,p.getUniqueId().toString());q.setInt(2,page);try(ResultSet r=q.executeQuery()){if(r.next())inv.setContents(InventoryCodec.decode(r.getString(1)));}}catch(Exception ex){p.sendMessage(color("&cPV verisi okunamadı."));}
        openVaults.put(p.getUniqueId(),page);p.openInventory(inv);
    }
    private void openWelcome(Player p) {
        Inventory inv=Bukkit.createInventory(null,27,color(getConfig().getString("menu.title","&5&lCHAOS SMP &8- &dMenü")));
        addMenuItem(inv,11,Material.BOOK,"&dSunucu Kuralları","rules");
        addMenuItem(inv,13,Material.COMPASS,"&dKomut Rehberi","commands");
        addMenuItem(inv,15,Material.NETHER_STAR,"&dDiscord","discord");
        p.openInventory(inv);
    }
    private void addMenuItem(Inventory inv,int slot,Material mat,String name,String action) {
        ItemStack it=new ItemStack(mat);ItemMeta m=it.getItemMeta();m.setDisplayName(color(name));m.getPersistentDataContainer().set(menuKey,PersistentDataType.STRING,action);it.setItemMeta(m);inv.setItem(slot,it);
    }
    private String arg(String[] a,int i,String def){return a.length>i?a[i]:def;}
    private void msg(CommandSender s,String m){s.sendMessage(color("&5&lCHAOS &8» &f"+m));}
    private boolean admin(CommandSender s){if(s.hasPermission("chaos.admin")||s.isOp())return true;msg(s,"&cBu komut için yetkin yok.");return false;}
    @Override public boolean onCommand(CommandSender s,Command c,String label,String[] a) {
        String cmd=c.getName().toLowerCase(Locale.ROOT);
        if(cmd.equals("chaos")) {
            if(a.length==0){msg(s,"&dChaosCore &7v1.0.0 | /chaos help");return true;}
            switch(a[0].toLowerCase()) {
                case "help" -> {msg(s,"&f/chaos reload, setgroup, permission, prefix, welcome, tab");}
                case "reload" -> {if(!admin(s))return true;reloadConfig();refreshOnline();msg(s,"&aAyarlar yenilendi.");}
                case "setgroup" -> {if(!admin(s)||a.length<3)return true;OfflinePlayer t=Bukkit.getOfflinePlayer(a[1]);try(PreparedStatement q=db.prepareStatement("INSERT INTO users(uuid,name,group_name,balance) VALUES(?,?,?,?) ON CONFLICT(uuid) DO UPDATE SET group_name=excluded.group_name")){q.setString(1,t.getUniqueId().toString());q.setString(2,a[1]);q.setString(3,a[2].toLowerCase());q.setDouble(4,getConfig().getDouble("economy.starting-balance",250));q.executeUpdate();msg(s,"&a"+a[1]+" grubu: "+a[2]);}catch(SQLException ex){msg(s,"&cVeritabanı hatası.");}refreshOnline();}
                case "permission" -> {if(!admin(s)||a.length<4)return true;OfflinePlayer t=Bukkit.getOfflinePlayer(a[1]);boolean allow=!a[3].equalsIgnoreCase("false")&&!a[3].equalsIgnoreCase("deny");try(PreparedStatement q=db.prepareStatement("INSERT INTO permissions(uuid,node,value) VALUES(?,?,?) ON CONFLICT(uuid,node) DO UPDATE SET value=excluded.value")){q.setString(1,t.getUniqueId().toString());q.setString(2,a[2]);q.setInt(3,allow?1:0);q.executeUpdate();msg(s,"&aYetki kaydedildi.");}catch(SQLException ex){msg(s,"&cVeritabanı hatası.");}}
                case "prefix" -> {if(!admin(s)||a.length<3)return true;getConfig().set("groups."+a[1].toLowerCase()+".prefix",String.join(" ",Arrays.copyOfRange(a,2,a.length)));saveConfig();refreshOnline();msg(s,"&aPrefix güncellendi.");}
                case "welcome" -> {if(!admin(s)||a.length<2)return true;getConfig().set("welcome.title",String.join(" ",Arrays.copyOfRange(a,1,a.length)));saveConfig();msg(s,"&aGiriş başlığı güncellendi.");}
                case "tab" -> {if(!admin(s)||a.length<3)return true;String key=a[1].equalsIgnoreCase("header")?"tab.header":"tab.footer";getConfig().set(key,List.of(String.join(" ",Arrays.copyOfRange(a,2,a.length))));saveConfig();refreshOnline();msg(s,"&aTAB metni güncellendi.");}
                default -> msg(s,"&cBilinmeyen alt komut. /chaos help");
            } return true;
        }
        if(cmd.equals("pv")) {if(!(s instanceof Player p))return true;int page=1;try{if(a.length>0)page=Integer.parseInt(a[0]);}catch(NumberFormatException ignored){}if(a.length>1&&!p.hasPermission("chaos.pv.others")){msg(s,"&cYetkin yok.");return true;}openVault(p,page);return true;}
        if(cmd.equals("msg")) {if(a.length<2){msg(s,"&cKullanım: /msg <oyuncu> <mesaj>");return true;}Player target=Bukkit.getPlayerExact(a[0]);if(target==null){msg(s,"&cOyuncu çevrimiçi değil.");return true;}String body=String.join(" ",Arrays.copyOfRange(a,1,a.length));msg(s,"&d» "+target.getName()+": &f"+body);msg(target,"&d« "+s.getName()+": &f"+body);if(s instanceof Player p)replies.put(p.getUniqueId(),target.getUniqueId());replies.put(target.getUniqueId(),s instanceof Player p?p.getUniqueId():target.getUniqueId());return true;}
        if(cmd.equals("r")) {if(!(s instanceof Player p)||a.length==0)return true;UUID id=replies.get(p.getUniqueId());Player target=id==null?null:Bukkit.getPlayer(id);if(target==null){msg(s,"&cYanıtlanacak oyuncu bulunamadı.");return true;}String body=String.join(" ",a);msg(p,"&d» "+target.getName()+": &f"+body);msg(target,"&d« "+p.getName()+": &f"+body);replies.put(target.getUniqueId(),p.getUniqueId());return true;}
        if(cmd.equals("setspawn")) {if(!admin(s)||!(s instanceof Player p))return true;try(PreparedStatement q=db.prepareStatement("INSERT INTO settings(key,value) VALUES('spawn',?) ON CONFLICT(key) DO UPDATE SET value=excluded.value")){q.setString(1,LocationCodec.encode(p.getLocation()));q.executeUpdate();msg(s,"&aSpawn ayarlandı.");}catch(SQLException ex){msg(s,"&cKaydedilemedi.");}return true;}
        if(cmd.equals("spawn")) {if(!(s instanceof Player p))return true;try(PreparedStatement q=db.prepareStatement("SELECT value FROM settings WHERE key='spawn'");ResultSet r=q.executeQuery()){if(r.next()){Location l=LocationCodec.decode(r.getString(1));if(l!=null)p.teleport(l);else msg(s,"&cSpawn dünyası bulunamadı.");}else msg(s,"&cSpawn henüz ayarlanmamış.");}catch(SQLException ex){msg(s,"&cVeritabanı hatası.");}return true;}
        if(cmd.equals("sethome")||cmd.equals("home")||cmd.equals("delhome")) {if(!(s instanceof Player p))return true;String name=arg(a,0,"default").toLowerCase();try{
            if(cmd.equals("sethome")){try(PreparedStatement q=db.prepareStatement("INSERT INTO homes(uuid,name,world,x,y,z,yaw,pitch) VALUES(?,?,?,?,?,?,?,?) ON CONFLICT(uuid,name) DO UPDATE SET world=excluded.world,x=excluded.x,y=excluded.y,z=excluded.z,yaw=excluded.yaw,pitch=excluded.pitch")){Location l=p.getLocation();q.setString(1,p.getUniqueId().toString());q.setString(2,name);q.setString(3,l.getWorld().getName());q.setDouble(4,l.getX());q.setDouble(5,l.getY());q.setDouble(6,l.getZ());q.setFloat(7,l.getYaw());q.setFloat(8,l.getPitch());q.executeUpdate();}msg(s,"&aEv kaydedildi: "+name);}
            else if(cmd.equals("delhome")){try(PreparedStatement q=db.prepareStatement("DELETE FROM homes WHERE uuid=? AND name=?")){q.setString(1,p.getUniqueId().toString());q.setString(2,name);msg(s,q.executeUpdate()>0?"&aEv silindi.":"&cBu isimde ev yok.");}}
            else {try(PreparedStatement q=db.prepareStatement("SELECT world,x,y,z,yaw,pitch FROM homes WHERE uuid=? AND name=?")){q.setString(1,p.getUniqueId().toString());q.setString(2,name);try(ResultSet r=q.executeQuery()){if(!r.next()){msg(s,"&cEv bulunamadı.");return true;}World w=Bukkit.getWorld(r.getString(1));if(w==null){msg(s,"&cDünya yüklenmemiş.");return true;}p.teleport(new Location(w,r.getDouble(2),r.getDouble(3),r.getDouble(4),r.getFloat(5),r.getFloat(6)));}}}
        }catch(SQLException ex){msg(s,"&cVeritabanı hatası.");}return true;}
        if(cmd.equals("bal")) {if(!(s instanceof Player p)&&a.length==0)return true;OfflinePlayer target=a.length>0?Bukkit.getOfflinePlayer(a[0]):(Player)s;msg(s,"&dBakiye: &f"+String.format(Locale.US,"%.2f",balance(target.getUniqueId()))+getConfig().getString("economy.currency-symbol","₺"));return true;}
        if(cmd.equals("pay")) {if(!(s instanceof Player p)||a.length<2)return true;Player target=Bukkit.getPlayerExact(a[0]);double amount;try{amount=Double.parseDouble(a[1]);}catch(NumberFormatException ex){msg(s,"&cGeçersiz miktar.");return true;}if(target==null||target.equals(p)||amount<=0||balance(p.getUniqueId())<amount){msg(s,"&cİşlem yapılamadı.");return true;}transfer(p,target,amount);return true;}
        if(cmd.equals("eco")) {if(!admin(s)||a.length<3)return true;OfflinePlayer target=Bukkit.getOfflinePlayer(a[2]);double amount;try{amount=Double.parseDouble(a.length>3?a[3]:"0");}catch(NumberFormatException ex){msg(s,"&cGeçersiz miktar.");return true;}String op=a[0].toLowerCase();try(PreparedStatement q=db.prepareStatement("UPDATE users SET balance=CASE WHEN ?='set' THEN ? WHEN ?='give' THEN balance+? ELSE MAX(0,balance-?) END WHERE uuid=?")){q.setString(1,op);q.setDouble(2,amount);q.setString(3,op);q.setDouble(4,amount);q.setDouble(5,amount);q.setString(6,target.getUniqueId().toString());q.executeUpdate();msg(s,"&aEkonomi güncellendi.");}catch(SQLException ex){msg(s,"&cVeritabanı hatası.");}return true;}
        return false;
    }
    private void transfer(Player from,Player to,double amount) {
        try {db.setAutoCommit(false);try(PreparedStatement a=db.prepareStatement("UPDATE users SET balance=balance-? WHERE uuid=? AND balance>=?");PreparedStatement b=db.prepareStatement("UPDATE users SET balance=balance+? WHERE uuid=?")){a.setDouble(1,amount);a.setString(2,from.getUniqueId().toString());a.setDouble(3,amount);if(a.executeUpdate()!=1){db.rollback();msg(from,"&cYetersiz bakiye.");return;}b.setDouble(1,amount);b.setString(2,to.getUniqueId().toString());b.executeUpdate();db.commit();}finally{db.setAutoCommit(true);}msg(from,"&a"+to.getName()+" oyuncusuna "+amount+" gönderildi.");msg(to,"&a"+from.getName()+" sana "+amount+" gönderdi.");}catch(SQLException ex){try{db.rollback();db.setAutoCommit(true);}catch(SQLException ignored){}msg(from,"&cÖdeme başarısız.");}
    }
    @Override public List<String> onTabComplete(CommandSender s,Command c,String a,String[] args) {
        if(c.getName().equalsIgnoreCase("chaos")&&args.length==1)return List.of("help","reload","setgroup","permission","prefix","welcome","tab").stream().filter(x->x.startsWith(args[0].toLowerCase())).toList();
        return Collections.emptyList();
    }
    private static final class LocationCodec {
        static String encode(Location l){return l.getWorld().getName()+","+l.getX()+","+l.getY()+","+l.getZ()+","+l.getYaw()+","+l.getPitch();}
        static Location decode(String s){try{String[] a=s.split(",");World w=Bukkit.getWorld(a[0]);return w==null?null:new Location(w,Double.parseDouble(a[1]),Double.parseDouble(a[2]),Double.parseDouble(a[3]),Float.parseFloat(a[4]),Float.parseFloat(a[5]));}catch(Exception e){return null;}}
    }
    private static final class InventoryCodec {
        static String encode(ItemStack[] items) throws Exception {
            StringBuilder out=new StringBuilder();
            for(int i=0;i<items.length;i++){if(i>0)out.append(';');ItemStack it=items[i];if(it==null||it.getType().isAir())continue;out.append(i).append(':').append(Base64.getEncoder().encodeToString(it.serializeAsBytes()));}
            return out.toString();
        }
        static ItemStack[] decode(String data) throws Exception {
            ItemStack[] items=new ItemStack[54];if(data==null||data.isBlank())return items;
            for(String part:data.split(";")){String[] a=part.split(":",2);if(a.length==2){int i=Integer.parseInt(a[0]);if(i>=0&&i<items.length)items[i]=ItemStack.deserializeBytes(Base64.getDecoder().decode(a[1]));}}
            return items;
        }
    }
}
