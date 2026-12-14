package net.chaossmp.core.gui;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/** Tiklanabilir envanter menusu. Tum tiklamalar iptal edilir, sadece tanimli slotlar calisir. */
public final class Menu implements InventoryHolder {
    private final Inventory inventory;
    private final Map<Integer, Consumer<Player>> actions = new HashMap<>();

    public Menu(Component title, int rows) {
        this.inventory = Bukkit.createInventory(this, rows * 9, title);
    }

    public Menu set(int slot, ItemStack item, Consumer<Player> onClick) {
        inventory.setItem(slot, item);
        if (onClick != null) actions.put(slot, onClick);
        return this;
    }

    public Menu set(int slot, ItemStack item) {
        return set(slot, item, null);
    }

    public void open(Player p) {
        p.openInventory(inventory);
    }

    void click(InventoryClickEvent e) {
        Consumer<Player> a = actions.get(e.getSlot());
        if (a != null && e.getWhoClicked() instanceof Player p) a.accept(p);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
