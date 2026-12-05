package pl.kiwihub;

import java.util.LinkedHashSet;
import java.util.UUID;

public class Clan {

    /** Tag zapisany WIELKIMI literami, np. KIWI. */
    public String tag;
    public String name;
    public UUID owner;
    /** Może być null - zastępca jest tylko jeden. */
    public UUID deputy;
    /** Czy członkowie klanu mogą się bić nawzajem. Domyślnie wyłączone. */
    public boolean pvp = false;
    public final LinkedHashSet<UUID> members = new LinkedHashSet<>();

    public Clan(String tag, String name, UUID owner) {
        this.tag = tag;
        this.name = name;
        this.owner = owner;
        this.members.add(owner);
    }
}
