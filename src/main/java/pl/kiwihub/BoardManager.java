package pl.kiwihub;

import io.papermc.paper.scoreboard.numbers.NumberFormat;
import org.bukkit.Bukkit;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Scoreboard bez migania: każda linia to osobny team, a tekst jest w prefiksie.
 */
public class BoardManager {

    private static final int LINES = 9;

    private final KiwiHub plugin;
    private final Map<UUID, Scoreboard> boards = new HashMap<>();
    private final Map<UUID, String[]> cache = new HashMap<>();
    private BukkitTask task;

    public BoardManager(KiwiHub plugin) {
        this.plugin = plugin;
    }

    public void start() {
        long interval = Math.max(1L, plugin.getConfig().getLong("odswiezanie-ticks", 20L));
        long secondsPerRun = Math.max(1L, interval / 20L);
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                PlayerData d = plugin.data().player(p.getUniqueId(), p.getName());
                d.playSeconds += secondsPerRun;
                update(p);
            }
        }, interval, interval);
    }

    public void stop() {
        if (task != null) task.cancel();
        for (UUID id : boards.keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
        }
        boards.clear();
        cache.clear();
    }

    public void create(Player p) {
        Scoreboard sb = Bukkit.getScoreboardManager().getNewScoreboard();
        Objective obj = sb.registerNewObjective("kiwihub", Criteria.DUMMY,
                Msg.c(plugin.getConfig().getString("tytul", "&a&lKIWIHUB.PL")));
        obj.setDisplaySlot(DisplaySlot.SIDEBAR);
        obj.numberFormat(NumberFormat.blank()); // ukrywa czerwone cyferki po prawej

        for (int i = 0; i < LINES; i++) {
            String entry = entry(i);
            Team t = sb.registerNewTeam("kh" + i);
            t.addEntry(entry);
            obj.getScore(entry).setScore(LINES - i);
        }

        boards.put(p.getUniqueId(), sb);
        cache.remove(p.getUniqueId());
        p.setScoreboard(sb);
        update(p);
    }

    public void remove(Player p) {
        boards.remove(p.getUniqueId());
        cache.remove(p.getUniqueId());
    }

    public void rebuildAll() {
        for (Player p : Bukkit.getOnlinePlayers()) create(p);
    }

    /** Odświeża scoreboard jednego gracza (tylko linie, które się zmieniły). */
    public void update(Player p) {
        Scoreboard sb = boards.get(p.getUniqueId());
        if (sb == null) return;

        PlayerData d = plugin.data().player(p.getUniqueId(), p.getName());
        Clan clan = plugin.data().clanOf(p.getUniqueId());

        String[] lines = buildLines(p, d, clan);
        String[] old = cache.get(p.getUniqueId());
        for (int i = 0; i < LINES; i++) {
            if (old == null || !old[i].equals(lines[i])) {
                Team t = sb.getTeam("kh" + i);
                if (t != null) t.prefix(Msg.c(lines[i]));
            }
        }
        cache.put(p.getUniqueId(), lines);
    }

    // ---------------------------------------------------------------- treść

    private String[] buildLines(Player p, PlayerData d, Clan clan) {
        String currency = plugin.getConfig().getString("waluta", "$");

        String[] l = new String[LINES];
        l[0] = "";
        l[1] = line("gracz", "&b", "Gracz", "&b", p.getName());
        l[2] = line("klan", "&6", "Klan", "&6", clan == null ? "brak" : clan.tag);
        l[3] = line("serca", "&c", "Serca", "&c", hearts(p));
        l[4] = line("czas", "&e", "Czas gry", "&e", formatTime(d.playSeconds));
        l[5] = line("pieniadze", "&a", "Stan konta", "&a", formatMoney(d.money) + currency);
        l[6] = line("zabojstwa", "&c", "Zabójstwa", "&c", String.valueOf(d.kills));
        l[7] = line("smierci", "&7", "Śmierci", "&7", String.valueOf(d.deaths));
        l[8] = "";
        return l;
    }

    /** Ikona w kolorze linii, biały napis, wartość w kolorze linii. */
    private String line(String iconKey, String iconColor, String label, String valueColor, String value) {
        String icon = plugin.getConfig().getString("ikony." + iconKey, "");
        String prefix = icon.isEmpty() ? "" : iconColor + icon + " ";
        return prefix + "&f" + label + ": " + valueColor + value;
    }

    private String hearts(Player p) {
        AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
        double hearts = (max == null ? 20.0 : max.getValue()) / 2.0;
        if (hearts == Math.floor(hearts)) return String.valueOf((int) hearts);
        return String.format(Locale.US, "%.1f", hearts);
    }

    private String formatTime(long seconds) {
        long days = seconds / 86400;
        long hours = (seconds % 86400) / 3600;
        long minutes = (seconds % 3600) / 60;
        if (days > 0) return days + "d " + hours + "h " + minutes + "m";
        if (hours > 0) return hours + "h " + minutes + "m";
        return minutes + "m " + (seconds % 60) + "s";
    }

    private String formatMoney(double money) {
        return String.format(Locale.US, "%.0f", money);
    }

    private String entry(int i) {
        // unikalny, niewidoczny wpis dla każdej linii: §0§r, §1§r, ... §8§r
        return "\u00a7" + Character.forDigit(i, 16) + "\u00a7r";
    }
}
