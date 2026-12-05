package pl.kiwihub;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

public class DataManager {

    private final KiwiHub plugin;
    private final File playersFile;
    private final File clansFile;

    private final Map<UUID, PlayerData> players = new HashMap<>();
    /** Klucz: tag małymi literami. */
    private final Map<String, Clan> clans = new LinkedHashMap<>();
    private final Map<UUID, Clan> memberClan = new HashMap<>();

    public DataManager(KiwiHub plugin) {
        this.plugin = plugin;
        this.playersFile = new File(plugin.getDataFolder(), "gracze.yml");
        this.clansFile = new File(plugin.getDataFolder(), "klany.yml");
    }

    // ---------------------------------------------------------------- ładowanie / zapis

    public void load() {
        plugin.getDataFolder().mkdirs();
        players.clear();
        clans.clear();
        memberClan.clear();

        YamlConfiguration p = YamlConfiguration.loadConfiguration(playersFile);
        ConfigurationSection ps = p.getConfigurationSection("gracze");
        if (ps != null) {
            for (String key : ps.getKeys(false)) {
                try {
                    UUID id = UUID.fromString(key);
                    ConfigurationSection s = ps.getConfigurationSection(key);
                    if (s == null) continue;
                    PlayerData d = new PlayerData(id, s.getString("nick", "?"));
                    d.kills = s.getInt("zabojstwa");
                    d.deaths = s.getInt("smierci");
                    d.money = s.getDouble("pieniadze");
                    d.playSeconds = s.getLong("czas");
                    players.put(id, d);
                } catch (IllegalArgumentException ignored) {
                    // zły UUID - pomijamy wpis
                }
            }
        }

        YamlConfiguration c = YamlConfiguration.loadConfiguration(clansFile);
        ConfigurationSection cs = c.getConfigurationSection("klany");
        if (cs != null) {
            for (String key : cs.getKeys(false)) {
                ConfigurationSection s = cs.getConfigurationSection(key);
                if (s == null) continue;
                try {
                    UUID owner = UUID.fromString(s.getString("wlasciciel", ""));
                    Clan clan = new Clan(s.getString("tag", key).toUpperCase(Locale.ROOT), s.getString("nazwa", key), owner);
                    String dep = s.getString("zastepca");
                    if (dep != null && !dep.isEmpty()) clan.deputy = UUID.fromString(dep);
                    clan.pvp = s.getBoolean("pvp", false);
                    for (String m : s.getStringList("czlonkowie")) {
                        clan.members.add(UUID.fromString(m));
                    }
                    clans.put(clan.tag.toLowerCase(Locale.ROOT), clan);
                    for (UUID m : clan.members) memberClan.put(m, clan);
                } catch (IllegalArgumentException ignored) {
                    plugin.getLogger().warning("Pominięto uszkodzony klan: " + key);
                }
            }
        }
    }

    public void save() {
        YamlConfiguration p = new YamlConfiguration();
        for (PlayerData d : players.values()) {
            String base = "gracze." + d.uuid;
            p.set(base + ".nick", d.name);
            p.set(base + ".zabojstwa", d.kills);
            p.set(base + ".smierci", d.deaths);
            p.set(base + ".pieniadze", d.money);
            p.set(base + ".czas", d.playSeconds);
        }

        YamlConfiguration c = new YamlConfiguration();
        for (Clan clan : clans.values()) {
            String base = "klany." + clan.tag.toLowerCase(Locale.ROOT);
            c.set(base + ".tag", clan.tag);
            c.set(base + ".nazwa", clan.name);
            c.set(base + ".wlasciciel", clan.owner.toString());
            c.set(base + ".zastepca", clan.deputy == null ? "" : clan.deputy.toString());
            c.set(base + ".pvp", clan.pvp);
            List<String> members = new ArrayList<>();
            for (UUID m : clan.members) members.add(m.toString());
            c.set(base + ".czlonkowie", members);
        }

        try {
            p.save(playersFile);
            c.save(clansFile);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Nie udało się zapisać danych!", e);
        }
    }

    // ---------------------------------------------------------------- gracze

    /** Zwraca dane gracza, tworząc je jeśli nie istnieją. Aktualizuje nick. */
    public PlayerData player(UUID id, String name) {
        PlayerData d = players.computeIfAbsent(id, k -> new PlayerData(k, name));
        d.name = name;
        return d;
    }

    public PlayerData playerOrNull(UUID id) {
        return players.get(id);
    }

    public PlayerData playerByName(String name) {
        for (PlayerData d : players.values()) {
            if (d.name.equalsIgnoreCase(name)) return d;
        }
        return null;
    }

    // ---------------------------------------------------------------- klany

    public Clan clanOf(UUID id) {
        return memberClan.get(id);
    }

    public Clan clanByTag(String tag) {
        return clans.get(tag.toLowerCase(Locale.ROOT));
    }

    public boolean nameTaken(String name) {
        for (Clan c : clans.values()) {
            if (c.name.equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    public Collection<Clan> clans() {
        return clans.values();
    }

    public Clan createClan(String tag, String name, UUID owner) {
        Clan c = new Clan(tag.toUpperCase(Locale.ROOT), name, owner);
        clans.put(c.tag.toLowerCase(Locale.ROOT), c);
        memberClan.put(owner, c);
        return c;
    }

    public void deleteClan(Clan c) {
        for (UUID m : c.members) memberClan.remove(m);
        clans.remove(c.tag.toLowerCase(Locale.ROOT));
    }

    public void addMember(Clan c, UUID id) {
        c.members.add(id);
        memberClan.put(id, c);
    }

    public void removeMember(Clan c, UUID id) {
        c.members.remove(id);
        memberClan.remove(id);
        if (id.equals(c.deputy)) c.deputy = null;
    }

    public int clanKills(Clan c) {
        int sum = 0;
        for (UUID m : c.members) {
            PlayerData d = players.get(m);
            if (d != null) sum += d.kills;
        }
        return sum;
    }

    public int clanDeaths(Clan c) {
        int sum = 0;
        for (UUID m : c.members) {
            PlayerData d = players.get(m);
            if (d != null) sum += d.deaths;
        }
        return sum;
    }
}
