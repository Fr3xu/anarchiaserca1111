package pl.kiwihub;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public class KiwiHub extends JavaPlugin {

    private DataManager data;
    private BoardManager boards;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        data = new DataManager(this);
        data.load();

        boards = new BoardManager(this);

        getServer().getPluginManager().registerEvents(new StatsListener(this), this);

        ClanCommand clanCommand = new ClanCommand(this);
        PluginCommand klan = getCommand("klan");
        if (klan != null) {
            klan.setExecutor(clanCommand);
            klan.setTabCompleter(clanCommand);
        }

        KiwiCommand kiwiCommand = new KiwiCommand(this);
        PluginCommand kiwi = getCommand("kiwi");
        if (kiwi != null) {
            kiwi.setExecutor(kiwiCommand);
            kiwi.setTabCompleter(kiwiCommand);
        }

        boards.start();
        for (Player p : Bukkit.getOnlinePlayers()) {
            data.player(p.getUniqueId(), p.getName());
            boards.create(p);
        }

        long saveTicks = Math.max(1, getConfig().getLong("autozapis-minuty", 5)) * 60L * 20L;
        getServer().getScheduler().runTaskTimer(this, () -> data.save(), saveTicks, saveTicks);

        getLogger().info("KiwiHub włączony!");
    }

    @Override
    public void onDisable() {
        if (boards != null) boards.stop();
        if (data != null) data.save();
    }

    public DataManager data() {
        return data;
    }

    public BoardManager boards() {
        return boards;
    }
}
