package pl.kiwihub;

import java.util.UUID;

public class PlayerData {

    public final UUID uuid;
    public String name;
    public int kills;
    public int deaths;
    public double money;
    /** Czas gry na serwerze w sekundach. */
    public long playSeconds;

    public PlayerData(UUID uuid, String name) {
        this.uuid = uuid;
        this.name = name;
    }
}
