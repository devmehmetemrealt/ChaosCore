package net.chaossmp.core.util;

import net.chaossmp.core.ChaosCore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.CommandSender;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Renk kodu (&c, &#rrggbb) ve MiniMessage destekli yazi yardimcisi. */
public final class Text {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final Pattern HEX = Pattern.compile("&#([0-9a-fA-F]{6})");
    private static final Pattern LEGACY = Pattern.compile("&([0-9a-fk-orA-FK-OR])");

    private Text() {}

    public static String toMini(String in) {
        if (in == null || in.isEmpty()) return "";
        Matcher h = HEX.matcher(in);
        StringBuilder sb = new StringBuilder();
        while (h.find()) h.appendReplacement(sb, Matcher.quoteReplacement("<reset><#" + h.group(1) + ">"));
        h.appendTail(sb);
        Matcher m = LEGACY.matcher(sb.toString());
        StringBuilder out = new StringBuilder();
        while (m.find()) m.appendReplacement(out, Matcher.quoteReplacement(tag(m.group(1).charAt(0))));
        m.appendTail(out);
        return out.toString();
    }

    private static String tag(char c) {
        return switch (Character.toLowerCase(c)) {
            case '0' -> "<reset><black>";
            case '1' -> "<reset><dark_blue>";
            case '2' -> "<reset><dark_green>";
            case '3' -> "<reset><dark_aqua>";
            case '4' -> "<reset><dark_red>";
            case '5' -> "<reset><dark_purple>";
            case '6' -> "<reset><gold>";
            case '7' -> "<reset><gray>";
            case '8' -> "<reset><dark_gray>";
            case '9' -> "<reset><blue>";
            case 'a' -> "<reset><green>";
            case 'b' -> "<reset><aqua>";
            case 'c' -> "<reset><red>";
            case 'd' -> "<reset><light_purple>";
            case 'e' -> "<reset><yellow>";
            case 'f' -> "<reset><white>";
            case 'l' -> "<bold>";
            case 'o' -> "<italic>";
            case 'n' -> "<underlined>";
            case 'm' -> "<strikethrough>";
            case 'k' -> "<obfuscated>";
            default -> "<reset>";
        };
    }

    public static Component c(String s) {
        return MM.deserialize(toMini(s));
    }

    public static String plain(Component c) {
        return PlainTextComponentSerializer.plainText().serialize(c);
    }

    public static void raw(CommandSender s, String msg) {
        s.sendMessage(c(msg));
    }

    public static void send(CommandSender s, String msg) {
        s.sendMessage(c(ChaosCore.get().getConfig().getString("prefix", "&8[&c&lCHAOS&8] &7") + msg));
    }

    public static void err(CommandSender s, String msg) {
        send(s, "&c" + msg);
    }
}
