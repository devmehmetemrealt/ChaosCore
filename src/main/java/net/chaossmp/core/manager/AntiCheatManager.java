package net.chaossmp.core.manager;

import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerVelocityEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Temel hile korumasi: speed, fly, reach, killaura (cok hedef / aci), autoclicker, nuker ve hizli blok koyma.
 * Her ihlal "VL" (violation level) puani ekler; puan zamanla azalir. Yetkililere uyari gider,
 * hareket ihlallerinde oyuncu geri cekilir, esik asilirsa atilir.
 * Not: Bu basit bir koruma katmanidir; Grim/Vulcan gibi ozel eklentilerin yerini tutmaz.
 */
public final class AntiCheatManager implements Listener {

    private static final class Data {
        final Map<String, Double> vl = new HashMap<>();
        Location lastSafe;
        long lastTeleport;
        long lastVelocity;
        long lastDamage;
        long lastDecay = System.currentTimeMillis();
        long lastAlert;
        int airTicks;
        int hoverTicks;
        int ascendTicks;
        int speedStreak;
        long attackWindow;
        int attacks;
        long breakWindow;
        int breaks;
        long placeWindow;
        int places;
        long multiWindow;
        final Set<UUID> multiTargets = new HashSet<>();
    }

    private final ChaosCore plugin;
    private final Map<UUID, Data> data = new ConcurrentHashMap<>();
    private final Set<UUID> alertsOff = ConcurrentHashMap.newKeySet();

    public AntiCheatManager(ChaosCore plugin) {
        this.plugin = plugin;
    }

    // ---------------------------------------------------------------- ayar yardimcilari

    private boolean active() {
        return plugin.acEnabled() && plugin.getConfig().getBoolean("anticheat.enabled", true);
    }

    private boolean check(String name) {
        return plugin.getConfig().getBoolean("anticheat.checks." + name, true);
    }

    private double cfg(String path, double def) {
        return plugin.getConfig().getDouble("anticheat." + path, def);
    }

    private Data data(Player p) {
        return data.computeIfAbsent(p.getUniqueId(), k -> new Data());
    }

    private boolean exempt(Player p) {
        return p.hasPermission("chaos.anticheat.bypass") || p.isDead();
    }

    public boolean toggleAlerts(Player p) {
        if (!alertsOff.remove(p.getUniqueId())) {
            alertsOff.add(p.getUniqueId());
            return false;
        }
        return true;
    }

    public boolean alertsOn(Player p) {
        return !alertsOff.contains(p.getUniqueId());
    }

    public Map<String, Double> violations(Player p) {
        Data d = data.get(p.getUniqueId());
        return d == null ? Map.of() : new HashMap<>(d.vl);
    }

    // ---------------------------------------------------------------- ihlal isleme

    private void decay(Data d) {
        long now = System.currentTimeMillis();
        double drop = (now - d.lastDecay) / 1000.0 * 0.5;
        if (drop <= 0) return;
        d.lastDecay = now;
        d.vl.replaceAll((k, v) -> Math.max(0, v - drop));
    }

