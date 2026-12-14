package net.chaossmp.core.gui;

/**
 * Menu zemin dokulari. Sira ve karakterler resourcepack/build_pack.py icindeki MENUS listesiyle aynidir:
 * assets/chaos/textures/font/gui/&lt;key&gt;.png dosyasi, chaos:gui fontunda glyph karakteriyle eslesir.
 */
public enum MenuBg {
    MAIN('', "CHAOS SMP"),
    RULES('', "Kurallar"),
    STAFF('', "Yetkililer"),
    PLAYERS('', "Oyuncular"),
    SKIN('', "Skin Seç"),
    ADMIN('', "Yönetim"),
    ACTIONS('', "İşlemler"),
    RANKS('', "Rütbeler"),
    SETTINGS('', "Ayarlar");

    public final char glyph;
    public final String fallbackTitle;

    MenuBg(char glyph, String fallbackTitle) {
        this.glyph = glyph;
        this.fallbackTitle = fallbackTitle;
    }
}
