package pl.kiwihub.scoreboard;

import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Statistic;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.lang.reflect.Method;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public class KiwiHubScoreboard extends JavaPlugin implements Listener {

    private final LegacyComponentSerializer legacy = LegacyComponentSerializer.legacyAmpersand();
    private final Map<UUID, Scoreboard> boards = new HashMap<>();
    private final DecimalFormat moneyFormat = new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(Locale.US));

    private String title;
    private List<String> lines;
    private String clanPlaceholder;
    private String noClan;
    private BukkitTask task;

    // Vault (przez refleksję, żeby nie wymagać biblioteki przy kompilacji)
    private Object economy;
    private Method getBalance;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadSettings();
        getServer().getPluginManager().registerEvents(this, this);
        for (Player p : getServer().getOnlinePlayers()) createBoard(p);
        startTask();
    }

    @Override
    public void onDisable() {
        if (task != null) task.cancel();
        for (Player p : getServer().getOnlinePlayers()) {
            p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
        }
        boards.clear();
    }

    private void loadSettings() {
        title = getConfig().getString("tytul", "&6&lKIWIHUB.PL");
        lines = getConfig().getStringList("linie");
        if (lines.size() > 15) lines = lines.subList(0, 15);
        clanPlaceholder = getConfig().getString("klan-placeholder", "%simpleclans_clan_name%");
        noClan = getConfig().getString("brak-klanu", "Brak");
    }

    private void startTask() {
        if (task != null) task.cancel();
        long period = Math.max(1, getConfig().getLong("odswiezanie-ticki", 20));
        task = getServer().getScheduler().runTaskTimer(this, this::updateAll, period, period);
    }

    private void updateAll() {
        for (Player p : getServer().getOnlinePlayers()) updateBoard(p);
    }

    // ====== SCOREBOARD ======
    private String entry(int i) {
        return "\u00a7" + Integer.toHexString(i) + "\u00a7r";
    }

    private void createBoard(Player p) {
        Scoreboard sb = Bukkit.getScoreboardManager().getNewScoreboard();
        Objective obj = sb.registerNewObjective("kiwihub", Criteria.DUMMY, legacy.deserialize(title));
        obj.setDisplaySlot(DisplaySlot.SIDEBAR);
        obj.numberFormat(NumberFormat.blank()); // ukrywa czerwone numerki po prawej
        for (int i = 0; i < lines.size(); i++) {
            Team team = sb.registerNewTeam("l" + i);
            String entry = entry(i);
            team.addEntry(entry);
            obj.getScore(entry).setScore(lines.size() - i);
        }
        boards.put(p.getUniqueId(), sb);
        p.setScoreboard(sb);
        updateBoard(p);
    }

    private void updateBoard(Player p) {
        Scoreboard sb = boards.get(p.getUniqueId());
        if (sb == null) return;
        for (int i = 0; i < lines.size(); i++) {
            Team team = sb.getTeam("l" + i);
            if (team == null) continue;
            Component text = legacy.deserialize(fill(p, lines.get(i)));
            if (!text.equals(team.prefix())) team.prefix(text);
        }
    }

    private String fill(Player p, String template) {
        AttributeInstance maxHealth = p.getAttribute(Attribute.MAX_HEALTH);
        int hearts = maxHealth == null ? 10 : (int) Math.round(maxHealth.getValue() / 2.0);

        long seconds = p.getStatistic(Statistic.PLAY_ONE_MINUTE) / 20L;
        String time = (seconds / 3600) + "h " + ((seconds % 3600) / 60) + "m";

        return template
                .replace("{gracz}", clean(p.getName()))
                .replace("{klan}", clean(clan(p)))
                .replace("{serca}", String.valueOf(hearts))
                .replace("{czas}", time)
                .replace("{pieniadze}", money(p))
                .replace("{zabojstwa}", String.valueOf(p.getStatistic(Statistic.PLAYER_KILLS)))
                .replace("{smierci}", String.valueOf(p.getStatistic(Statistic.DEATHS)));
    }

    private String clean(String s) {
        return s.replace('\u00a7', '&');
    }

    // ====== KLAN (PlaceholderAPI) ======
    private String clan(Player p) {
        Plugin klany = getServer().getPluginManager().getPlugin("KiwiHubKlany");
        if (klany != null && klany.isEnabled()) {
            try {
                Method m = klany.getClass().getMethod("getClanTag", UUID.class);
                Object tag = m.invoke(klany, p.getUniqueId());
                return tag == null ? noClan : (String) tag;
            } catch (Exception ignored) {
            }
        }
        if (!getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) return noClan;
        try {
            Class<?> papi = Class.forName("me.clip.placeholderapi.PlaceholderAPI");
            Method m = papi.getMethod("setPlaceholders", Player.class, String.class);
            String result = (String) m.invoke(null, p, clanPlaceholder);
            if (result == null || result.isBlank() || result.equals(clanPlaceholder) || result.equals("-")) return noClan;
            return result;
        } catch (Exception e) {
            return noClan;
        }
    }

    // ====== PIENIĄDZE (Vault) ======
    @SuppressWarnings("unchecked")
    private void setupEconomy() {
        if (economy != null || !getServer().getPluginManager().isPluginEnabled("Vault")) return;
        try {
            Class<Object> econClass = (Class<Object>) Class.forName("net.milkbowl.vault.economy.Economy");
            RegisteredServiceProvider<Object> rsp = getServer().getServicesManager().getRegistration(econClass);
            if (rsp == null) return;
            economy = rsp.getProvider();
            getBalance = econClass.getMethod("getBalance", OfflinePlayer.class);
        } catch (Exception ignored) {
        }
    }

    private String money(Player p) {
        setupEconomy();
        if (economy == null || getBalance == null) return "0";
        try {
            double balance = (double) getBalance.invoke(economy, p);
            return moneyFormat.format(balance).replace(',', ' ');
        } catch (Exception e) {
            return "0";
        }
    }

    // ====== ZDARZENIA ======
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        createBoard(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        boards.remove(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player victim = e.getEntity();
        Player killer = victim.getKiller();
        // statystyki zapisują się po evencie, więc odświeżamy w następnym ticku
        getServer().getScheduler().runTask(this, () -> {
            updateBoard(victim);
            if (killer != null) updateBoard(killer);
        });
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        getServer().getScheduler().runTask(this, () -> updateBoard(p));
    }

    // ====== KOMENDA ======
    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!sender.hasPermission("kiwihub.reload")) {
            sender.sendMessage("Brak uprawnień.");
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            reloadConfig();
            loadSettings();
            boards.clear();
            for (Player p : getServer().getOnlinePlayers()) createBoard(p);
            startTask();
            sender.sendMessage("Przeładowano konfigurację scoreboardu.");
        } else {
            sender.sendMessage("Użycie: /kiwihub reload");
        }
        return true;
    }
}
