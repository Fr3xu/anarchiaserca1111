package pl.kiwihub.staty;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/** Dane statystyk graczy (plik gracze.yml w folderze pluginu). */
public class DataManager {

    private final KiwiHubStaty plugin;
    private final File file;
    private final Map<UUID, PlayerData> players = new HashMap<>();

    public DataManager(KiwiHubStaty plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "gracze.yml");
    }

    public void load() {
        plugin.getDataFolder().mkdirs();
        players.clear();
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection ps = y.getConfigurationSection("gracze");
        if (ps == null) return;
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
                d.stone = s.getLong("kamien");
                d.ores = s.getLong("rudy");
                d.placed = s.getLong("postawione");
                d.pearls = s.getLong("perly");
                d.refils = s.getLong("refile");
                d.koxes = s.getLong("koxy");
                players.put(id, d);
            } catch (IllegalArgumentException ignored) {
                // zły UUID - pomijamy wpis
            }
        }
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (PlayerData d : players.values()) {
            String base = "gracze." + d.uuid;
            y.set(base + ".nick", d.name);
            y.set(base + ".zabojstwa", d.kills);
            y.set(base + ".smierci", d.deaths);
            y.set(base + ".pieniadze", d.money);
            y.set(base + ".czas", d.playSeconds);
            y.set(base + ".kamien", d.stone);
            y.set(base + ".rudy", d.ores);
            y.set(base + ".postawione", d.placed);
            y.set(base + ".perly", d.pearls);
            y.set(base + ".refile", d.refils);
            y.set(base + ".koxy", d.koxes);
        }
        try {
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Nie udało się zapisać statystyk!", e);
        }
    }

    /** Zwraca dane gracza, tworząc je jeśli nie istnieją. Aktualizuje nick. */
    public PlayerData player(UUID id, String name) {
        PlayerData d = players.computeIfAbsent(id, k -> new PlayerData(k, name));
        d.name = name;
        return d;
    }

    /** Nicki wszystkich znanych graczy (także tych, którzy są offline). */
    public List<String> allNames() {
        List<String> names = new ArrayList<>();
        for (PlayerData d : players.values()) names.add(d.name);
        return names;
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
}
