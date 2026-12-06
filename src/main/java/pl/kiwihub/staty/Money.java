package pl.kiwihub.staty;

import org.bukkit.Bukkit;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;

/**
 * Pieniądze gracza trzymane w scoreboardzie (główny scoreboard serwera).
 * Nazwa celu (objective) jest w config.yml: scoreboard-cel.
 * Zadziała też dla graczy offline - wynik jest przypisany do nicku.
 */
public final class Money {

    private final KiwiHubStaty plugin;

    public Money(KiwiHubStaty plugin) {
        this.plugin = plugin;
    }

    private String objectiveName() {
        return plugin.getConfig().getString("scoreboard-cel", "pieniadze");
    }

    /** Zwraca cel scoreboardu; jeśli nie istnieje, tworzy go. */
    private Objective objective() {
        Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard();
        Objective o = sb.getObjective(objectiveName());
        if (o == null) {
            o = sb.registerNewObjective(objectiveName(), Criteria.DUMMY, Msg.c("&aPieniądze"));
            plugin.getLogger().info("Utworzono cel scoreboardu '" + objectiveName() + "'.");
        }
        return o;
    }

    /** Aktualny stan konta gracza (0 jeśli nie ma wyniku). */
    public long get(String playerName) {
        return objective().getScore(playerName).getScore();
    }

    public void set(String playerName, long amount) {
        objective().getScore(playerName).setScore((int) Math.max(0, Math.min(Integer.MAX_VALUE, amount)));
    }

    public void add(String playerName, long amount) {
        set(playerName, get(playerName) + amount);
    }

    public void take(String playerName, long amount) {
        set(playerName, Math.max(0, get(playerName) - amount));
    }
}
