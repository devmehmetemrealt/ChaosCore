package net.chaossmp.core.manager;

import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.util.Placeholders;
import net.chaossmp.core.util.Text;
import net.kyori.adventure.inventory.Book;
import net.kyori.adventure.text.Component;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Kullanim klavuzu: guide.yml icindeki sayfalar yazili kitap olarak acilir. */
public final class GuideManager {
    private final ChaosCore plugin;
    private final File file;
    private YamlConfiguration cfg;

    public GuideManager(ChaosCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "guide.yml");
        load();
    }

    public void load() {
        cfg = YamlConfiguration.loadConfiguration(file);
    }

    public void open(Player p) {
        List<Component> pages = new ArrayList<>();
        for (String page : cfg.getStringList("pages")) {
            pages.add(Text.c(Placeholders.apply(plugin, p, page.replace("\\n", "\n"))));
        }
        if (pages.isEmpty()) {
            Text.err(p, "Rehber henüz hazırlanmamış.");
            return;
        }
        Book book = Book.book(Text.c(cfg.getString("title", "&cCHAOS SMP Rehberi")),
                Text.c(cfg.getString("author", "&7CHAOS SMP")), pages);
        p.openBook(book);
    }

    /** /komutlar: sohbette kisa komut listesi. */
    public List<String> commandLines() {
        return cfg.getStringList("commands");
    }
}
