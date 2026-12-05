package pl.kiwihub;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.util.StringUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Komendy administracyjne:
 * /kiwi reload
 * /kiwi pieniadze <dodaj|zabierz|ustaw> <nick> <kwota>
 */
public class KiwiCommand implements CommandExecutor, TabCompleter {

    private final KiwiHub plugin;

    public KiwiCommand(KiwiHub plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("kiwihub.admin")) {
            Msg.send(sender, "&cNie masz uprawnień.");
            return true;
        }
        if (args.length == 0) {
            usage(sender);
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "reload" -> {
                plugin.reloadConfig();
                plugin.boards().rebuildAll();
                Msg.send(sender, "&aKonfiguracja przeładowana.");
            }
            case "pieniadze", "pieniądze", "kasa" -> money(sender, args);
            default -> usage(sender);
        }
        return true;
    }

    private void usage(CommandSender s) {
        Msg.send(s, "&f/kiwi reload");
        Msg.send(s, "&f/kiwi pieniadze <dodaj|zabierz|ustaw> <nick> <kwota>");
    }

    private void money(CommandSender sender, String[] args) {
        if (args.length < 4) {
            usage(sender);
            return;
        }
        PlayerData d = plugin.data().playerByName(args[2]);
        if (d == null) {
            Msg.send(sender, "&cNie znam gracza &f" + args[2] + "&c.");
            return;
        }
        double amount;
        try {
            amount = Double.parseDouble(args[3].replace(',', '.'));
        } catch (NumberFormatException ex) {
            Msg.send(sender, "&cNieprawidłowa kwota.");
            return;
        }
        if (amount < 0) {
            Msg.send(sender, "&cKwota nie może być ujemna.");
            return;
        }

        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "dodaj" -> d.money += amount;
            case "zabierz" -> d.money = Math.max(0, d.money - amount);
            case "ustaw" -> d.money = amount;
            default -> {
                usage(sender);
                return;
            }
        }

        Msg.send(sender, "&7Gracz &a" + d.name + " &7ma teraz &a" + (long) d.money + plugin.getConfig().getString("waluta", "$") + "&7.");
        Player online = Bukkit.getPlayer(d.uuid);
        if (online != null) plugin.boards().update(online);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (!sender.hasPermission("kiwihub.admin")) return out;
        if (args.length == 1) {
            StringUtil.copyPartialMatches(args[0], List.of("reload", "pieniadze"), out);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("pieniadze")) {
            StringUtil.copyPartialMatches(args[1], List.of("dodaj", "zabierz", "ustaw"), out);
        } else if (args.length == 3 && args[0].equalsIgnoreCase("pieniadze")) {
            List<String> names = new ArrayList<>();
            for (Player p : Bukkit.getOnlinePlayers()) names.add(p.getName());
            StringUtil.copyPartialMatches(args[2], names, out);
        }
        return out;
    }
}
