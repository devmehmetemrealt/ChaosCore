package net.chaossmp.core.util;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.entity.Player;

import java.time.Duration;

/** Ses ve title yardimcilari. */
public final class Fx {
    private Fx() {}

    public static void play(Player p, String key, double volume, double pitch) {
        if (key == null || key.isBlank()) return;
        try {
            p.playSound(Sound.sound(Key.key(key.toLowerCase()), Sound.Source.MASTER, (float) volume, (float) pitch));
        } catch (RuntimeException ignored) {
            // gecersiz ses anahtari
        }
    }

    public static void title(Player p, Component title, Component subtitle, int fadeIn, int stay, int fadeOut) {
        p.showTitle(Title.title(title, subtitle, Title.Times.times(
                Duration.ofMillis(fadeIn * 50L), Duration.ofMillis(stay * 50L), Duration.ofMillis(fadeOut * 50L))));
    }
}