    /** @return ihlal puani */
    private double flag(Player p, Data d, String check, double add, String info) {
        decay(d);
        double vl = d.vl.merge(check, add, Double::sum);
        long now = System.currentTimeMillis();
        if (now - d.lastAlert > 1000) {
            d.lastAlert = now;
            String msg = "&8[&c&lAC&8] &f" + p.getName() + " &7→ &c" + check + " &8(VL "
                    + String.format(Locale.ROOT, "%.1f", vl) + ") &7" + info;
            for (Player staff : Bukkit.getOnlinePlayers()) {
                if (staff.hasPermission("chaos.anticheat.alerts") && alertsOn(staff)) staff.sendMessage(Text.c(msg));
            }
            plugin.getLogger().info("[AC] " + p.getName() + " " + check + " VL=" + String.format(Locale.ROOT, "%.1f", vl) + " " + info);
        }
        double kick = cfg("kick-vl", 60);
        if (kick > 0 && vl >= kick) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (p.isOnline()) p.kick(Text.c("&c&lHile şüphesi!\n\n&7Hile veya yetkisiz modifikasyon kullanımı tespit edildi.\n&7Bir hata olduğunu düşünüyorsan yetkililere ulaş."));
            });
            d.vl.put(check, 0.0);
        }
        return vl;
    }

    private void setback(Player p, Data d) {
        if (!plugin.getConfig().getBoolean("anticheat.setback", true) || d.lastSafe == null) return;
        d.lastTeleport = System.currentTimeMillis();
        p.teleport(d.lastSafe);
    }

    // ---------------------------------------------------------------- hareket (speed / fly)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (!active() || !e.hasChangedPosition()) return;
        Player p = e.getPlayer();
        if (exempt(p) || !plugin.auth().isAuthed(p)) return;
        Location from = e.getFrom();
        Location to = e.getTo();
        if (to == null || from.getWorld() != to.getWorld()) return;
        Data d = data(p);
        long now = System.currentTimeMillis();

        GameMode gm = p.getGameMode();
        boolean skip = gm == GameMode.CREATIVE || gm == GameMode.SPECTATOR || p.getAllowFlight() || p.isFlying()
                || p.isGliding() || p.isRiptiding() || p.isInsideVehicle() || p.isSleeping()
                || now - d.lastTeleport < 1500 || now - d.lastVelocity < 1500 || now - d.lastDamage < 700;
        if (skip) {
            d.airTicks = 0;
            d.hoverTicks = 0;
            d.ascendTicks = 0;
            d.speedStreak = 0;
            d.lastSafe = from;
            return;
        }

        double dx = to.getX() - from.getX();
        double dz = to.getZ() - from.getZ();
        double dy = to.getY() - from.getY();
        double horizontal = Math.sqrt(dx * dx + dz * dz);

        // ---- speed
        if (check("speed")) {
            double limit = cfg("speed-limit", 0.95);
            PotionEffect speed = p.getPotionEffect(PotionEffectType.SPEED);
            if (speed != null) limit += 0.3 * (speed.getAmplifier() + 1);
            if (horizontal > limit) {
                d.speedStreak++;
                if (d.speedStreak >= 3) {
                    double vl = flag(p, d, "Speed", 1 + (horizontal - limit),
                            String.format(Locale.ROOT, "%.2f b/tick (limit %.2f)", horizontal, limit));
                    if (vl > 4) setback(p, d);
                }
            } else {
                d.speedStreak = 0;
            }
        }

        // ---- fly
        if (check("fly")) {
            if (nearGround(to) || special(to) || p.isInWater() || p.isSwimming()
                    || p.hasPotionEffect(PotionEffectType.LEVITATION) || p.hasPotionEffect(PotionEffectType.SLOW_FALLING)) {
                d.airTicks = 0;
                d.hoverTicks = 0;
                d.ascendTicks = 0;
                d.lastSafe = to;
            } else {
                d.airTicks++;
                d.hoverTicks = Math.abs(dy) < 0.02 ? d.hoverTicks + 1 : 0;
                d.ascendTicks = dy > 0.01 ? d.ascendTicks + 1 : 0;
                int maxAscend = 16;
                PotionEffect jump = p.getPotionEffect(PotionEffectType.JUMP_BOOST);
                if (jump != null) maxAscend += 6 * (jump.getAmplifier() + 1);
                if (d.hoverTicks >= 10) {
                    double vl = flag(p, d, "Fly", 2, "havada asılı kalma (" + d.hoverTicks + " tick)");
                    if (vl > 4) setback(p, d);
                } else if (d.ascendTicks > maxAscend) {
                    double vl = flag(p, d, "Fly", 2, "sürekli yükselme (" + d.ascendTicks + " tick)");
                    if (vl > 4) setback(p, d);
                }
            }
        }
    }

    /** Ayak altinda veya yakininda katı blok var mi? (cit/duvar yuksekligi icin 1 blok asagi da bakilir) */
    private boolean nearGround(Location loc) {
        World w = loc.getWorld();
        double[] offsets = {-0.31, 0, 0.31};
        for (double ox : offsets) {
            for (double oz : offsets) {
                int bx = (int) Math.floor(loc.getX() + ox);
                int bz = (int) Math.floor(loc.getZ() + oz);
                if (!w.getBlockAt(bx, (int) Math.floor(loc.getY() - 0.2), bz).isPassable()) return true;
                if (!w.getBlockAt(bx, (int) Math.floor(loc.getY() - 1.0), bz).isPassable()) return true;
            }
        }
        return false;
    }

    /** Orumcek agi, asma, merdiven, bal, iskele, toz kar gibi ozel hareket bloklari. */
    private boolean special(Location loc) {
        World w = loc.getWorld();
        int x = loc.getBlockX();
        int y = loc.getBlockY();
        int z = loc.getBlockZ();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    Block b = w.getBlockAt(x + dx, y + dy, z + dz);
                    Material m = b.getType();
                    if (Tag.CLIMBABLE.isTagged(m) || m == Material.COBWEB || m == Material.HONEY_BLOCK
                            || m == Material.SCAFFOLDING || m == Material.POWDER_SNOW || m == Material.SWEET_BERRY_BUSH
                            || m == Material.BUBBLE_COLUMN || b.isLiquid()) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- savas (reach / killaura / autoclicker)

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent e) {
        if (!active() || !(e.getDamager() instanceof Player p)) return;
        if (e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        if (exempt(p)) return;
        Data d = data(p);
        long now = System.currentTimeMillis();
        Entity target = e.getEntity();

        // ---- reach
        if (check("reach")) {
            double dist = distanceToBox(p.getEyeLocation(), target.getBoundingBox());
            double limit = p.getGameMode() == GameMode.CREATIVE ? 6.2 : cfg("reach-limit", 4.2);
            if (dist > limit) {
                flag(p, d, "Reach", 1 + (dist - limit), String.format(Locale.ROOT, "%.2f blok (limit %.1f)", dist, limit));
                if (dist > limit + 0.8) e.setCancelled(true);
            }
        }

        // ---- killaura: bakis acisi
        if (check("killaura") && !e.isCancelled()) {
            Location eye = p.getEyeLocation();
            Vector toTarget = target.getBoundingBox().getCenter().subtract(eye.toVector());
            double dist = toTarget.length();
            if (dist > 2.0) {
                double angle = Math.toDegrees(eye.getDirection().angle(toTarget.normalize()));
                if (angle > 75) flag(p, d, "KillAura", 1, String.format(Locale.ROOT, "bakış açısı %.0f°", angle));
            }
            // kisa surede birden cok farkli hedef
            if (now - d.multiWindow > 400) {
                d.multiWindow = now;
                d.multiTargets.clear();
            }
            d.multiTargets.add(target.getUniqueId());
            if (d.multiTargets.size() >= 4) {
                flag(p, d, "KillAura", 2, "0.4 sn içinde " + d.multiTargets.size() + " hedef");
                d.multiTargets.clear();
            }
        }

        // ---- autoclicker: saniyedeki vurus sayisi
        if (check("autoclicker")) {
            if (now - d.attackWindow > 1000) {
                d.attackWindow = now;
                d.attacks = 0;
            }
            d.attacks++;
            double max = cfg("max-attacks-per-second", 18);
            if (d.attacks > max) {
                flag(p, d, "AutoClicker", 1, d.attacks + " vuruş/sn");
                e.setCancelled(true);
            }
        }
    }

    private static double distanceToBox(Location from, BoundingBox box) {
        double cx = Math.max(box.getMinX(), Math.min(from.getX(), box.getMaxX()));
        double cy = Math.max(box.getMinY(), Math.min(from.getY(), box.getMaxY()));
        double cz = Math.max(box.getMinZ(), Math.min(from.getZ(), box.getMaxZ()));
        double dx = from.getX() - cx;
        double dy = from.getY() - cy;
        double dz = from.getZ() - cz;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    // ---------------------------------------------------------------- blok (nuker / hizli koyma)

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (!active() || !check("nuker")) return;
        Player p = e.getPlayer();
        if (exempt(p) || p.getGameMode() == GameMode.CREATIVE) return;
        Data d = data(p);
        long now = System.currentTimeMillis();

        double dist = p.getEyeLocation().distance(e.getBlock().getLocation().add(0.5, 0.5, 0.5));
        if (dist > cfg("break-reach", 7.0)) {
            flag(p, d, "Nuker", 1, String.format(Locale.ROOT, "%.1f blok uzaktan kırma", dist));
            e.setCancelled(true);
            return;
        }
        if (now - d.breakWindow > 1000) {
            d.breakWindow = now;
            d.breaks = 0;
        }
        d.breaks++;
        if (d.breaks > cfg("max-breaks-per-second", 22)) {
            flag(p, d, "Nuker", 1, d.breaks + " blok/sn");
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (!active() || !check("fastplace")) return;
        Player p = e.getPlayer();
        if (exempt(p) || p.getGameMode() == GameMode.CREATIVE) return;
        Data d = data(p);
        long now = System.currentTimeMillis();
        if (now - d.placeWindow > 1000) {
            d.placeWindow = now;
            d.places = 0;
        }
        d.places++;
        if (d.places > cfg("max-places-per-second", 16)) {
            flag(p, d, "FastPlace", 1, d.places + " blok/sn");
            e.setCancelled(true);
        }
    }

    // ---------------------------------------------------------------- bayrak olaylari

    @EventHandler(priority = EventPriority.MONITOR)
    public void onTeleport(PlayerTeleportEvent e) {
        data(e.getPlayer()).lastTeleport = System.currentTimeMillis();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerRespawnEvent e) {
        data(e.getPlayer()).lastTeleport = System.currentTimeMillis();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onVelocity(PlayerVelocityEvent e) {
        data(e.getPlayer()).lastVelocity = System.currentTimeMillis();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p) data(p).lastDamage = System.currentTimeMillis();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Data d = data(e.getPlayer());
        d.lastTeleport = System.currentTimeMillis();
        d.lastSafe = e.getPlayer().getLocation();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        data.remove(e.getPlayer().getUniqueId());
        alertsOff.remove(e.getPlayer().getUniqueId());
    }
}
