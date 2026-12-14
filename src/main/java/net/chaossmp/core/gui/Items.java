package net.chaossmp.core.gui;

import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.List;

/** Menu esyasi uretici. Kaynak paketi yuklenmisse ozel ikon modeli (chaos:<model>) kullanilir. */
public final class Items {
    private Items() {}

    public static Component line(String s) {
        return Text.c(s).decoration(TextDecoration.ITALIC, false);
    }

    public static ItemStack icon(Player viewer, Material fallback, String model, String name, String... lore) {
        ItemStack item = new ItemStack(fallback);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(line(name));
        if (lore.length > 0) {
            List<Component> l = new ArrayList<>();
            for (String s : lore) l.add(line(s));
            meta.lore(l);
        }
        meta.addItemFlags(ItemFlag.values());
        if (model != null && ChaosCore.get().packs().isLoaded(viewer)) {
            meta.setItemModel(new NamespacedKey("chaos", model));
        }
        item.setItemMeta(meta);
        return item;
    }

    public static ItemStack head(Player target, String name, String... lore) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        meta.setPlayerProfile(target.getPlayerProfile());
        meta.displayName(line(name));
        List<Component> l = new ArrayList<>();
        for (String s : lore) l.add(line(s));
        meta.lore(l);
        meta.addItemFlags(ItemFlag.values());
        item.setItemMeta(meta);
        return item;
    }

    public static ItemStack plain(Material m, String name, String... lore) {
        ItemStack item = new ItemStack(m);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(line(name));
        List<Component> l = new ArrayList<>();
        for (String s : lore) l.add(line(s));
        meta.lore(l);
        meta.addItemFlags(ItemFlag.values());
        item.setItemMeta(meta);
        return item;
    }
}
