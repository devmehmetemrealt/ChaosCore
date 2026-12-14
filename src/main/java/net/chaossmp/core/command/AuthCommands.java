package net.chaossmp.core.command;

import net.chaossmp.core.ChaosCore;
import net.chaossmp.core.util.Text;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.List;

/** /register /login /changepassword /unregister */
public final class AuthCommands implements TabExecutor {
    private final ChaosCore plugin;

    public AuthCommands(ChaosCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
        switch (cmd.getName()) {
            case "register" -> {
                if (!(s instanceof Player p)) return notPlayer(s);
                if (args.length < 2) {
                    Text.err(p, "Kullanım: /register <şifre> <şifre tekrar>");
                    return true;
                }
                plugin.auth().register(p, args[0], args[1]);
            }
            case "login" -> {
                if (!(s instanceof Player p)) return notPlayer(s);
                if (args.length < 1) {
                    Text.err(p, "Kullanım: /login <şifre>");
                    return true;
                }
                plugin.auth().login(p, args[0]);
            }
            case "changepassword" -> {
                if (!(s instanceof Player p)) return notPlayer(s);
                if (args.length < 2) {
                    Text.err(p, "Kullanım: /changepassword <eski şifre> <yeni şifre>");
                    return true;
                }
                plugin.auth().changePassword(p, args[0], args[1]);
            }
            case "unregister" -> {
                if (!s.hasPermission("chaos.auth.admin")) {
                    Text.err(s, "Yetkin yok.");
                    return true;
                }
                if (args.length < 1) {
                    Text.err(s, "Kullanım: /unregister <oyuncu>");
                    return true;
                }
                Text.send(s, plugin.auth().unregister(args[0])
                        ? "&a" + args[0] + " hesabı sıfırlandı."
                        : "&cBu isimde kayıtlı hesap yok.");
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private static boolean notPlayer(CommandSender s) {
        Text.err(s, "Bu komut sadece oyuncular içindir.");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] args) {
        return List.of();
    }
}
