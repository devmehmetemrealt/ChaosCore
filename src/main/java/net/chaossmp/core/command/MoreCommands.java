package net.chaossmp.core.command;

import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.manager.PermissionManager.Group;
import net.chaossmp.core.manager.PunishManager;
import net.chaossmp.core.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Statistic;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/** Oyuncu komutlari: msg, r, ignore, afk, near, back, rtp, warp, hat, trash, seen, report, menu ... */
public final class MoreCommands implements TabExecutor {
    private final ChaosCore plugin;

    public MoreCommands(ChaosCore plugin) {
        this.plugin = plugin;
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
        String name = cmd.getName();
        switch (name) {
            case "msg" -> {
                Player p = player(s);
                if (p == null) return true;
                if (args.length < 2) return usage(s, "/msg <oyuncu> <mesaj>");
                Player t = visible(p, args[0]);
                if (t == null) return notFound(s, args[0]);
                sendPrivate(p, t, String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length)));
            }
            case "r" -> {
                Player p = player(s);
                if (p == null) return true;
                if (args.length < 1) return usage(s, "/r <mesaj>");
                Player t = plugin.users().lastMessageOf(p);
                if (t == null) return err(s, "Yanıtlayacak kimse yok.");
                sendPrivate(p, t, String.join(" ", args));
            }
            case "ignore" -> {
                Player p = player(s);
                if (p == null) return true;
                if (args.length < 1) return usage(s, "/ignore <oyuncu>");
                Player t = Bukkit.getPlayerExact(args[0]);
                if (t == null) return notFound(s, args[0]);
                if (t == p) return err(s, "Kendini engelleyemezsin.");
                if (t.hasPermission("chaos.staff")) return err(s, "Yetkilileri engelleyemezsin.");
                boolean on = plugin.users().toggleIgnore(p, t);
                Text.send(p, on ? "&e" + t.getName() + " &7artık yok sayılıyor." : "&e" + t.getName() + " &7artık yok sayılmıyor.");
            }
            case "afk" -> {
                Player p = player(s);
                if (p == null) return true;
                boolean on = plugin.users().toggleAfk(p);
                Text.send(p, on ? "&7AFK moduna geçtin." : "&7Artık AFK değilsin.");
            }
            case "near" -> {
                Player p = player(s);
                if (p == null) return true;
                double radius = plugin.getConfig().getDouble("near.radius", 150);
                List<String> lines = new ArrayList<>();
                for (Player o : p.getWorld().getPlayers()) {
                    if (o == p || plugin.staff().isVanished(o)) continue;
                    double d = o.getLocation().distance(p.getLocation());
                    if (d <= radius) lines.add("&e" + o.getName() + " &8(&7" + (int) d + "m&8)");
                }
                Text.send(p, "&7Yakındaki oyuncular: " + (lines.isEmpty() ? "&8yok" : String.join("&7, ", lines)));
            }
            case "back" -> {
                Player p = player(s);
                if (p == null) return true;
                Location b = plugin.users().getBack(p);
                if (b == null) return err(s, "Dönecek bir konum yok.");
                plugin.teleports().teleport(p, b, "Önceki konuma ışınlanma");
            }
            case "rtp" -> {
                Player p = player(s);
                if (p == null) return true;
                if (p.getWorld().getEnvironment() != World.Environment.NORMAL) return err(s, "Rastgele ışınlanma sadece ana dünyada çalışır.");
                long wait = p.hasPermission("chaos.rtp.bypass") ? 0
                        : plugin.users().cooldown(p, "rtp", plugin.getConfig().getLong("rtp.cooldown-seconds", 60));
                if (wait > 0) return err(s, "Tekrar kullanmak için " + wait + " saniye bekle.");
                Text.send(p, "&7Güvenli bir yer aranıyor...");
                rtpAttempt(p, p.getWorld(), plugin.getConfig().getInt("rtp.radius", 3000), 10);
            }
            case "warp" -> {
                Player p = player(s);
                if (p == null) return true;
                Map<String, Location> warps = plugin.data().warps();
                if (args.length < 1) return warps(p, warps);
                Location l = warps.get(args[0].toLowerCase(Locale.ROOT));
                if (l == null) return err(s, "Warp bulunamadı. /warps ile listele.");
                plugin.teleports().teleport(p, l, "Warp'a ışınlanma");
            }
            case "warps" -> {
                Player p = player(s);
                if (p == null) return true;
                return warps(p, plugin.data().warps());
            }
            case "setwarp" -> {
                Player p = player(s);
                if (p == null) return true;
                if (args.length < 1 || !args[0].matches("[A-Za-z0-9_-]{1,16}")) return usage(s, "/setwarp <isim>");
                plugin.data().setWarp(args[0].toLowerCase(Locale.ROOT), p.getLocation());
                Text.send(p, "&aWarp ayarlandı: &e" + args[0].toLowerCase(Locale.ROOT));
            }
            case "delwarp" -> {
                if (args.length < 1) return usage(s, "/delwarp <isim>");
                Text.send(s, plugin.data().delWarp(args[0].toLowerCase(Locale.ROOT)) ? "&aWarp silindi." : "&cWarp bulunamadı.");
            }
            case "hat" -> {
                Player p = player(s);
                if (p == null) return true;
                ItemStack hand = p.getInventory().getItemInMainHand();
                if (hand.getType() == Material.AIR) return err(s, "Elinde bir eşya olmalı.");
                ItemStack old = p.getInventory().getHelmet();
                ItemStack hat = hand.clone();
                hat.setAmount(1);
                p.getInventory().setHelmet(hat);
                if (hand.getAmount() > 1) {
                    hand.setAmount(hand.getAmount() - 1);
                    p.getInventory().setItemInMainHand(hand);
                } else {
                    p.getInventory().setItemInMainHand(old);
                    old = null;
                }
                if (old != null) p.getInventory().addItem(old).values().forEach(i -> p.getWorld().dropItemNaturally(p.getLocation(), i));
                Text.send(p, "&aYeni şapkan hazır!");
            }
            case "trash" -> {
                Player p = player(s);
                if (p == null) return true;
                p.openInventory(Bukkit.createInventory(null, 36, Text.c("&8Çöp Kutusu")));
            }
            case "workbench" -> {
                Player p = player(s);
                if (p == null) return true;
                p.openWorkbench(null, true);
            }
            case "seen" -> {
                if (args.length < 1) return usage(s, "/seen <oyuncu>");
                Player online = Bukkit.getPlayerExact(args[0]);
                if (online != null && !plugin.staff().isVanished(online)) {
                    Text.send(s, "&e" + online.getName() + " &7şu an &açevrimiçi&7.");
                    return true;
                }
                OfflinePlayer off = Bukkit.getOfflinePlayer(args[0]);
                if (!off.hasPlayedBefore()) return err(s, "Bu oyuncu sunucuda hiç oynamamış.");
                ZoneId zone = ZoneId.of(plugin.getConfig().getString("timezone", "Europe/Istanbul"));
                String when = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").format(Instant.ofEpochMilli(off.getLastPlayed()).atZone(zone));
                Text.send(s, "&e" + args[0] + " &7en son görüldü: &f" + when);
            }
            case "playtime" -> {
                Player p = player(s);
                if (p == null) return true;
                Player t = args.length > 0 ? Bukkit.getPlayerExact(args[0]) : p;
                if (t == null) return notFound(s, args[0]);
                long sec = t.getStatistic(Statistic.PLAY_ONE_MINUTE) / 20L;
                Text.send(p, "&e" + t.getName() + " &7oyun süresi: &f" + sec / 3600 + " saat " + (sec % 3600) / 60 + " dakika");
            }
            case "list" -> {
                List<Player> all = new ArrayList<>();
                for (Player p : Bukkit.getOnlinePlayers()) if (!plugin.staff().isVanished(p)) all.add(p);
                all.sort(Comparator.comparingInt((Player p) -> plugin.permissions().getGroup(p.getUniqueId()).weight).reversed());
                Text.send(s, "&7Çevrimiçi &8(&a" + all.size() + "&8/&a" + Bukkit.getMaxPlayers() + "&8)&7:");
                for (Player p : all) {
                    Group g = plugin.permissions().getGroup(p.getUniqueId());
                    Text.raw(s, "  " + g.prefix + " &f" + p.getName());
                }
            }
            case "report" -> {
                Player p = player(s);
                if (p == null) return true;
                if (args.length < 2) return usage(s, "/report <oyuncu> <sebep>");
                long wait = plugin.users().cooldown(p, "report", 30);
                if (wait > 0) return err(s, "Tekrar şikayet için " + wait + " saniye bekle.");
                String reason = String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length));
                List<String> stored = new ArrayList<>(plugin.data().raw().getStringList("reports"));
                stored.add(System.currentTimeMillis() + "|" + p.getName() + "|" + args[0] + "|" + reason);
                plugin.data().raw().set("reports", stored);
                plugin.data().save();
                for (Player staff : Bukkit.getOnlinePlayers()) {
                    if (staff.hasPermission("chaos.staff")) {
                        Text.send(staff, "&c&lŞİKAYET &f" + p.getName() + " &7→ &e" + args[0] + " &8(&f" + reason.replace("<", "\\<") + "&8)");
                    }
                }
                Text.send(p, "&aŞikayetin yetkililere iletildi, teşekkürler.");
            }
            case "rehber" -> {
                Player p = player(s);
                if (p == null) return true;
                plugin.guide().open(p);
            }
            case "komutlar" -> {
                for (String line : plugin.guide().commandLines()) Text.raw(s, line);
            }
            case "menu" -> {
                Player p = player(s);
                if (p == null) return true;
                plugin.menus().hub(p);
            }
            case "panel" -> {
                Player p = player(s);
                if (p == null) return true;
                plugin.menus().admin(p);
            }
            case "skin" -> {
                Player p = player(s);
                if (p == null) return true;
                if (args.length == 0) {
                    plugin.menus().skin(p);
                } else if (args[0].equalsIgnoreCase("reset")) {
                    plugin.skins().reset(p);
                } else {
                    plugin.skins().setFromName(p, args[0]);
                }
            }
            case "paket" -> {
                Player p = player(s);
                if (p == null) return true;
                plugin.packs().send(p);
                Text.send(p, "&7Kaynak paketi yeniden gönderildi.");
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private void sendPrivate(Player from, Player to, String text) {
        PunishManager.Entry mute = plugin.punish().getMute(from.getName());
        if (mute != null) {
            Text.err(from, "Susturulduğun için özel mesaj gönderemezsin.");
            return;
        }
        if (plugin.users().ignores(to, from) && !from.hasPermission("chaos.staff")) {
            Text.err(from, to.getName() + " seni engellemiş.");
            return;
        }
        String safe = text.replace("<", "\\<");
        from.sendMessage(Text.c("&8[&7Sen &8→ &e" + to.getName() + "&8] &f" + safe));
        to.sendMessage(Text.c("&8[&e" + from.getName() + " &8→ &7Sen&8] &f" + safe));
        plugin.users().setLastMessage(from, to);
    }

    private void rtpAttempt(Player p, World w, int radius, int tries) {
        if (!p.isOnline()) return;
        if (tries <= 0) {
            Text.err(p, "Güvenli bir yer bulunamadı, tekrar dene.");
            return;
        }
        Location c = w.getSpawnLocation();
        ThreadLocalRandom r = ThreadLocalRandom.current();
        int x = c.getBlockX() + r.nextInt(-radius, radius + 1);
        int z = c.getBlockZ() + r.nextInt(-radius, radius + 1);
        w.getChunkAtAsync(x >> 4, z >> 4).thenAccept(chunk -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;
            int y = w.getHighestBlockYAt(x, z);
            Block ground = w.getBlockAt(x, y, z);
            Material m = ground.getType();
            boolean bad = ground.isLiquid() || m == Material.LAVA || m == Material.MAGMA_BLOCK || m == Material.CACTUS
                    || m == Material.FIRE || m == Material.CAMPFIRE || m == Material.POWDER_SNOW || m.name().endsWith("_LEAVES");
            Location dest = new Location(w, x + 0.5, y + 1, z + 0.5, p.getLocation().getYaw(), p.getLocation().getPitch());
            if (bad || !w.getWorldBorder().isInside(dest)) {
                rtpAttempt(p, w, radius, tries - 1);
                return;
            }
            plugin.teleports().teleport(p, dest, "Rastgele ışınlanma");
        }));
    }

    private boolean warps(Player p, Map<String, Location> warps) {
        Text.send(p, "&7Warplar: &e" + (warps.isEmpty() ? "-" : String.join("&7, &e", warps.keySet())));
        return true;
    }

    private Player visible(Player viewer, String name) {
        Player t = Bukkit.getPlayerExact(name);
        if (t == null || t == viewer) return null;
        if (plugin.staff().isVanished(t) && !viewer.hasPermission("chaos.vanish.see")) return null;
        return t;
    }

    private Player player(CommandSender s) {
        if (s instanceof Player p) return p;
        Text.err(s, "Bu komut sadece oyuncular içindir.");
        return null;
    }

    private static boolean usage(CommandSender s, String u) {
        Text.err(s, "Kullanım: " + u);
        return true;
    }

    private static boolean err(CommandSender s, String m) {
        Text.err(s, m);
        return true;
    }

    private static boolean notFound(CommandSender s, String n) {
        Text.err(s, "Oyuncu bulunamadı: " + n);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] args) {
        List<String> out = new ArrayList<>();
        String n = cmd.getName();
        if (args.length == 1) {
            switch (n) {
                case "msg", "ignore", "seen", "report", "playtime" -> {
                    for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
                }
                case "warp", "delwarp" -> out.addAll(plugin.data().warps().keySet());
                case "skin" -> {
                    out.add("reset");
                    out.addAll(plugin.getConfig().getStringList("skin.presets"));
                }
                default -> {
                }
            }
        }
        String last = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(x -> !x.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }
}
