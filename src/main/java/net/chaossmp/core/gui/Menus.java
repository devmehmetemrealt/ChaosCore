package net.chaossmp.core.gui;

import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.manager.PermissionManager.Group;
import net.chaossmp.core.manager.PunishManager;
import net.chaossmp.core.util.Text;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Tum menuler: karsilama hub'i, kurallar, yetkililer, oyuncular, skin ve yonetim paneli. */
public final class Menus {
    private enum Mode { VIEW, ADMIN, RANK }

    private static final int[] GRID = grid();

    private final ChaosCore plugin;

    public Menus(ChaosCore plugin) {
        this.plugin = plugin;
    }

    /** Satir 1-4, sutun 1-7: 28 slot. */
    private static int[] grid() {
        int[] g = new int[28];
        int i = 0;
        for (int r = 1; r <= 4; r++) for (int c = 1; c <= 7; c++) g[i++] = r * 9 + c;
        return g;
    }

    private Component title(Player p, MenuBg bg) {
        if (plugin.getConfig().getBoolean("gui.pack-backgrounds", true) && plugin.packs().isLoaded(p)) {
            return Component.text("" + bg.glyph).font(Key.key("chaos", "gui")).color(NamedTextColor.WHITE);
        }
        return Text.c("&8" + bg.fallbackTitle);
    }

    private boolean need(Player p, String perm) {
        if (p.hasPermission(perm)) return true;
        Text.err(p, "Bunun için yetkin yok.");
        return false;
    }

    private void close(Player p) {
        p.closeInventory();
    }

