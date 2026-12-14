package net.chaossmp.core.manager;

import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Yoneticilere ozel WorldEdit benzeri arac: /ozelcubukal ile cubuk alinir.
 * Sol tik = pozisyon 1, sag tik = pozisyon 2. Islemler tick basina sinirli blok ile yapilir (lag yapmaz)
 * ve geri alinabilir (undo/redo). Sadece blok verisi kopyalanir (sandik icerigi vb. kopyalanmaz).
 */
public final class WandManager implements Listener {

    private interface Placer {
        BlockData apply(int index, int x, int y, int z, Block current);
    }

    private record Change(World world, long[] pos, BlockData[] old, int count) {}

    private static final class Clip {
        int count;
        int[] dx;
        int[] dy;
        int[] dz;
        BlockData[] data;
    }

    private static final class Session {
        World world;
        int[] p1;
        int[] p2;
        Clip clip;
        final Deque<Change> undo = new ArrayDeque<>();
        final Deque<Change> redo = new ArrayDeque<>();
        boolean busy;
    }

    private static final class LongBuf {
        long[] a = new long[1024];
        int n;

        void add(long v) {
            if (n == a.length) a = Arrays.copyOf(a, n * 2);
            a[n++] = v;
        }
    }

    private final ChaosCore plugin;
    private final NamespacedKey wandKey;
    private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();

    public WandManager(ChaosCore plugin) {
        this.plugin = plugin;
        this.wandKey = new NamespacedKey(plugin, "wand");
    }

