package dev.chaossmp.chaoscore;

import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.*;
import org.bukkit.util.StringUtil;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.*;
import java.sql.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class ChaosCore extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {
    private Connection db;
    private final Set<UUID> authenticated = ConcurrentHashMap.newKeySet();
    private final Set<UUID> frozen = ConcurrentHashMap.newKeySet();
    private final Set<UUID> vanished = ConcurrentHashMap.newKeySet();
    private final Map<UUID,UUID> replies = new ConcurrentHashMap<>();
    private final Map<UUID,Integer> vaultPage = new ConcurrentHashMap<>();
    private final NamespacedKey actionKey = new NamespacedKey(this,"action");
    private boolean chatLocked;

    @Override public void onEnable() {
        saveDefaultConfig();
        if (getConfig().getBoolean("auth.enabled") && getConfig().getBoolean("auth.offline-mode-only") && Bukkit.getOnlineMode()) {
            getLogger().severe("Auth etkin ancak sunucu online-mode=true. Mojang oturumu varken parola sistemi gereksizdir. config.yml auth.enabled=false yapın.");
            getServer().getPluginManager().disablePlugin(this); return;
        }
        try { database(); } catch (SQLException e) { getLogger().severe("SQLite başlatılamadı: "+e.getMessage()); getServer().getPluginManager().disablePlugin(this); return; }
        for (String name : List.of("chaos","register","login","changepassword","pv","msg","r","spawn","setspawn","sethome","home","delhome","bal","pay","eco","fly","vanish","heal","feed","gm","invsee","enderchest","broadcast","staffchat","freeze","clearchat","chatlock")) {
            PluginCommand c=getCommand(name); if(c!=null){c.setExecutor(this);c.setTabCompleter(this);}
        }
        getServer().getPluginManager().registerEvents(this,this);
        long ticks=Math.max(20,getConfig().getLong("tab.refresh-ticks",20));
        getServer().getScheduler().runTaskTimer(this,this::refreshVisuals,20,ticks);
        getLogger().info("ChaosCore 2.0.0 enabled for CHAOS SMP.");
    }
    @Override public void onDisable(){try{if(db!=null&&!db.isClosed())db.close();}catch(SQLException ignored){}}
    private void database() throws SQLException {
        getDataFolder().mkdirs(); db=DriverManager.getConnection("jdbc:sqlite:"+new java.io.File(getDataFolder(),"chaoscore.db").getAbsolutePath());
        try(Statement s=db.createStatement()){
            s.executeUpdate("PRAGMA journal_mode=WAL");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS users(uuid TEXT PRIMARY KEY,name TEXT NOT NULL,group_name TEXT NOT NULL DEFAULT 'default',balance REAL NOT NULL DEFAULT 250,password_hash TEXT,salt TEXT)");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS permissions(uuid TEXT NOT NULL,node TEXT NOT NULL,value INTEGER NOT NULL,PRIMARY KEY(uuid,node))");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS vaults(uuid TEXT NOT NULL,page INTEGER NOT NULL,contents TEXT NOT NULL,PRIMARY KEY(uuid,page))");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS homes(uuid TEXT NOT NULL,name TEXT NOT NULL,world TEXT NOT NULL,x REAL,y REAL,z REAL,yaw REAL,pitch REAL,PRIMARY KEY(uuid,name))");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS settings(key TEXT PRIMARY KEY,value TEXT NOT NULL)");
        }
    }
    private String c(String s){return ChatColor.translateAlternateColorCodes('&',s==null?"":s);}
    private void tell(CommandSender s,String m){s.sendMessage(c("&8[&5CHAOS&8] &r"+m));}
    private boolean staff(CommandSender s){if(s.hasPermission("chaos.staff")||s.hasPermission("chaos.admin")||s.isOp())return true;tell(s,"&cBu işlem için yetkin yok.");return false;}
    private boolean admin(CommandSender s){if(s.hasPermission("chaos.admin")||s.isOp())return true;tell(s,"&cBu işlem için yönetici yetkisi gerekiyor.");return false;}
    private void ensure(Player p){
        try(PreparedStatement q=db.prepareStatement("INSERT OR IGNORE INTO users(uuid,name,group_name,balance) VALUES(?,?,'default',?)")){
            q.setString(1,p.getUniqueId().toString());q.setString(2,p.getName());q.setDouble(3,getConfig().getDouble("economy.starting-balance",250));q.executeUpdate();
        }catch(SQLException e){getLogger().warning(e.getMessage());}
        try(PreparedStatement q=db.prepareStatement("UPDATE users SET name=? WHERE uuid=?")){q.setString(1,p.getName());q.setString(2,p.getUniqueId().toString());q.executeUpdate();}catch(SQLException ignored){}
    }
    private String group(UUID id){
        try(PreparedStatement q=db.prepareStatement("SELECT group_name FROM users WHERE uuid=?")){q.setString(1,id.toString());try(ResultSet r=q.executeQuery()){if(r.next())return r.getString(1);}}catch(SQLException ignored){}return "default";
    }
    private String prefix(String g){return c(getConfig().getString("groups."+g+".prefix","&7OYUNCU"));}
    private double balance(UUID id){
        try(PreparedStatement q=db.prepareStatement("SELECT balance FROM users WHERE uuid=?")){q.setString(1,id.toString());try(ResultSet r=q.executeQuery()){if(r.next())return r.getDouble(1);}}catch(SQLException ignored){}return 0;
    }
    private String rank(Player p){return ChatColor.stripColor(prefix(group(p.getUniqueId())));}
    private String ph(String in,Player p){
        return c(in.replace("%player%",p.getName()).replace("%rank%",rank(p)).replace("%balance%",String.format(Locale.US,"%,.2f",balance(p.getUniqueId())))
            .replace("%online%",String.valueOf(Bukkit.getOnlinePlayers().size())).replace("%max%",String.valueOf(Bukkit.getMaxPlayers()))
            .replace("%world%",p.getWorld().getName()).replace("%ping%",String.valueOf(p.getPing())));
    }
    private void refreshVisuals(){
        for(Player p:Bukkit.getOnlinePlayers()){
            if(!isAuthed(p))continue;
            List<String> h=getConfig().getStringList("tab.header"),f=getConfig().getStringList("tab.footer");
            p.setPlayerListHeaderFooter(h.stream().map(x->ph(x,p)).reduce((a,b)->a+"\n"+b).orElse(""),
                f.stream().map(x->ph(x,p)).reduce((a,b)->a+"\n"+b).orElse(""));
            p.setPlayerListName(prefix(group(p.getUniqueId()))+" "+ChatColor.WHITE+p.getName());
            updateBoard(p);
        }
        updateNameTeams();
    }
    private void updateBoard(Player p){
        if(!getConfig().getBoolean("scoreboard.enabled",true))return;
        Scoreboard b=Bukkit.getScoreboardManager().getNewScoreboard();
        Objective o=b.registerNewObjective("chaos","dummy",c(getConfig().getString("scoreboard.title","&5&lCHAOS SMP")));
        o.setDisplaySlot(DisplaySlot.SIDEBAR);
        List<String> lines=getConfig().getStringList("scoreboard.lines");int score=lines.size();Set<String> used=new HashSet<>();
        for(String raw:lines){
            String line=ph(raw,p);if(line.length()>40)line=line.substring(0,40);
            while(!used.add(line)){line=line+"§r";if(line.length()>40)line=line.substring(0,40);}
            o.getScore(line).setScore(score--);
        }
        p.setScoreboard(b);
    }
    private void updateNameTeams(){
        for(Player viewer:Bukkit.getOnlinePlayers()){
            Scoreboard b=viewer.getScoreboard();
            for(String g:getConfig().getConfigurationSection("groups").getKeys(false)){
                String teamName=("cc_"+g).substring(0,Math.min(16,("cc_"+g).length()));
                Team t=b.getTeam(teamName);if(t==null)t=b.registerNewTeam(teamName);
                t.setPrefix(prefix(g)+" ");t.setColor(ChatColor.WHITE);
            }
            for(Player target:Bukkit.getOnlinePlayers()){
                Team t=b.getTeam(("cc_"+group(target.getUniqueId())).substring(0,Math.min(16,("cc_"+group(target.getUniqueId())).length())));
                if(t!=null){for(Team other:b.getTeams())if(other.hasEntry(target.getName())&&other!=t)other.removeEntry(target.getName());t.addEntry(target.getName());}
            }
        }
    }
    private boolean isAuthed(Player p){return !getConfig().getBoolean("auth.enabled",true)||authenticated.contains(p.getUniqueId())||Bukkit.getOnlineMode();}
    @EventHandler public void join(PlayerJoinEvent e){
        Player p=e.getPlayer();ensure(p);e.setJoinMessage(c("&8[&a+&8] &f"+p.getName()));
        boolean first=!p.hasPlayedBefore();
        if(getConfig().getBoolean("auth.enabled",true)&&!Bukkit.getOnlineMode()){
            authenticated.remove(p.getUniqueId());p.sendTitle(c("&5&lCHAOS SMP"),c("&fLütfen giriş yap veya kayıt ol."),5,50,10);
            p.sendMessage(c("&8&m--------------------------------"));
            tell(p,"&dGiriş yapmak için &f/login <şifre>");
            tell(p,"&dKayıt olmak için &f/register <şifre> <şifre>");
            tell(p,"&7Giriş süren: &f"+getConfig().getInt("auth.login-timeout-seconds",60)+" saniye");
            p.setWalkSpeed(0);p.setFlySpeed(0);
            int timeout=getConfig().getInt("auth.login-timeout-seconds",60);
            Bukkit.getScheduler().runTaskLater(this,()->{if(p.isOnline()&&!isAuthed(p))p.kickPlayer(c("&cGiriş süresi doldu. Tekrar bağlan."));},timeout*20L);
            return;
        }
        authenticated.add(p.getUniqueId());
        welcome(p,first);
        Bukkit.getScheduler().runTaskLater(this,this::refreshVisuals,2L);
    }
    private void welcome(Player p,boolean first){
        p.setWalkSpeed(.2f);p.setFlySpeed(.1f);
        boolean a=p.isOp()||p.hasPermission("chaos.admin")||Set.of("owner","admin").contains(group(p.getUniqueId()));
        String title=getConfig().getString("welcome.title","&5&lCHAOS SMP");
        p.sendTitle(ph(title,p),ph(getConfig().getString("welcome.subtitle","&fHoş geldin, &d%player%"),p),10,65,20);
        try{p.playSound(p.getLocation(),Sound.valueOf(getConfig().getString(a?"welcome.admin-sound":"welcome.player-sound",a?"UI_TOAST_CHALLENGE_COMPLETE":"BLOCK_NOTE_BLOCK_PLING")),1,1);}catch(Exception ignored){}
        if(first){p.sendTitle(ph(getConfig().getString("welcome.first-join-title"),p),ph(getConfig().getString("welcome.first-join-subtitle"),p),10,90,20);Bukkit.getScheduler().runTaskLater(this,()->welcomeMenu(p),30);}
    }
    @EventHandler public void quit(PlayerQuitEvent e){e.setQuitMessage(c("&8[&c-&8] &f"+e.getPlayer().getName()));authenticated.remove(e.getPlayer().getUniqueId());frozen.remove(e.getPlayer().getUniqueId());vanished.remove(e.getPlayer().getUniqueId());replies.remove(e.getPlayer().getUniqueId());}
    @EventHandler public void move(PlayerMoveEvent e){
        Player p=e.getPlayer();if(!isAuthed(p)){if(e.getTo()!=null&&(e.getFrom().getBlockX()!=e.getTo().getBlockX()||e.getFrom().getBlockY()!=e.getTo().getBlockY()||e.getFrom().getBlockZ()!=e.getTo().getBlockZ()))e.setTo(e.getFrom());return;}
        if(frozen.contains(p.getUniqueId())&&e.getTo()!=null&&(e.getFrom().getX()!=e.getTo().getX()||e.getFrom().getY()!=e.getTo().getY()||e.getFrom().getZ()!=e.getTo().getZ()))e.setTo(e.getFrom());
    }
    @EventHandler public void chat(AsyncPlayerChatEvent e){Player p=e.getPlayer();if(!isAuthed(p)){e.setCancelled(true);return;}if(chatLocked&&!p.hasPermission("chaos.staff")){e.setCancelled(true);tell(p,"&cSohbet şu anda kilitli.");return;}}
    @EventHandler public void interact(PlayerInteractEvent e){if(!isAuthed(e.getPlayer()))e.setCancelled(true);}
    @EventHandler public void damage(EntityDamageEvent e){if(e.getEntity() instanceof Player p&&!isAuthed(p))e.setCancelled(true);}
    @EventHandler public void drop(PlayerDropItemEvent e){if(!isAuthed(e.getPlayer()))e.setCancelled(true);}
    @EventHandler public void commandPreprocess(PlayerCommandPreprocessEvent e){
        Player p=e.getPlayer();if(isAuthed(p))return;
        String root=e.getMessage().substring(1).split(" ")[0].toLowerCase(Locale.ROOT);
        if(!getConfig().getStringList("auth.allow-commands-before-login").contains(root)){e.setCancelled(true);tell(p,"&cÖnce giriş yapmalısın. &f/login <şifre>");}
    }
    @EventHandler public void invClick(InventoryClickEvent e){
        if(!(e.getWhoClicked() instanceof Player p))return;
        if(!isAuthed(p)){e.setCancelled(true);return;}
        if(e.getView().getTitle().equals(c(getConfig().getString("menu.title")))){
            e.setCancelled(true);ItemStack it=e.getCurrentItem();if(it==null||!it.hasItemMeta())return;
            String action=it.getItemMeta().getPersistentDataContainer().get(actionKey,PersistentDataType.STRING);
            if("rules".equals(action))tell(p,"&dKurallar: &fHile, hakaret, reklam ve istismar yasaktır.");
            if("commands".equals(action))tell(p,"&d/spawn, /pv, /sethome, /home, /msg, /bal");
            if("discord".equals(action))tell(p,"&dDiscord: &f"+getConfig().getString("menu.discord"));
            p.closeInventory();
        }
    }
    @EventHandler public void invClose(InventoryCloseEvent e){
        if(e.getPlayer() instanceof Player p&&vaultPage.containsKey(p.getUniqueId())&&e.getView().getTitle().startsWith(c("&5&lCHAOS SMP &8• &dKişisel Kasa"))){
            saveVault(p,vaultPage.remove(p.getUniqueId()),e.getView().getTopInventory());
        }
    }
    private void welcomeMenu(Player p){
        Inventory inv=Bukkit.createInventory(null,27,c(getConfig().getString("menu.title")));
        menuItem(inv,11,Material.WRITTEN_BOOK,"&dSunucu Kuralları","rules");
        menuItem(inv,13,Material.COMPASS,"&dKomut Rehberi","commands");
        menuItem(inv,15,Material.NETHER_STAR,"&dDiscord","discord");p.openInventory(inv);
    }
    private void menuItem(Inventory inv,int slot,Material mat,String name,String action){
        ItemStack i=new ItemStack(mat);ItemMeta m=i.getItemMeta();m.setDisplayName(c(name));m.getPersistentDataContainer().set(actionKey,PersistentDataType.STRING,action);i.setItemMeta(m);inv.setItem(slot,i);
    }
    private String salt(){byte[] b=new byte[16];new SecureRandom().nextBytes(b);return Base64.getEncoder().encodeToString(b);}
    private String hash(String password,String salt)throws Exception{
        PBEKeySpec spec=new PBEKeySpec(password.toCharArray(),Base64.getDecoder().decode(salt),120000,256);
        byte[] out=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();spec.clearPassword();return Base64.getEncoder().encodeToString(out);
    }
    private boolean passwordMatches(UUID id,String password){
        try(PreparedStatement q=db.prepareStatement("SELECT password_hash,salt FROM users WHERE uuid=?")){q.setString(1,id.toString());try(ResultSet r=q.executeQuery()){if(!r.next()||r.getString(1)==null)return false;return MessageDigest.isEqual(Base64.getDecoder().decode(r.getString(1)),Base64.getDecoder().decode(hash(password,r.getString(2))));}}catch(Exception ex){return false;}
    }
    private void openVault(Player p,int page){
        int max=getConfig().getInt("vault.pages",5);if(page<1||page>max){tell(p,"&cKasa sayfası 1-"+max+" arasında olmalı.");return;}
        Inventory inv=Bukkit.createInventory(p,getConfig().getInt("vault.rows",6)*9,c("&5&lCHAOS SMP &8• &dKişisel Kasa #"+page));
        try(PreparedStatement q=db.prepareStatement("SELECT contents FROM vaults WHERE uuid=? AND page=?")){q.setString(1,p.getUniqueId().toString());q.setInt(2,page);try(ResultSet r=q.executeQuery()){if(r.next()){String[] parts=r.getString(1).split(";");for(String part:parts){String[] a=part.split(":",2);if(a.length==2)inv.setItem(Integer.parseInt(a[0]),ItemStack.deserializeBytes(Base64.getDecoder().decode(a[1])));}}}}catch(Exception ex){tell(p,"&cKasa verisi okunamadı.");return;}
        vaultPage.put(p.getUniqueId(),page);p.openInventory(inv);
    }
    private void saveVault(Player p,int page,Inventory inv){
        try{StringJoiner j=new StringJoiner(";");ItemStack[] items=inv.getContents();for(int i=0;i<items.length;i++)if(items[i]!=null&&!items[i].getType().isAir())j.add(i+":"+Base64.getEncoder().encodeToString(items[i].serializeAsBytes()));
            try(PreparedStatement q=db.prepareStatement("INSERT INTO vaults(uuid,page,contents) VALUES(?,?,?) ON CONFLICT(uuid,page) DO UPDATE SET contents=excluded.contents")){q.setString(1,p.getUniqueId().toString());q.setInt(2,page);q.setString(3,j.toString());q.executeUpdate();}
        }catch(Exception ex){getLogger().warning("PV save failed: "+ex.getMessage());}
    }
    private void setBalance(UUID id,double amount)throws SQLException{try(PreparedStatement q=db.prepareStatement("UPDATE users SET balance=? WHERE uuid=?")){q.setDouble(1,amount);q.setString(2,id.toString());q.executeUpdate();}}
    private void openPlayerInv(Player viewer,Player target,boolean ender){viewer.openInventory(ender?target.getEnderChest():target.getInventory());}
    private Player target(String name){return Bukkit.getPlayerExact(name);}
    private String join(String[] a,int start){return String.join(" ",Arrays.copyOfRange(a,start,a.length));}

    @Override public boolean onCommand(CommandSender s,Command command,String label,String[] a){
        String cmd=command.getName().toLowerCase(Locale.ROOT);
        if(cmd.equals("register")){
            if(!(s instanceof Player p))return true;if(isAuthed(p)){tell(p,"&cZaten giriş yaptın.");return true;}
            if(a.length<2||!a[0].equals(a[1])){tell(p,"&cKullanım: /register <şifre> <şifre>");return true;}
            int min=getConfig().getInt("auth.min-password-length",8),max=getConfig().getInt("auth.max-password-length",64);
            if(a[0].length()<min||a[0].length()>max){tell(p,"&cŞifre uzunluğu "+min+"-"+max+" karakter olmalı.");return true;}
            try{String salt=salt(),hash=hash(a[0],salt);try(PreparedStatement q=db.prepareStatement("UPDATE users SET password_hash=?,salt=? WHERE uuid=? AND password_hash IS NULL")){q.setString(1,hash);q.setString(2,salt);q.setString(3,p.getUniqueId().toString());if(q.executeUpdate()!=1){tell(p,"&cZaten kayıtlısın. /login <şifre>");return true;}}authenticated.add(p.getUniqueId());welcome(p,!p.hasPlayedBefore());tell(p,"&aKayıt tamamlandı. Hoş geldin!");}
            catch(Exception ex){tell(p,"&cKayıt başarısız oldu.");}return true;
        }
        if(cmd.equals("login")){
            if(!(s instanceof Player p))return true;if(isAuthed(p)){tell(p,"&cZaten giriş yaptın.");return true;}if(a.length<1){tell(p,"&cKullanım: /login <şifre>");return true;}
            if(passwordMatches(p.getUniqueId(),a[0])){authenticated.add(p.getUniqueId());welcome(p,false);tell(p,"&aBaşarıyla giriş yaptın.");refreshVisuals();}
            else tell(p,"&cŞifre yanlış veya henüz kayıt olmadın. /register <şifre> <şifre>");return true;
        }
        if(cmd.equals("changepassword")){
            if(!(s instanceof Player p)||!isAuthed(p))return true;if(a.length<2){tell(p,"&cKullanım: /changepassword <eski> <yeni>");return true;}
            if(!passwordMatches(p.getUniqueId(),a[0])){tell(p,"&cMevcut şifre yanlış.");return true;}
            try{String salt=salt(),hash=hash(a[1],salt);try(PreparedStatement q=db.prepareStatement("UPDATE users SET password_hash=?,salt=? WHERE uuid=?")){q.setString(1,hash);q.setString(2,salt);q.setString(3,p.getUniqueId().toString());q.executeUpdate();}tell(p,"&aŞifren değiştirildi.");}catch(Exception ex){tell(p,"&cŞifre değiştirilemedi.");}return true;
        }
        if(s instanceof Player pl&&!isAuthed(pl)){tell(pl,"&cÖnce giriş yapmalısın.");return true;}
        if(cmd.equals("chaos")){
            if(a.length==0){tell(s,"&dChaosCore 2.0 &8• &f/chaos help");return true;}
            switch(a[0].toLowerCase()){
                case "help" -> tell(s,"&f/chaos panel, reload, setgroup, prefix, tab, scoreboard, help");
                case "reload" -> {if(!admin(s))return true;reloadConfig();refreshVisuals();tell(s,"&aConfig yenilendi.");}
                case "panel" -> {if(!(s instanceof Player p)||!staff(s))return true;adminPanel(p);}
                case "setgroup" -> {if(!admin(s)||a.length<3)return true;OfflinePlayer t=Bukkit.getOfflinePlayer(a[1]);try(PreparedStatement q=db.prepareStatement("UPDATE users SET group_name=? WHERE uuid=?")){q.setString(1,a[2].toLowerCase());q.setString(2,t.getUniqueId().toString());if(q.executeUpdate()==0){try(PreparedStatement ins=db.prepareStatement("INSERT INTO users(uuid,name,group_name,balance) VALUES(?,?,?,?)")){ins.setString(1,t.getUniqueId().toString());ins.setString(2,a[1]);ins.setString(3,a[2].toLowerCase());ins.setDouble(4,getConfig().getDouble("economy.starting-balance"));ins.executeUpdate();}}tell(s,"&a"+a[1]+" grubu "+a[2]+" olarak ayarlandı.");refreshVisuals();}catch(SQLException ex){tell(s,"&cDB hatası.");}}
                case "prefix" -> {if(!admin(s)||a.length<3)return true;getConfig().set("groups."+a[1].toLowerCase()+".prefix",join(a,2));saveConfig();refreshVisuals();tell(s,"&aPrefix kaydedildi.");}
                case "tab" -> {if(!admin(s)||a.length<3)return true;String key=a[1].equalsIgnoreCase("footer")?"tab.footer":"tab.header";getConfig().set(key,List.of(join(a,2)));saveConfig();refreshVisuals();tell(s,"&aTAB "+a[1]+" güncellendi.");}
                case "scoreboard" -> {if(!admin(s)||a.length<2)return true;getConfig().set("scoreboard.title",join(a,1));saveConfig();refreshVisuals();tell(s,"&aScoreboard başlığı güncellendi.");}
                default -> tell(s,"&cBilinmeyen alt komut. /chaos help");
            }return true;
        }
        if(cmd.equals("pv")){if(!(s instanceof Player p))return true;int page=1;try{if(a.length>0)page=Integer.parseInt(a[0]);}catch(Exception ignored){}openVault(p,page);return true;}
        if(cmd.equals("msg")){if(a.length<2){tell(s,"&c/msg <oyuncu> <mesaj>");return true;}Player t=target(a[0]);if(t==null){tell(s,"&cOyuncu çevrimiçi değil.");return true;}String text=join(a,1);tell(s,"&d» "+t.getName()+": &f"+text);tell(t,"&d« "+s.getName()+": &f"+text);if(s instanceof Player p)replies.put(p.getUniqueId(),t.getUniqueId());replies.put(t.getUniqueId(),s instanceof Player p?p.getUniqueId():null);return true;}
        if(cmd.equals("r")){if(!(s instanceof Player p)||a.length==0)return true;UUID id=replies.get(p.getUniqueId());Player t=id==null?null:Bukkit.getPlayer(id);if(t==null){tell(s,"&cYanıtlanacak kişi yok.");return true;}String text=join(a,0);tell(p,"&d» "+t.getName()+": &f"+text);tell(t,"&d« "+p.getName()+": &f"+text);replies.put(t.getUniqueId(),p.getUniqueId());return true;}
        if(cmd.equals("setspawn")){if(!admin(s)||!(s instanceof Player p))return true;saveLocation("spawn",p.getLocation());tell(s,"&aSpawn ayarlandı.");return true;}
        if(cmd.equals("spawn")){if(!(s instanceof Player p))return true;Location l=loadLocation("spawn");if(l==null)tell(s,"&cSpawn ayarlanmamış.");else p.teleport(l);return true;}
        if(cmd.equals("sethome")||cmd.equals("home")||cmd.equals("delhome")){if(!(s instanceof Player p))return true;String n=a.length>0?a[0].toLowerCase():"default";try{
            if(cmd.equals("sethome")){Location l=p.getLocation();try(PreparedStatement q=db.prepareStatement("INSERT INTO homes VALUES(?,?,?,?,?,?,?,?) ON CONFLICT(uuid,name) DO UPDATE SET world=excluded.world,x=excluded.x,y=excluded.y,z=excluded.z,yaw=excluded.yaw,pitch=excluded.pitch")){q.setString(1,p.getUniqueId().toString());q.setString(2,n);q.setString(3,l.getWorld().getName());q.setDouble(4,l.getX());q.setDouble(5,l.getY());q.setDouble(6,l.getZ());q.setFloat(7,l.getYaw());q.setFloat(8,l.getPitch());q.executeUpdate();}tell(s,"&aHome kaydedildi.");}
            else if(cmd.equals("delhome")){try(PreparedStatement q=db.prepareStatement("DELETE FROM homes WHERE uuid=? AND name=?")){q.setString(1,p.getUniqueId().toString());q.setString(2,n);tell(s,q.executeUpdate()>0?"&aHome silindi.":"&cHome bulunamadı.");}}
            else{try(PreparedStatement q=db.prepareStatement("SELECT * FROM homes WHERE uuid=? AND name=?")){q.setString(1,p.getUniqueId().toString());q.setString(2,n);try(ResultSet r=q.executeQuery()){if(!r.next()){tell(s,"&cHome bulunamadı.");return true;}World w=Bukkit.getWorld(r.getString("world"));if(w==null){tell(s,"&cDünya yüklenmemiş.");return true;}p.teleport(new Location(w,r.getDouble("x"),r.getDouble("y"),r.getDouble("z"),r.getFloat("yaw"),r.getFloat("pitch")));}}}
        }catch(SQLException ex){tell(s,"&cVeritabanı hatası.");}return true;}
        if(cmd.equals("bal")){OfflinePlayer t=a.length>0?Bukkit.getOfflinePlayer(a[0]):(s instanceof Player p?p:null);if(t==null)return true;tell(s,"&dBakiye: &f"+String.format(Locale.US,"%,.2f",balance(t.getUniqueId()))+getConfig().getString("economy.currency-symbol"));return true;}
        if(cmd.equals("pay")){if(!(s instanceof Player p)||a.length<2)return true;Player t=target(a[0]);double amount;try{amount=Double.parseDouble(a[1]);}catch(Exception ex){tell(s,"&cMiktar geçersiz.");return true;}if(t==null||t.equals(p)||amount<=0||balance(p.getUniqueId())<amount){tell(s,"&cÖdeme yapılamadı.");return true;}try{db.setAutoCommit(false);setBalance(p.getUniqueId(),balance(p.getUniqueId())-amount);setBalance(t.getUniqueId(),balance(t.getUniqueId())+amount);db.commit();db.setAutoCommit(true);tell(p,"&aÖdeme gönderildi.");tell(t,"&a"+p.getName()+" sana ödeme gönderdi.");}catch(SQLException ex){try{db.rollback();db.setAutoCommit(true);}catch(Exception ignored){}tell(p,"&cİşlem başarısız.");}return true;}
        if(cmd.equals("eco")){if(!admin(s)||a.length<3)return true;OfflinePlayer t=Bukkit.getOfflinePlayer(a[1]);double n;try{n=Double.parseDouble(a[2]);}catch(Exception ex){tell(s,"&cMiktar geçersiz.");return true;}try{double old=balance(t.getUniqueId());setBalance(t.getUniqueId(),switch(a[0].toLowerCase()){case "give"->old+n;case "take"->Math.max(0,old-n);case "set"->n;default->old;});tell(s,"&aEkonomi güncellendi.");}catch(SQLException ex){tell(s,"&cDB hatası.");}return true;}
        if(cmd.equals("fly")){if(!staff(s)||!(s instanceof Player p))return true;p.setAllowFlight(!p.getAllowFlight());p.setFlying(p.getAllowFlight());tell(p,"&aFly: "+p.getAllowFlight());return true;}
        if(cmd.equals("vanish")){if(!staff(s)||!(s instanceof Player p))return true;if(vanished.add(p.getUniqueId())){for(Player x:Bukkit.getOnlinePlayers())if(!x.hasPermission("chaos.staff"))x.hidePlayer(this,p);tell(p,"&aGörünmez oldun.");}else{vanished.remove(p.getUniqueId());for(Player x:Bukkit.getOnlinePlayers())x.showPlayer(this,p);tell(p,"&aGörünür oldun.");}return true;}
        if(cmd.equals("heal")||cmd.equals("feed")){if(!staff(s))return true;Player t=a.length>0?target(a[0]):(s instanceof Player p?p:null);if(t==null)return true;if(cmd.equals("heal")){t.setHealth(t.getMaxHealth());t.setFireTicks(0);}else t.setFoodLevel(20);tell(s,"&aİşlem tamamlandı: "+t.getName());return true;}
        if(cmd.equals("gm")){if(!staff(s)||a.length<1)return true;Player t=a.length>1?target(a[1]):(s instanceof Player p?p:null);if(t==null)return true;try{GameMode mode=GameMode.valueOf(a[0].toUpperCase());t.setGameMode(mode);tell(s,"&aOyun modu değiştirildi.");}catch(Exception ex){tell(s,"&cSurvival, Creative, Adventure veya Spectator kullan.");}return true;}
        if(cmd.equals("invsee")||cmd.equals("enderchest")){if(!staff(s)||!(s instanceof Player p)||a.length<1)return true;Player t=target(a[0]);if(t==null){tell(s,"&cOyuncu bulunamadı.");return true;}p.openInventory(cmd.equals("invsee")?t.getInventory():t.getEnderChest());return true;}
        if(cmd.equals("broadcast")){if(!staff(s)||a.length==0)return true;Bukkit.broadcastMessage(c("&5&lCHAOS &8» &f"+join(a,0)));return true;}
        if(cmd.equals("staffchat")){if(!staff(s)||a.length==0)return true;String line=c("&8[&cSTAFF&8] &f"+s.getName()+" &8» &7"+join(a,0));for(Player p:Bukkit.getOnlinePlayers())if(p.hasPermission("chaos.staff")||p.isOp())p.sendMessage(line);return true;}
        if(cmd.equals("freeze")){if(!staff(s)||a.length<1)return true;Player t=target(a[0]);if(t==null)return true;if(!frozen.add(t.getUniqueId()))frozen.remove(t.getUniqueId());tell(s,"&aFreeze durumu: "+frozen.contains(t.getUniqueId()));return true;}
        if(cmd.equals("clearchat")){if(!staff(s))return true;for(Player p:Bukkit.getOnlinePlayers())for(int i=0;i<100;i++)p.sendMessage(" ");Bukkit.broadcastMessage(c("&5&lCHAOS &8» &fSohbet temizlendi."));return true;}
        if(cmd.equals("chatlock")){if(!staff(s))return true;chatLocked=!chatLocked;tell(s,"&aSohbet kilidi: "+chatLocked);return true;}
        return false;
    }
    private void adminPanel(Player p){
        Inventory inv=Bukkit.createInventory(null,45,c("&5&lCHAOS SMP &8• &dYönetim Paneli"));
        menuItem(inv,10,Material.PLAYER_HEAD,"&cOyuncu yönetimi","players");
        menuItem(inv,12,Material.NAME_TAG,"&dRütbe yönetimi","groups");
        menuItem(inv,14,Material.GOLD_INGOT,"&6Ekonomi","economy");
        menuItem(inv,16,Material.PAPER,"&bSunucu bilgileri","info");
        menuItem(inv,31,Material.REDSTONE,"&cYenileme: /chaos reload","reload");
        p.openInventory(inv);
    }
    private void saveLocation(String key,Location l){try(PreparedStatement q=db.prepareStatement("INSERT INTO settings(key,value) VALUES(?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value")){q.setString(1,key);q.setString(2,l.getWorld().getName()+","+l.getX()+","+l.getY()+","+l.getZ()+","+l.getYaw()+","+l.getPitch());q.executeUpdate();}catch(SQLException ignored){}}
    private Location loadLocation(String key){try(PreparedStatement q=db.prepareStatement("SELECT value FROM settings WHERE key=?")){q.setString(1,key);try(ResultSet r=q.executeQuery()){if(!r.next())return null;String[] a=r.getString(1).split(",");World w=Bukkit.getWorld(a[0]);return w==null?null:new Location(w,Double.parseDouble(a[1]),Double.parseDouble(a[2]),Double.parseDouble(a[3]),Float.parseFloat(a[4]),Float.parseFloat(a[5]));}}catch(Exception ex){return null;}}
    @Override public List<String> onTabComplete(CommandSender s,Command cmd,String alias,String[] a){
        List<String> opts=new ArrayList<>();String n=cmd.getName().toLowerCase();
        if(n.equals("chaos")&&a.length==1)opts.addAll(List.of("help","panel","reload","setgroup","prefix","tab","scoreboard"));
        else if(n.equals("chaos")&&a.length==2&&a[0].equalsIgnoreCase("tab"))opts.addAll(List.of("header","footer"));
        else if(n.equals("eco")&&a.length==1)opts.addAll(List.of("give","take","set"));
        else if(n.equals("gm")&&a.length==1)opts.addAll(List.of("survival","creative","adventure","spectator"));
        else if((n.equals("heal")||n.equals("feed")||n.equals("invsee")||n.equals("enderchest")||n.equals("freeze")||n.equals("vanish"))&&a.length==1)for(Player p:Bukkit.getOnlinePlayers())opts.add(p.getName());
        else if((n.equals("msg")||n.equals("pay"))&&a.length==1)for(Player p:Bukkit.getOnlinePlayers())opts.add(p.getName());
        else if(n.equals("eco")&&a.length==2||n.equals("chaos")&&a.length==2&&a[0].equalsIgnoreCase("setgroup"))for(Player p:Bukkit.getOnlinePlayers())opts.add(p.getName());
        else if(n.equals("chaos")&&a.length==3&&a[0].equalsIgnoreCase("setgroup"))opts.addAll(List.of("owner","admin","moderator","helper","vip","default"));
        else if(n.equals("pv")&&a.length==1)opts.addAll(List.of("1","2","3","4","5"));
        else if(n.equals("home")||n.equals("delhome")){if(s instanceof Player p){try(PreparedStatement q=db.prepareStatement("SELECT name FROM homes WHERE uuid=?")){q.setString(1,p.getUniqueId().toString());try(ResultSet r=q.executeQuery()){while(r.next())opts.add(r.getString(1));}}catch(SQLException ignored){}}}
        return StringUtil.copyPartialMatches(a[a.length-1],opts,new ArrayList<>());
    }
}