    private static List<String> wrap(String text, int width) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : text.split(" ")) {
            if (cur.length() + word.length() + 1 > width && cur.length() > 0) {
                out.add("&7" + cur);
                cur.setLength(0);
            }
            if (cur.length() > 0) cur.append(' ');
            cur.append(word);
        }
        if (cur.length() > 0) out.add("&7" + cur);
        return out;
    }

    private List<Player> visiblePlayers(Player viewer) {
        List<Player> list = new ArrayList<>();
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (!plugin.staff().isVanished(o) || viewer.hasPermission("chaos.vanish.see")) list.add(o);
        }
        list.sort(Comparator.comparingInt((Player o) -> plugin.permissions().getGroup(o.getUniqueId()).weight).reversed()
                .thenComparing(Player::getName));
        return list;
    }

    // ================================================================ HUB

    public void hub(Player p) {
        Menu m = new Menu(title(p, MenuBg.MAIN), 6);
        String ip = plugin.getConfig().getString("server-ip", "");
        m.set(4, Items.icon(p, Material.NETHER_STAR, "info", "&c&lCHAOS SMP",
                "&7IP: &f" + ip,
                "&7Çevrimiçi: &a" + plugin.staff().visibleCount() + "&7/&a" + Bukkit.getMaxPlayers(),
                "&7Yetkili: &a" + plugin.staff().staffCount()));
        m.set(10, Items.icon(p, Material.BOOK, "rules", "&e&lKurallar", "&7Sunucu kurallarını oku"), this::rules);
        m.set(12, Items.icon(p, Material.SHIELD, "staff", "&b&lYetkililer", "&7Sunucu yönetim ekibi"), this::staff);
        m.set(14, Items.icon(p, Material.PLAYER_HEAD, "players", "&a&lAktif Oyuncular", "&7Şu an çevrimiçi olanlar"), x -> players(x, 0, Mode.VIEW));
        m.set(16, Items.icon(p, Material.WRITTEN_BOOK, "guide", "&d&lRehber", "&7Komutlar ve kullanım klavuzu"), x -> {
            close(x);
            plugin.guide().open(x);
        });
        m.set(28, Items.icon(p, Material.LEATHER_CHESTPLATE, "skin", "&6&lSkin Seç", "&7Kendi skinini değiştir"), this::skin);
        m.set(30, Items.icon(p, Material.CHEST, "vault", "&e&lKasam", "&7/pv"), x -> {
            close(x);
            x.performCommand("pv");
        });
        m.set(32, Items.icon(p, Material.RED_BED, "home", "&a&lEvlerim", "&7/homes"), x -> {
            close(x);
            x.performCommand("homes");
        });
        m.set(34, Items.icon(p, Material.ENDER_PEARL, "warp", "&5&lWarplar", "&7/warps"), x -> {
            close(x);
            x.performCommand("warps");
        });
        if (p.hasPermission("chaos.panel")) {
            m.set(45, Items.icon(p, Material.COMMAND_BLOCK, "shield", "&c&lYönetim Paneli", "&7Sadece yetkililere görünür"), this::admin);
        }
        m.set(49, Items.icon(p, Material.BARRIER, "close", "&c&lKapat"), this::close);
        m.open(p);
    }

    // ================================================================ KURALLAR

    public void rules(Player p) {
        Menu m = new Menu(title(p, MenuBg.RULES), 6);
        List<String> rules = plugin.getConfig().getStringList("rules");
        for (int i = 0; i < rules.size() && i < GRID.length; i++) {
            List<String> lore = wrap(rules.get(i), 30);
            m.set(GRID[i], Items.icon(p, Material.PAPER, "rules", "&c&lKural #" + (i + 1), lore.toArray(new String[0])));
        }
        m.set(49, Items.icon(p, Material.ARROW, "back", "&7« Geri"), this::hub);
        m.open(p);
    }

    // ================================================================ YETKILILER

    public void staff(Player p) {
        Menu m = new Menu(title(p, MenuBg.STAFF), 6);
        int i = 0;
        List<UUID> shown = new ArrayList<>();
        for (Player o : visiblePlayers(p)) {
            if (!o.hasPermission("chaos.staff") || i >= GRID.length) continue;
            Group g = plugin.permissions().getGroup(o.getUniqueId());
            m.set(GRID[i++], Items.head(o, "&f" + o.getName(), "&7Rütbe: " + g.prefix, "&aÇevrimiçi"));
            shown.add(o.getUniqueId());
        }
        for (Map.Entry<UUID, String> e : plugin.permissions().knownUsers().entrySet()) {
            if (i >= GRID.length) break;
            if (shown.contains(e.getKey()) || !plugin.permissions().has(e.getKey(), "chaos.staff")) continue;
            Group g = plugin.permissions().getGroup(e.getKey());
            m.set(GRID[i++], Items.icon(p, Material.SKELETON_SKULL, "person", "&7" + e.getValue(), "&7Rütbe: " + g.prefix, "&8Çevrimdışı"));
        }
        m.set(4, Items.icon(p, Material.PAPER, "info", "&b&lYetkililere Ulaş",
                "&7Sorun veya şikayet için", "&7/report veya Discord"));
        m.set(49, Items.icon(p, Material.ARROW, "back", "&7« Geri"), this::hub);
        m.open(p);
    }

    // ================================================================ OYUNCULAR

    private void players(Player p, int page, Mode mode) {
        MenuBg bg = mode == Mode.VIEW ? MenuBg.PLAYERS : MenuBg.PLAYERS;
        Menu m = new Menu(title(p, bg), 6);
        List<Player> list = visiblePlayers(p);
        int start = page * GRID.length;
        for (int i = 0; i < GRID.length && start + i < list.size(); i++) {
            Player o = list.get(start + i);
            Group g = plugin.permissions().getGroup(o.getUniqueId());
            List<String> lore = new ArrayList<>();
            lore.add("&7Rütbe: " + g.prefix);
            lore.add("&7Ping: &a" + o.getPing() + "ms");
            lore.add("&7Dünya: &f" + o.getWorld().getName());
            if (plugin.users().isAfk(o)) lore.add("&8AFK");
            if (mode != Mode.VIEW) lore.add("&eTıkla!");
            UUID id = o.getUniqueId();
            m.set(GRID[i], Items.head(o, "&f" + o.getName(), lore.toArray(new String[0])), x -> {
                Player t = Bukkit.getPlayer(id);
                if (t == null) {
                    Text.err(x, "Oyuncu çevrimdışı.");
                    return;
                }
                if (mode == Mode.ADMIN) playerActions(x, t);
                else if (mode == Mode.RANK) ranks(x, t.getName());
            });
        }
        if (page > 0) m.set(48, Items.icon(p, Material.ARROW, "prev", "&7« Önceki sayfa"), x -> players(x, page - 1, mode));
        if (start + GRID.length < list.size()) m.set(50, Items.icon(p, Material.ARROW, "next", "&7Sonraki sayfa »"), x -> players(x, page + 1, mode));
        m.set(4, Items.icon(p, Material.PAPER, "info", "&a&lÇevrimiçi: " + list.size(), "&7Sayfa " + (page + 1)));
        m.set(49, Items.icon(p, Material.ARROW, "back", "&7« Geri"), mode == Mode.VIEW ? this::hub : this::admin);
        m.open(p);
    }

    // ================================================================ SKIN

    public void skin(Player p) {
        Menu m = new Menu(title(p, MenuBg.SKIN), 6);
        List<String> presets = plugin.getConfig().getStringList("skin.presets");
        for (int i = 0; i < presets.size() && i < GRID.length; i++) {
            String name = presets.get(i);
            m.set(GRID[i], Items.icon(p, Material.NAME_TAG, "skin", "&e" + name, "&7Bu hesabın skinini kullan", "&eTıkla!"), x -> {
                close(x);
                plugin.skins().setFromName(x, name);
            });
        }
        m.set(4, Items.icon(p, Material.PAPER, "info", "&6&lKendi skinin",
                "&7Herhangi bir Minecraft", "&7kullanıcı adının skinini al:", "&f/skin <isim>"));
        m.set(47, Items.icon(p, Material.BARRIER, "close", "&c&lSkini sıfırla", "&7Varsayılan skine dön"), x -> {
            close(x);
            plugin.skins().reset(x);
        });
        m.set(49, Items.icon(p, Material.ARROW, "back", "&7« Geri"), this::hub);
        m.open(p);
    }

    // ================================================================ YONETIM PANELI

    public void admin(Player p) {
        if (!need(p, "chaos.panel")) return;
        Menu m = new Menu(title(p, MenuBg.ADMIN), 6);
        double tps = Math.min(20.0, Bukkit.getTPS()[0]);
        Runtime rt = Runtime.getRuntime();
        long used = (rt.totalMemory() - rt.freeMemory()) / 1_048_576L;
        m.set(4, Items.icon(p, Material.COMPARATOR, "info", "&c&lSunucu Durumu",
                String.format(Locale.ROOT, "&7TPS: &a%.1f", tps),
                "&7Oyuncu: &a" + Bukkit.getOnlinePlayers().size() + "&7/&a" + Bukkit.getMaxPlayers(),
                "&7Bellek: &f" + used + " MB / " + rt.maxMemory() / 1_048_576L + " MB"));
        m.set(20, Items.icon(p, Material.PLAYER_HEAD, "players", "&a&lOyuncu Yönetimi", "&7At, yasakla, sustur, dondur,", "&7ışınlan, iyileştir..."), x -> players(x, 0, Mode.ADMIN));
        m.set(22, Items.icon(p, Material.REDSTONE_TORCH, "settings", "&e&lSunucu Ayarları", "&7Bakım, sohbet kilidi, PvP,", "&7zaman ve hava"), this::settings);
        m.set(24, Items.icon(p, Material.GOLDEN_HELMET, "rank", "&6&lRütbe Ver", "&7Bir oyuncuya rütbe ata"), x -> players(x, 0, Mode.RANK));
        boolean alerts = plugin.ac().alertsOn(p);
        m.set(30, Items.icon(p, Material.SHIELD, "shield", "&c&lHile Uyarıları", "&7Durum: " + (alerts ? "&aAÇIK" : "&cKAPALI"), "&eTıkla: değiştir"), x -> {
            if (!need(x, "chaos.anticheat.alerts")) return;
            plugin.ac().toggleAlerts(x);
            admin(x);
        });
        m.set(32, Items.icon(p, Material.BLAZE_ROD, "wand", "&d&lChaos Çubuğu", "&7WorldEdit benzeri seçim aracı"), x -> {
            if (!need(x, "chaos.wand")) return;
            close(x);
            plugin.wand().give(x);
        });
        m.set(34, Items.icon(p, Material.ANVIL, "reload", "&b&lYeniden Yükle", "&7config, rütbe ve tab dosyaları"), x -> {
            if (!need(x, "chaos.reload")) return;
            plugin.reloadAll();
            Text.send(x, "&aChaosCore yeniden yüklendi.");
            admin(x);
        });
        m.set(45, Items.icon(p, Material.ARROW, "back", "&7« Ana menü"), this::hub);
        m.set(49, Items.icon(p, Material.BARRIER, "close", "&c&lKapat"), this::close);
        m.open(p);
    }

    // ================================================================ OYUNCU ISLEMLERI

    private void playerActions(Player p, Player target) {
        Menu m = new Menu(title(p, MenuBg.ACTIONS), 6);
        UUID id = target.getUniqueId();
        String name = target.getName();
        m.set(4, Items.head(target, "&f&l" + name, "&7Rütbe: " + plugin.permissions().getGroup(id).prefix,
                "&7Ping: &a" + target.getPing() + "ms", "&7Mod: &f" + target.getGameMode().name().toLowerCase(Locale.ROOT)));

        m.set(10, Items.icon(p, Material.LEATHER_BOOTS, "kick", "&6At", "&7Sunucudan at"), x -> act(x, id, "chaos.kick", t -> {
            t.kick(Text.c("&c&lSunucudan atıldın!\n\n&7Sebep: &fYönetim paneli\n&7Yetkili: &f" + x.getName()));
            Text.send(x, "&e" + name + " &7atıldı.");
        }));
        m.set(11, Items.icon(p, Material.IRON_BARS, "tempban", "&cYasakla (1 gün)", "&724 saat uzaklaştır"), x -> act(x, id, "chaos.ban", t -> {
            plugin.punish().ban(name, "Yönetim paneli", x.getName(), System.currentTimeMillis() + 86_400_000L);
            Text.send(x, "&e" + name + " &71 gün yasaklandı.");
        }));
        m.set(12, Items.icon(p, Material.BEDROCK, "ban", "&4Yasakla (kalıcı)", "&7Kalıcı yasak"), x -> act(x, id, "chaos.ban", t -> {
            plugin.punish().ban(name, "Yönetim paneli", x.getName(), 0);
            Text.send(x, "&e" + name + " &7kalıcı yasaklandı.");
        }));
        m.set(13, Items.icon(p, Material.PAPER, "mute", "&eSustur (10 dk)", "&7Sohbet yasağı"), x -> act(x, id, "chaos.mute", t -> {
            plugin.punish().mute(name, "Yönetim paneli", x.getName(), System.currentTimeMillis() + 600_000L);
            Text.send(t, "&cSusturuldun! &7(10 dakika)");
            Text.send(x, "&e" + name + " &710 dk susturuldu.");
        }));
        m.set(14, Items.icon(p, Material.PAPER, "mute", "&eSustur (1 saat)", "&7Sohbet yasağı"), x -> act(x, id, "chaos.mute", t -> {
            plugin.punish().mute(name, "Yönetim paneli", x.getName(), System.currentTimeMillis() + 3_600_000L);
            Text.send(t, "&cSusturuldun! &7(1 saat)");
            Text.send(x, "&e" + name + " &71 saat susturuldu.");
        }));
        m.set(15, Items.icon(p, Material.LIME_DYE, "unmute", "&aSusturmayı kaldır"), x -> act(x, id, "chaos.mute", t -> {
            Text.send(x, plugin.punish().unmute(name) ? "&a" + name + " susturması kaldırıldı." : "&cOyuncu susturulmamış.");
        }));
        m.set(16, Items.icon(p, Material.PACKED_ICE, "freeze", "&bDondur / çöz", "&7Hareketi engelle"), x -> act(x, id, "chaos.freeze", t -> {
            boolean on = plugin.punish().toggleFreeze(t);
            Text.send(x, "&e" + name + " &7- dondurma: " + (on ? "&aAÇIK" : "&cKAPALI"));
            Text.send(t, on ? "&bDondurulduğun için hareket edemezsin." : "&aArtık hareket edebilirsin.");
        }));
        m.set(19, Items.icon(p, Material.ENDER_PEARL, "tp", "&dYanına ışınlan"), x -> act(x, id, "chaos.teleport", t -> {
            close(x);
            x.teleportAsync(t.getLocation());
        }));
        m.set(20, Items.icon(p, Material.ENDER_EYE, "tphere", "&dBana ışınla"), x -> act(x, id, "chaos.teleport", t -> {
            close(x);
            t.teleportAsync(x.getLocation());
        }));
        m.set(21, Items.icon(p, Material.GOLDEN_APPLE, "heal", "&aİyileştir", "&7Can ve açlığı doldur"), x -> act(x, id, "chaos.heal", t -> {
            x.performCommand("heal " + name);
        }));
        m.set(22, Items.icon(p, Material.ENDER_CHEST, "invsee", "&fEnvantere bak"), x -> act(x, id, "chaos.invsee", t -> {
            close(x);
            x.openInventory(t.getInventory());
        }));
        m.set(23, Items.icon(p, Material.DIAMOND_SWORD, "gamemode", "&eOyun modu değiştir", "&7Hayatta kalma ⇄ Yaratıcı"), x -> act(x, id, "chaos.gamemode", t -> {
            t.setGameMode(t.getGameMode() == GameMode.CREATIVE ? GameMode.SURVIVAL : GameMode.CREATIVE);
            Text.send(x, "&e" + name + " &7modu: &f" + t.getGameMode().name().toLowerCase(Locale.ROOT));
        }));
        m.set(24, Items.icon(p, Material.GOLDEN_HELMET, "rank", "&6Rütbe ver"), x -> act(x, id, "chaos.rank", t -> ranks(x, name)));
        m.set(25, Items.icon(p, Material.WRITABLE_BOOK, "warn", "&eUyar", "&7Panel uyarısı ekle"), x -> act(x, id, "chaos.warn", t -> {
            int n = plugin.punish().warn(name, "Yönetim paneli uyarısı", x.getName());
            Text.send(t, "&e&lUYARI! &7Yönetim tarafından uyarıldın. &8(" + n + ". uyarı)");
            Text.send(x, "&e" + name + " &7uyarıldı (" + n + ").");
        }));
        m.set(49, Items.icon(p, Material.ARROW, "back", "&7« Oyuncu listesi"), x -> players(x, 0, Mode.ADMIN));
        m.open(p);
    }

    private interface TargetAction {
        void run(Player target);
    }

    private void act(Player admin, UUID targetId, String perm, TargetAction action) {
        if (!need(admin, perm)) return;
        Player t = Bukkit.getPlayer(targetId);
        if (t == null) {
            Text.err(admin, "Oyuncu çevrimdışı.");
            return;
        }
        if (t.hasPermission("chaos.admin") && !admin.hasPermission("chaos.admin")) {
            Text.err(admin, "Adminler üzerinde işlem yapamazsın.");
            return;
        }
        action.run(t);
    }

    // ================================================================ RUTBELER

    private void ranks(Player p, String targetName) {
        if (!need(p, "chaos.rank")) return;
        Menu m = new Menu(title(p, MenuBg.RANKS), 6);
        List<Group> groups = new ArrayList<>(plugin.permissions().groups());
        groups.sort(Comparator.comparingInt((Group g) -> g.weight).reversed());
        for (int i = 0; i < groups.size() && i < GRID.length; i++) {
            Group g = groups.get(i);
            m.set(GRID[i], Items.icon(p, Material.GOLDEN_HELMET, "rank", "&f" + g.display + " " + g.prefix,
                    "&7Ağırlık: &f" + g.weight, "&eTıkla: " + targetName + " oyuncusuna ver"), x -> {
                if (!need(x, "chaos.rank")) return;
                Player t = Bukkit.getPlayerExact(targetName);
                if (t == null) {
                    Text.err(x, "Oyuncu çevrimdışı.");
                    return;
                }
                plugin.permissions().setUserGroup(t.getUniqueId(), g.name, t.getName());
                plugin.permissions().apply(t);
                plugin.nameTags().update(t);
                plugin.tabs().refresh(t);
                plugin.boards().render(t);
                Text.send(x, "&e" + t.getName() + " &7artık &c" + g.name + " &7grubunda.");
                Text.send(t, "&7Rütben &c" + g.display + " &7olarak değiştirildi!");
                close(x);
            });
        }
        m.set(4, Items.icon(p, Material.PAPER, "info", "&6&lRütbe seç", "&7Hedef: &f" + targetName));
        m.set(49, Items.icon(p, Material.ARROW, "back", "&7« Geri"), this::admin);
        m.open(p);
    }

    // ================================================================ SUNUCU AYARLARI

    private void settings(Player p) {
        if (!need(p, "chaos.settings")) return;
        Menu m = new Menu(title(p, MenuBg.SETTINGS), 6);
        World w = p.getWorld();

        m.set(10, toggle(p, "settings", Material.REDSTONE_TORCH, "&e&lBakım Modu", plugin.maintenance(), "&7Açıkken sadece yetkililer girebilir"), x -> {
            if (!need(x, "chaos.settings")) return;
            plugin.setMaintenance(!plugin.maintenance());
            settings(x);
        });
        m.set(11, toggle(p, "lock", Material.IRON_DOOR, "&e&lSohbet Kilidi", plugin.chatLocked(), "&7Açıkken sadece yetkililer yazabilir"), x -> {
            if (!need(x, "chaos.settings")) return;
            plugin.setChatLocked(!plugin.chatLocked());
            settings(x);
        });
        boolean pvp = w.getPVP();
        m.set(12, toggle(p, "pvp", Material.IRON_SWORD, "&e&lPvP", pvp, "&7Tüm dünyalarda PvP aç/kapat"), x -> {
            if (!need(x, "chaos.settings")) return;
            boolean now = !Bukkit.getWorlds().get(0).getPVP();
            for (World world : Bukkit.getWorlds()) world.setPVP(now);
            settings(x);
        });
        m.set(13, toggle(p, "shield", Material.SHIELD, "&e&lHile Koruması", plugin.acEnabled(), "&7Otomatik hile kontrolleri"), x -> {
            if (!need(x, "chaos.settings")) return;
            plugin.setAcEnabled(!plugin.acEnabled());
            settings(x);
        });
        m.set(19, Items.icon(p, Material.SUNFLOWER, "sun", "&6&lGündüz yap", "&7Zamanı sabaha ayarla"), x -> {
            if (!need(x, "chaos.settings")) return;
            x.getWorld().setTime(1000);
            Text.send(x, "&aZaman gündüz yapıldı.");
        });
        m.set(20, Items.icon(p, Material.CLOCK, "moon", "&9&lGece yap", "&7Zamanı geceye ayarla"), x -> {
            if (!need(x, "chaos.settings")) return;
            x.getWorld().setTime(13000);
            Text.send(x, "&aZaman gece yapıldı.");
        });
        m.set(21, Items.icon(p, Material.WATER_BUCKET, "weather", "&b&lHavayı aç", "&7Yağmur ve fırtınayı durdur"), x -> {
            if (!need(x, "chaos.settings")) return;
            x.getWorld().setStorm(false);
            x.getWorld().setThundering(false);
            Text.send(x, "&aHava açıldı.");
        });
        m.set(22, Items.icon(p, Material.PAPER, "clear", "&f&lSohbeti temizle", "&7Yetkili olmayanların sohbetini temizler"), x -> {
            if (!need(x, "chaos.clearchat")) return;
            Component blank = Component.empty();
            for (Player o : Bukkit.getOnlinePlayers()) {
                if (o.hasPermission("chaos.staff")) continue;
                for (int i = 0; i < 100; i++) o.sendMessage(blank);
            }
            Bukkit.broadcast(Text.c("&8[&c&lCHAOS&8] &7Sohbet &e" + x.getName() + " &7tarafından temizlendi."));
        });
        m.set(49, Items.icon(p, Material.ARROW, "back", "&7« Geri"), this::admin);
        m.open(p);
    }

    private org.bukkit.inventory.ItemStack toggle(Player p, String model, Material fallback, String name, boolean on, String desc) {
        return Items.icon(p, fallback, model, name, desc, "&7Durum: " + (on ? "&aAÇIK" : "&cKAPALI"), "&eTıkla: değiştir");
    }
}