    /** Secim sinirlarini her 0.5 sn parcacikla gosterir. */
    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                Session s = sessions.get(p.getUniqueId());
                if (s == null || s.p1 == null || s.p2 == null || s.world != p.getWorld()) continue;
                if (!isWand(p.getInventory().getItemInMainHand())) continue;
                drawBox(p, s);
            }
        }, 10L, 10L);
    }

    // ---------------------------------------------------------------- arac esyasi

    public void give(Player p) {
        ItemStack item = new ItemStack(Material.BLAZE_ROD);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Text.c("&c&lChaos Çubuğu").decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
        meta.lore(List.of(
                Text.c("&7Sol tık: &fpozisyon 1").decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false),
                Text.c("&7Sağ tık: &fpozisyon 2").decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false),
                Text.c("&8//set //replace //walls //sphere //cyl").decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false),
                Text.c("&8//copy //paste //undo //redo").decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false)));
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(wandKey, PersistentDataType.BYTE, (byte) 1);
        if (plugin.packs().isLoaded(p)) meta.setItemModel(new NamespacedKey("chaos", "wand"));
        item.setItemMeta(meta);
        p.getInventory().addItem(item).values().forEach(i -> p.getWorld().dropItemNaturally(p.getLocation(), i));
        Text.send(p, "&aChaos Çubuğu verildi! &7Sol/sağ tıkla seçim yap, sonra &f//set <blok>&7.");
    }

    public boolean isWand(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(wandKey, PersistentDataType.BYTE);
    }

    // ---------------------------------------------------------------- secim

    private Session session(Player p) {
        return sessions.computeIfAbsent(p.getUniqueId(), k -> new Session());
    }

    public void setPos(Player p, int which, int x, int y, int z) {
        Session s = session(p);
        if (s.world != p.getWorld()) {
            s.world = p.getWorld();
            s.p1 = null;
            s.p2 = null;
        }
        if (which == 1) s.p1 = new int[]{x, y, z};
        else s.p2 = new int[]{x, y, z};
        String vol = "";
        if (s.p1 != null && s.p2 != null) vol = " &8(&7" + volume(s) + " blok&8)";
        Text.send(p, "&dPozisyon " + which + " &7ayarlandı: &f" + x + ", " + y + ", " + z + vol);
    }

    public void pos(Player p, int which) {
        var l = p.getLocation();
        setPos(p, which, l.getBlockX(), l.getBlockY(), l.getBlockZ());
    }

    public void deselect(Player p) {
        Session s = session(p);
        s.p1 = null;
        s.p2 = null;
        Text.send(p, "&7Seçim temizlendi.");
    }

    public void size(Player p) {
        Session s = session(p);
        if (!hasSel(s)) {
            Text.err(p, "Önce iki pozisyon seçmelisin.");
            return;
        }
        Text.send(p, "&7Seçim hacmi: &f" + volume(s) + " &7blok");
    }

    private boolean hasSel(Session s) {
        return s.p1 != null && s.p2 != null && s.world != null;
    }

    private long volume(Session s) {
        long dx = Math.abs(s.p1[0] - s.p2[0]) + 1L;
        long dy = Math.abs(s.p1[1] - s.p2[1]) + 1L;
        long dz = Math.abs(s.p1[2] - s.p2[2]) + 1L;
        return dx * dy * dz;
    }

    private int[] bounds(Session s) {
        return new int[]{
                Math.min(s.p1[0], s.p2[0]), Math.min(s.p1[1], s.p2[1]), Math.min(s.p1[2], s.p2[2]),
                Math.max(s.p1[0], s.p2[0]), Math.max(s.p1[1], s.p2[1]), Math.max(s.p1[2], s.p2[2])};
    }

    private boolean checkSel(Player p, Session s) {
        if (!hasSel(s)) {
            Text.err(p, "Önce Chaos Çubuğu ile iki pozisyon seçmelisin (sol/sağ tık).");
            return false;
        }
        if (s.world != p.getWorld()) {
            Text.err(p, "Seçim başka bir dünyada.");
            return false;
        }
        return checkLimit(p, volume(s));
    }

    private boolean checkLimit(Player p, long count) {
        long max = plugin.getConfig().getLong("wand.max-blocks", 500_000);
        if (count > max) {
            Text.err(p, "Çok büyük işlem (" + count + " blok). Limit: " + max);
            return false;
        }
        return true;
    }

    // ---------------------------------------------------------------- blok desenleri

    private static final class Pattern {
        BlockData[] data;
        double[] cumulative;

        BlockData pick() {
            if (data.length == 1) return data[0];
            double r = ThreadLocalRandom.current().nextDouble() * cumulative[cumulative.length - 1];
            for (int i = 0; i < cumulative.length; i++) if (r <= cumulative[i]) return data[i];
            return data[data.length - 1];
        }
    }

    /** "stone", "stone,dirt", "30%stone,70%air", "oak_stairs[facing=east]" */
    private Pattern parsePattern(Player p, String spec) {
        List<BlockData> datas = new ArrayList<>();
        List<Double> weights = new ArrayList<>();
        for (String token : splitTop(spec)) {
            double w = 1;
            String t = token.trim();
            int pct = t.indexOf('%');
            if (pct > 0) {
                try {
                    w = Double.parseDouble(t.substring(0, pct));
                    t = t.substring(pct + 1);
                } catch (NumberFormatException ignored) {
                    // yuzde degil
                }
            }
            try {
                BlockData bd = Bukkit.createBlockData(t.toLowerCase());
                if (!bd.getMaterial().isBlock()) throw new IllegalArgumentException("blok degil");
                datas.add(bd);
                weights.add(w);
            } catch (IllegalArgumentException e) {
                Text.err(p, "Geçersiz blok: " + t);
                return null;
            }
        }
        if (datas.isEmpty()) {
            Text.err(p, "Blok belirtmelisin.");
            return null;
        }
        Pattern pat = new Pattern();
        pat.data = datas.toArray(new BlockData[0]);
        pat.cumulative = new double[pat.data.length];
        double sum = 0;
        for (int i = 0; i < pat.data.length; i++) {
            sum += weights.get(i);
            pat.cumulative[i] = sum;
        }
        return pat;
    }

    /** Virgulleri koseli parantez disinda bol. */
    private static List<String> splitTop(String s) {
        List<String> out = new ArrayList<>();
        int depth = 0;
        StringBuilder cur = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (c == '[') depth++;
            if (c == ']') depth--;
            if (c == ',' && depth == 0) {
                out.add(cur.toString());
                cur.setLength(0);
            } else {
                cur.append(c);
            }
        }
        out.add(cur.toString());
        return out;
    }

    private Set<Material> parseMask(Player p, String spec) {
        Set<Material> set = new HashSet<>();
        for (String token : spec.split(",")) {
            Material m = Material.matchMaterial(token.trim());
            if (m == null || !m.isBlock()) {
                Text.err(p, "Geçersiz blok: " + token);
                return null;
            }
            set.add(m);
        }
        return set;
    }

    // ---------------------------------------------------------------- islemler

    public void set(Player p, String spec) {
        Session s = session(p);
        if (!checkSel(p, s)) return;
        Pattern pat = parsePattern(p, spec);
        if (pat == null) return;
        int[] b = bounds(s);
        LongBuf buf = new LongBuf();
        for (int x = b[0]; x <= b[3]; x++)
            for (int y = b[1]; y <= b[4]; y++)
                for (int z = b[2]; z <= b[5]; z++) buf.add(pack(x, y, z));
        execute(p, s, s.world, buf.a, buf.n, (i, x, y, z, cur) -> pat.pick(), 0);
    }

    public void replace(Player p, String fromSpec, String toSpec) {
        Session s = session(p);
        if (!checkSel(p, s)) return;
        Set<Material> from = parseMask(p, fromSpec);
        Pattern pat = parsePattern(p, toSpec);
        if (from == null || pat == null) return;
        int[] b = bounds(s);
        LongBuf buf = new LongBuf();
        for (int x = b[0]; x <= b[3]; x++)
            for (int y = b[1]; y <= b[4]; y++)
                for (int z = b[2]; z <= b[5]; z++) buf.add(pack(x, y, z));
        execute(p, s, s.world, buf.a, buf.n, (i, x, y, z, cur) -> from.contains(cur.getType()) ? pat.pick() : null, 0);
    }

    public void walls(Player p, String spec) {
        Session s = session(p);
        if (!checkSel(p, s)) return;
        Pattern pat = parsePattern(p, spec);
        if (pat == null) return;
        int[] b = bounds(s);
        LongBuf buf = new LongBuf();
        for (int x = b[0]; x <= b[3]; x++)
            for (int y = b[1]; y <= b[4]; y++)
                for (int z = b[2]; z <= b[5]; z++) {
                    if (x == b[0] || x == b[3] || z == b[2] || z == b[5]) buf.add(pack(x, y, z));
                }
        execute(p, s, s.world, buf.a, buf.n, (i, x, y, z, cur) -> pat.pick(), 0);
    }

    public void sphere(Player p, String spec, int radius, boolean hollow) {
        if (radius < 1) {
            Text.err(p, "Yarıçap en az 1 olmalı.");
            return;
        }
        if (!checkLimit(p, (long) (4.19 * radius * radius * radius))) return;
        Pattern pat = parsePattern(p, spec);
        if (pat == null) return;
        Session s = session(p);
        var c = p.getLocation();
        int cx = c.getBlockX();
        int cy = c.getBlockY();
        int cz = c.getBlockZ();
        double r2 = (radius + 0.5) * (radius + 0.5);
        double inner = (radius - 0.5) * (radius - 0.5);
        LongBuf buf = new LongBuf();
        for (int x = -radius; x <= radius; x++)
            for (int y = -radius; y <= radius; y++)
                for (int z = -radius; z <= radius; z++) {
                    double d = x * x + y * y + z * z;
                    if (d > r2 || (hollow && d < inner)) continue;
                    buf.add(pack(cx + x, cy + y, cz + z));
                }
        execute(p, s, p.getWorld(), buf.a, buf.n, (i, x, y, z, cur) -> pat.pick(), 0);
    }

    public void cyl(Player p, String spec, int radius, int height, boolean hollow) {
        if (radius < 1 || height < 1) {
            Text.err(p, "Yarıçap ve yükseklik en az 1 olmalı.");
            return;
        }
        if (!checkLimit(p, (long) (3.15 * radius * radius * height))) return;
        Pattern pat = parsePattern(p, spec);
        if (pat == null) return;
        Session s = session(p);
        var c = p.getLocation();
        int cx = c.getBlockX();
        int cy = c.getBlockY();
        int cz = c.getBlockZ();
        double r2 = (radius + 0.5) * (radius + 0.5);
        double inner = (radius - 0.5) * (radius - 0.5);
        LongBuf buf = new LongBuf();
        for (int x = -radius; x <= radius; x++)
            for (int z = -radius; z <= radius; z++) {
                double d = x * x + z * z;
                if (d > r2 || (hollow && d < inner)) continue;
                for (int y = 0; y < height; y++) buf.add(pack(cx + x, cy + y, cz + z));
            }
        execute(p, s, p.getWorld(), buf.a, buf.n, (i, x, y, z, cur) -> pat.pick(), 0);
    }

    public void copy(Player p) {
        Session s = session(p);
        if (!checkSel(p, s)) return;
        long maxCopy = plugin.getConfig().getLong("wand.max-copy-blocks", 200_000);
        if (volume(s) > maxCopy) {
            Text.err(p, "Kopyalama limiti: " + maxCopy + " blok.");
            return;
        }
        int[] b = bounds(s);
        var loc = p.getLocation();
        int ox = loc.getBlockX();
        int oy = loc.getBlockY();
        int oz = loc.getBlockZ();
        int n = (int) volume(s);
        Clip clip = new Clip();
        clip.dx = new int[n];
        clip.dy = new int[n];
        clip.dz = new int[n];
        clip.data = new BlockData[n];
        int i = 0;
        for (int x = b[0]; x <= b[3]; x++)
            for (int y = b[1]; y <= b[4]; y++)
                for (int z = b[2]; z <= b[5]; z++) {
                    clip.dx[i] = x - ox;
                    clip.dy[i] = y - oy;
                    clip.dz[i] = z - oz;
                    clip.data[i] = s.world.getBlockAt(x, y, z).getBlockData();
                    i++;
                }
        clip.count = n;
        s.clip = clip;
        Text.send(p, "&a" + n + " blok panoya kopyalandı. &7Yapıştırmak için: &f//paste");
    }

    public void paste(Player p, boolean skipAir) {
        Session s = session(p);
        if (s.clip == null) {
            Text.err(p, "Panoda bir şey yok. Önce //copy kullan.");
            return;
        }
        Clip clip = s.clip;
        var loc = p.getLocation();
        int ox = loc.getBlockX();
        int oy = loc.getBlockY();
        int oz = loc.getBlockZ();
        long[] pos = new long[clip.count];
        for (int i = 0; i < clip.count; i++) pos[i] = pack(ox + clip.dx[i], oy + clip.dy[i], oz + clip.dz[i]);
        execute(p, s, p.getWorld(), pos, clip.count, (i, x, y, z, cur) -> {
            BlockData d = clip.data[i];
            return skipAir && d.getMaterial().isAir() ? null : d;
        }, 0);
    }

    public void undo(Player p) {
        Session s = session(p);
        Change ch = s.undo.pollFirst();
        if (ch == null) {
            Text.err(p, "Geri alınacak işlem yok.");
            return;
        }
        execute(p, s, ch.world(), ch.pos(), ch.count(), (i, x, y, z, cur) -> ch.old()[i], 1);
    }

    public void redo(Player p) {
        Session s = session(p);
        Change ch = s.redo.pollFirst();
        if (ch == null) {
            Text.err(p, "Yinelenecek işlem yok.");
            return;
        }
        execute(p, s, ch.world(), ch.pos(), ch.count(), (i, x, y, z, cur) -> ch.old()[i], 2);
    }

    /** mode: 0 normal, 1 undo, 2 redo. */
    private void execute(Player p, Session s, World w, long[] pos, int count, Placer placer, int mode) {
        if (s.busy) {
            Text.err(p, "Önceki işlem hâlâ sürüyor, bekle.");
            return;
        }
        s.busy = true;
        int perTick = Math.max(1000, plugin.getConfig().getInt("wand.blocks-per-tick", 20_000));
        long start = System.nanoTime();
        new BukkitRunnable() {
            int i = 0;
            final long[] oldPos = new long[count];
            final BlockData[] oldData = new BlockData[count];
            int changed = 0;

            @Override
            public void run() {
                int end = Math.min(count, i + perTick);
                for (; i < end; i++) {
                    long v = pos[i];
                    int x = ux(v);
                    int y = uy(v);
                    int z = uz(v);
                    if (y < w.getMinHeight() || y >= w.getMaxHeight()) continue;
                    Block b = w.getBlockAt(x, y, z);
                    BlockData nd = placer.apply(i, x, y, z, b);
                    if (nd == null) continue;
                    BlockData od = b.getBlockData();
                    if (od.equals(nd)) continue;
                    oldPos[changed] = v;
                    oldData[changed] = od;
                    changed++;
                    b.setBlockData(nd, false);
                }
                if (i < count) return;
                cancel();
                s.busy = false;
                Change ch = new Change(w, Arrays.copyOf(oldPos, changed), Arrays.copyOf(oldData, changed), changed);
                int history = plugin.getConfig().getInt("wand.history", 15);
                if (mode == 1) {
                    s.redo.addFirst(ch);
                } else {
                    s.undo.addFirst(ch);
                    if (mode == 0) s.redo.clear();
                    while (s.undo.size() > history) s.undo.pollLast();
                }
                long ms = (System.nanoTime() - start) / 1_000_000L;
                if (p.isOnline()) {
                    String what = mode == 1 ? "geri alındı" : mode == 2 ? "yinelendi" : "değiştirildi";
                    Text.send(p, "&a" + changed + " blok " + what + " &8(" + ms + " ms)");
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    // ---------------------------------------------------------------- koordinat paketleme

    private static long pack(int x, int y, int z) {
        return ((long) (x + 33_554_432) << 38) | ((long) (z + 33_554_432) << 12) | (long) (y + 2048);
    }

    private static int ux(long v) {
        return (int) ((v >>> 38) & 0x3FFFFFFL) - 33_554_432;
    }

    private static int uz(long v) {
        return (int) ((v >>> 12) & 0x3FFFFFFL) - 33_554_432;
    }

    private static int uy(long v) {
        return (int) (v & 0xFFFL) - 2048;
    }

    // ---------------------------------------------------------------- gorsellestirme

    private void drawBox(Player p, Session s) {
        int[] b = bounds(s);
        double x1 = b[0];
        double y1 = b[1];
        double z1 = b[2];
        double x2 = b[3] + 1.0;
        double y2 = b[4] + 1.0;
        double z2 = b[5] + 1.0;
        Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(255, 70, 70), 1.0f);
        line(p, dust, x1, y1, z1, x2, y1, z1);
        line(p, dust, x1, y1, z2, x2, y1, z2);
        line(p, dust, x1, y2, z1, x2, y2, z1);
        line(p, dust, x1, y2, z2, x2, y2, z2);
        line(p, dust, x1, y1, z1, x1, y2, z1);
        line(p, dust, x2, y1, z1, x2, y2, z1);
        line(p, dust, x1, y1, z2, x1, y2, z2);
        line(p, dust, x2, y1, z2, x2, y2, z2);
        line(p, dust, x1, y1, z1, x1, y1, z2);
        line(p, dust, x2, y1, z1, x2, y1, z2);
        line(p, dust, x1, y2, z1, x1, y2, z2);
        line(p, dust, x2, y2, z1, x2, y2, z2);
    }

    private void line(Player p, Particle.DustOptions dust, double ax, double ay, double az, double bx, double by, double bz) {
        double len = Math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az));
        int steps = Math.min(40, Math.max(2, (int) (len / 0.75)));
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            p.spawnParticle(Particle.DUST, ax + (bx - ax) * t, ay + (by - ay) * t, az + (bz - az) * t, 1, 0, 0, 0, 0, dust);
        }
    }

    // ---------------------------------------------------------------- olaylar

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        Action a = e.getAction();
        if (a != Action.LEFT_CLICK_BLOCK && a != Action.RIGHT_CLICK_BLOCK) return;
        Player p = e.getPlayer();
        if (!isWand(e.getItem())) return;
        e.setCancelled(true);
        if (!p.hasPermission("chaos.wand")) {
            Text.err(p, "Bu çubuğu kullanma yetkin yok.");
            return;
        }
        Block b = e.getClickedBlock();
        if (b == null) return;
        setPos(p, a == Action.LEFT_CLICK_BLOCK ? 1 : 2, b.getX(), b.getY(), b.getZ());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBreak(BlockBreakEvent e) {
        if (isWand(e.getPlayer().getInventory().getItemInMainHand())) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        sessions.remove(e.getPlayer().getUniqueId());
    }
}
