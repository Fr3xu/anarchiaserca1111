package pl.kiwihub.staty;

import java.util.UUID;

public class PlayerData {

    public final UUID uuid;
    public String name;
    public int kills;
    public int deaths;
    public double money;
    /** Czas gry na serwerze w sekundach. */
    public long playSeconds;
    /** Statystyki do GUI /staty */
    public long stone;      // wykopany kamień
    public long ores;       // wykopane rudy
    public long placed;     // postawione bloki
    public long pearls;     // wystrzelone perły
    public long refils;     // zjedzone refile (złote jabłka)
    public long koxes;      // zjedzone koxy (zaklęte złote jabłka)

    public PlayerData(UUID uuid, String name) {
        this.uuid = uuid;
        this.name = name;
    }
}
