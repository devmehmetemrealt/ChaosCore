package net.chaossmp.core.manager;

import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Oyuncu kasalari (/pv). Esyalar plugins/ChaosCore/vaults/<uuid>.yml icinde saklanir. */
public final class PvManager implements Listener {

    private static final class VaultHolder implements InventoryHolder {
        final UUID owner;
        final int number;
        Inventory inventory;

        VaultHolder(UUID owner, int number) {
            this.owner = owner;
            this.number = number;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final ChaosCore plugin;
    private final File dir;
    /** Ayni kasayi birden fazla kisi acarsa ayni Inventory paylasilir (esya kopyalama engeli). */
    private final Map<String, Inventory> open = new HashMap<>();

    public PvManager(ChaosCore plugin) {
        this.plugin = plugin;
        this.dir = new File(plugin.getDataFolder(), "vaults");
        if (!dir.exists() && !dir.mkdirs()) plugin.getLogger().warning("vaults klasoru olusturulamadi.");
    }

    private File fileOf(UUID id) {
        return new File(dir, id + ".yml");
    }

    public void open(Player viewer, UUID owner, String ownerName, int number) {
        String key = owner + ":" + number;
        Inventory inv = open.get(key);
        if (inv == null) {
            int rows = Math.max(1, Math.min(6, plugin.getConfig().getInt("pv.rows", 6)));
            VaultHolder holder = new VaultHolder(owner, number);
            inv = Bukkit.createInventory(holder, rows * 9, Text.c("&8Kasa #" + number + " &7(" + ownerName + ")"));
            holder.inventory = inv;
            load(inv, owner, number);
            open.put(key, inv);
        }
        viewer.openInventory(inv);
    }

    private void load(Inventory inv, UUID owner, int number) {
        File f = fileOf(owner);
        if (!f.exists()) return;
        String data = YamlConfiguration.loadConfiguration(f).getString("v" + number);
        if (data == null || data.isEmpty()) return;
        try {
            ItemStack[] items = ItemStack.deserializeItemsFromBytes(Base64.getDecoder().decode(data));
            for (int i = 0; i < items.length && i < inv.getSize(); i++) inv.setItem(i, items[i]);
        } catch (RuntimeException e) {
            plugin.getLogger().severe("Kasa okunamadi (" + owner + " #" + number + "): " + e.getMessage());
        }
    }

    private void save(Inventory inv, UUID owner, int number) {
        File f = fileOf(owner);
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        byte[] bytes = ItemStack.serializeItemsAsBytes(inv.getContents());
        y.set("v" + number, Base64.getEncoder().encodeToString(bytes));
        try {
            y.save(f);
        } catch (IOException e) {
            plugin.getLogger().severe("Kasa kaydedilemedi (" + owner + " #" + number + "): " + e.getMessage());
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder() instanceof VaultHolder h)) return;
        save(e.getInventory(), h.owner, h.number);
        // kapatan oyuncu hala viewers icinde sayilir
        if (e.getInventory().getViewers().size() <= 1) open.remove(h.owner + ":" + h.number);
    }

    /** Kapanista acik kasalari kaydedip kapat. */
    public void closeAll() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof VaultHolder) p.closeInventory();
        }
        open.clear();
    }
}
