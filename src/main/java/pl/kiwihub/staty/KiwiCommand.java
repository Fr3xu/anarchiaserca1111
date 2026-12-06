package pl.kiwihub.staty;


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

    private final KiwiHubStaty plugin;

    public KiwiCommand(KiwiHubStaty plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("kiwihub.staty.admin")) {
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
        long amount;
        try {
            amount = Math.round(Double.parseDouble(args[3].replace(',', '.')));
        } catch (NumberFormatException ex) {
            Msg.send(sender, "&cNieprawidłowa kwota.");
            return;
        }
        if (amount < 0) {
            Msg.send(sender, "&cKwota nie może być ujemna.");
            return;
        }

        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "dodaj" -> plugin.money().add(d.name, amount);
            case "zabierz" -> plugin.money().take(d.name, amount);
            case "ustaw" -> plugin.money().set(d.name, amount);
            default -> {
                usage(sender);
                return;
            }
        }

        Msg.send(sender, "&7Gracz &a" + d.name + " &7ma teraz &a" + plugin.money().get(d.name) + plugin.getConfig().getString("waluta", "$") + "&7.");
        Player online = Bukkit.getPlayer(d.uuid);
        if (online != null && !online.equals(sender)) {
            Msg.send(online, "&7Twój stan konta wynosi teraz &a" + plugin.money().get(d.name) + plugin.getConfig().getString("waluta", "$") + "&7.");
        }

        // od razu odśwież otwarte okna /staty (bez czekania na 30 s)
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            if (viewer.getOpenInventory().getTopInventory().getHolder(false) instanceof StatsGui gui) {
                gui.fill();
            }
        }
        plugin.data().save();
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (!sender.hasPermission("kiwihub.staty.admin")) return out;
        if (args.length == 1) {
            StringUtil.copyPartialMatches(args[0], List.of("reload", "pieniadze"), out);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("pieniadze")) {
            StringUtil.copyPartialMatches(args[1], List.of("dodaj", "zabierz", "ustaw"), out);
        } else if (args.length == 3 && args[0].equalsIgnoreCase("pieniadze")) {
            StringUtil.copyPartialMatches(args[2], plugin.data().allNames(), out);
            java.util.Collections.sort(out, String.CASE_INSENSITIVE_ORDER);
        }
        return out;
    }
}
