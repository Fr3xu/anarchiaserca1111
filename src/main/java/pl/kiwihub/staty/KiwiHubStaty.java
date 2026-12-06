package pl.kiwihub.staty;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** kiwihub.pl staty - samodzielny plugin: zbiera statystyki i otwiera okno /staty. */
public class KiwiHubStaty extends JavaPlugin {

    private DataManager data;
    private Money money;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        data = new DataManager(this);
        data.load();
        money = new Money(this);
        money.get("-"); // tworzy cel scoreboardu jeśli go nie ma

        getServer().getPluginManager().registerEvents(new StatsListener(this), this);

        StatsCommand statsCommand = new StatsCommand(this);
        PluginCommand staty = getCommand("staty");
        if (staty != null) {
            staty.setExecutor(statsCommand);
            staty.setTabCompleter(statsCommand);
        }

        KiwiCommand kiwiCommand = new KiwiCommand(this);
        PluginCommand kiwi = getCommand("kiwi");
        if (kiwi != null) {
            kiwi.setExecutor(kiwiCommand);
            kiwi.setTabCompleter(kiwiCommand);
        }

        for (Player p : Bukkit.getOnlinePlayers()) data.player(p.getUniqueId(), p.getName());

        // czas gry: +1 sekunda dla każdego gracza online
        getServer().getScheduler().runTaskTimer(this, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                data.player(p.getUniqueId(), p.getName()).playSeconds++;
            }
        }, 20L, 20L);

        // odświeżanie otwartych okien /staty
        long guiTicks = Math.max(1L, getConfig().getLong("statystyki-odswiezanie-sekundy", 30L)) * 20L;
        getServer().getScheduler().runTaskTimer(this, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof StatsGui gui) {
                    gui.fill();
                }
            }
        }, guiTicks, guiTicks);

        // autozapis
        long saveTicks = Math.max(1L, getConfig().getLong("autozapis-minuty", 5L)) * 60L * 20L;
        getServer().getScheduler().runTaskTimer(this, () -> data.save(), saveTicks, saveTicks);

        getLogger().info("kiwihub.pl staty włączony!");
    }

    @Override
    public void onDisable() {
        if (data != null) data.save();
    }

    public DataManager data() {
        return data;
    }

    public Money money() {
        return money;
    }
}
