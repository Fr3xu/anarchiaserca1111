package pl.kiwihub.staty;


import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.util.StringUtil;

import java.util.ArrayList;
import java.util.List;

/** /staty [gracz] oraz /statystyki [gracz] */
public class StatsCommand implements CommandExecutor, TabCompleter {

    private final KiwiHubStaty plugin;

    public StatsCommand(KiwiHubStaty plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Tej komendy może użyć tylko gracz.");
            return true;
        }

        PlayerData target;
        if (args.length == 0) {
            target = plugin.data().player(p.getUniqueId(), p.getName());
        } else {
            target = plugin.data().playerByName(args[0]);
            if (target == null) {
                Msg.send(p, "&cNie znam gracza &f" + args[0] + "&c.");
                return true;
            }
        }
        p.openInventory(new StatsGui(plugin, target).getInventory());
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            List<String> names = new ArrayList<>();
            for (Player online : plugin.getServer().getOnlinePlayers()) names.add(online.getName());
            StringUtil.copyPartialMatches(args[0], names, out);
        }
        return out;
    }
}
