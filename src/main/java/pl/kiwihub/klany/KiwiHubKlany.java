package pl.kiwihub.klany;

import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Statistic;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class KiwiHubKlany extends JavaPlugin implements Listener, TabExecutor {

    // ====== USTAWIENIA ======
    private static final int TAG_MIN = 2, TAG_MAX = 5;
    private static final int NAME_MIN = 3, NAME_MAX = 16;
    private static final int MAX_MEMBERS = 10;
    private static final int INVITE_SECONDS = 60;
    private static final String PREFIX = "&8[&6Klan&8] &7";

    private static final LegacyComponentSerializer L = LegacyComponentSerializer.legacyAmpersand();

    static class Clan {
        String tag, name;
        UUID owner, deputy;
        Set<UUID> members = new LinkedHashSet<>();
        boolean pvp = true; // PVP między członkami klanu
        int kills, deaths;
    }

    private record Invite(String tag, long expires) {}

    private final Map<String, Clan> clans = new LinkedHashMap<>();   // klucz: TAG wielkimi literami
    private final Map<UUID, Clan> byPlayer = new HashMap<>();
    private final Map<UUID, Invite> invites = new HashMap<>();
    private File file;

    // ====== START / STOP ======
    @Override
    public void onEnable() {
        file = new File(getDataFolder(), "klany.yml");
        load();
        getServer().getPluginManager().registerEvents(this, this);
        getCommand("klan").setExecutor(this);
        getCommand("klan").setTabCompleter(this);
    }

    @Override
    public void onDisable() {
        save();
    }

    // ====== API dla innych pluginów (np. scoreboard) ======
    public String getClanTag(UUID id) {
        Clan c = byPlayer.get(id);
        return c == null ? null : c.tag;
    }

    public String getClanName(UUID id) {
        Clan c = byPlayer.get(id);
        return c == null ? null : c.name;
    }

    // ====== ZAPIS / ODCZYT ======
    private void load() {
        clans.clear();
        byPlayer.clear();
        YamlConfiguration data = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection sec = data.getConfigurationSection("klany");
        if (sec == null) return;
        for (String key : sec.getKeys(false)) {
            ConfigurationSection s = sec.getConfigurationSection(key);
            if (s == null) continue;
            try {
                Clan c = new Clan();
                c.tag = s.getString("tag", key);
                c.name = s.getString("nazwa", key);
                c.owner = UUID.fromString(s.getString("wlasciciel"));
                String dep = s.getString("zastepca", "");
                c.deputy = dep.isEmpty() ? null : UUID.fromString(dep);
                for (String m : s.getStringList("czlonkowie")) c.members.add(UUID.fromString(m));
                c.members.add(c.owner);
                c.pvp = s.getBoolean("pvp", true);
                c.kills = s.getInt("zabojstwa");
                c.deaths = s.getInt("smierci");
                clans.put(c.tag.toUpperCase(Locale.ROOT), c);
                for (UUID u : c.members) byPlayer.put(u, c);
            } catch (Exception e) {
                getLogger().warning("Nie udało się wczytać klanu " + key + ": " + e.getMessage());
            }
        }
    }

    private void save() {
        YamlConfiguration data = new YamlConfiguration();
        for (Clan c : clans.values()) {
            String p = "klany." + c.tag.toUpperCase(Locale.ROOT) + ".";
            data.set(p + "tag", c.tag);
            data.set(p + "nazwa", c.name);
            data.set(p + "wlasciciel", c.owner.toString());
            data.set(p + "zastepca", c.deputy == null ? "" : c.deputy.toString());
            List<String> members = new ArrayList<>();
            for (UUID u : c.members) members.add(u.toString());
            data.set(p + "czlonkowie", members);
            data.set(p + "pvp", c.pvp);
            data.set(p + "zabojstwa", c.kills);
            data.set(p + "smierci", c.deaths);
        }
        try {
            getDataFolder().mkdirs();
            data.save(file);
        } catch (IOException e) {
            getLogger().severe("Nie udało się zapisać klany.yml: " + e.getMessage());
        }
    }

    // ====== POMOCNICZE ======
    private void msg(CommandSender s, String text) {
        s.sendMessage(L.deserialize(PREFIX + text));
    }

    private void broadcast(Clan c, String text) {
        for (UUID u : c.members) {
            Player p = Bukkit.getPlayer(u);
            if (p != null) msg(p, text);
        }
    }

    private String nameOf(UUID id) {
        String n = Bukkit.getOfflinePlayer(id).getName();
        return n != null ? n : id.toString().substring(0, 8);
    }

    private String norm(String s) {
        String n = Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.replace('ł', 'l');
    }

    private boolean isLeader(Clan c, UUID id) {
        return id.equals(c.owner) || id.equals(c.deputy);
    }

    private UUID findMember(Clan c, String name) {
        for (UUID u : c.members) {
            if (nameOf(u).equalsIgnoreCase(name)) return u;
        }
        return null;
    }

    private void removeMember(Clan c, UUID id) {
        c.members.remove(id);
        byPlayer.remove(id);
        if (id.equals(c.deputy)) c.deputy = null;
    }

    // ====== KOMENDA /klan ======
    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Tylko dla graczy.");
            return true;
        }
        if (args.length == 0) {
            help(p);
            return true;
        }
        switch (norm(args[0])) {
            case "stworz" -> create(p, args);
            case "zapros" -> invite(p, args);
            case "dolacz" -> join(p, args);
            case "info" -> info(p, args);
            case "zastepca" -> deputy(p, args);
            case "usun" -> delete(p);
            case "pvp" -> togglePvp(p);
            case "opusc" -> leave(p);
            case "wyrzuc", "wyzuc" -> kick(p, args);
            default -> help(p);
        }
        return true;
    }

    private void help(Player p) {
        msg(p, "&6Komendy klanu:");
        p.sendMessage(L.deserialize("&e/klan stwórz <tag> <nazwa> &7- tworzy klan"));
        p.sendMessage(L.deserialize("&e/klan zaproś <nick> &7- zaprasza gracza"));
        p.sendMessage(L.deserialize("&e/klan dołącz [tag] &7- przyjmuje zaproszenie"));
        p.sendMessage(L.deserialize("&e/klan info &7- informacje o klanie"));
        p.sendMessage(L.deserialize("&e/klan zastępca <nick> &7- ustawia zastępcę"));
        p.sendMessage(L.deserialize("&e/klan pvp &7- włącza/wyłącza pvp w klanie"));
        p.sendMessage(L.deserialize("&e/klan wyrzuć <nick> &7- wyrzuca gracza"));
        p.sendMessage(L.deserialize("&e/klan opuść &7- opuszcza klan"));
        p.sendMessage(L.deserialize("&e/klan usuń &7- usuwa klan"));
    }

    private void create(Player p, String[] args) {
        if (byPlayer.containsKey(p.getUniqueId())) {
            msg(p, "&cJesteś już w klanie.");
            return;
        }
        if (args.length < 3) {
            msg(p, "&cUżycie: /klan stwórz <tag> <nazwa>");
            return;
        }
        String tag = args[1];
        if (!tag.matches("[A-Za-z0-9]{" + TAG_MIN + "," + TAG_MAX + "}")) {
            msg(p, "&cTag musi mieć " + TAG_MIN + "-" + TAG_MAX + " znaków (litery i cyfry).");
            return;
        }
        String name = String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length));
        if (name.length() < NAME_MIN || name.length() > NAME_MAX) {
            msg(p, "&cNazwa musi mieć " + NAME_MIN + "-" + NAME_MAX + " znaków.");
            return;
        }
        if (clans.containsKey(tag.toUpperCase(Locale.ROOT))) {
            msg(p, "&cKlan z takim tagiem już istnieje.");
            return;
        }
        for (Clan c : clans.values()) {
            if (c.name.equalsIgnoreCase(name)) {
                msg(p, "&cKlan z taką nazwą już istnieje.");
                return;
            }
        }
        Clan c = new Clan();
        c.tag = tag;
        c.name = name;
        c.owner = p.getUniqueId();
        c.members.add(p.getUniqueId());
        clans.put(tag.toUpperCase(Locale.ROOT), c);
        byPlayer.put(p.getUniqueId(), c);
        save();
        msg(p, "&aStworzyłeś klan &6[" + tag + "] " + name + "&a.");
    }

    private void invite(Player p, String[] args) {
        Clan c = byPlayer.get(p.getUniqueId());
        if (c == null) {
            msg(p, "&cNie jesteś w klanie.");
            return;
        }
        if (!isLeader(c, p.getUniqueId())) {
            msg(p, "&cTylko właściciel i zastępca mogą zapraszać.");
            return;
        }
        if (args.length < 2) {
            msg(p, "&cUżycie: /klan zaproś <nick>");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            msg(p, "&cNie znaleziono gracza online o takim nicku.");
            return;
        }
        if (target.equals(p)) {
            msg(p, "&cNie możesz zaprosić samego siebie.");
            return;
        }
        if (byPlayer.containsKey(target.getUniqueId())) {
            msg(p, "&cTen gracz jest już w klanie.");
            return;
        }
        if (c.members.size() >= MAX_MEMBERS) {
            msg(p, "&cKlan jest pełny (max " + MAX_MEMBERS + " graczy).");
            return;
        }
        invites.put(target.getUniqueId(), new Invite(c.tag, System.currentTimeMillis() + INVITE_SECONDS * 1000L));
        msg(p, "&aZaprosiłeś &f" + target.getName() + "&a do klanu.");
        msg(target, "&aZostałeś zaproszony do klanu &6[" + c.tag + "] " + c.name
                + "&a. Wpisz &e/klan dołącz &a w ciągu " + INVITE_SECONDS + " sekund.");
    }

    private void join(Player p, String[] args) {
        if (byPlayer.containsKey(p.getUniqueId())) {
            msg(p, "&cJesteś już w klanie.");
            return;
        }
        Invite inv = invites.get(p.getUniqueId());
        if (inv == null || inv.expires() < System.currentTimeMillis()) {
            invites.remove(p.getUniqueId());
            msg(p, "&cNie masz aktywnego zaproszenia.");
            return;
        }
        if (args.length >= 2 && !args[1].equalsIgnoreCase(inv.tag())) {
            msg(p, "&cNie masz zaproszenia do klanu o takim tagu.");
            return;
        }
        Clan c = clans.get(inv.tag().toUpperCase(Locale.ROOT));
        invites.remove(p.getUniqueId());
        if (c == null) {
            msg(p, "&cTen klan już nie istnieje.");
            return;
        }
        if (c.members.size() >= MAX_MEMBERS) {
            msg(p, "&cKlan jest pełny.");
            return;
        }
        c.members.add(p.getUniqueId());
        byPlayer.put(p.getUniqueId(), c);
        save();
        broadcast(c, "&f" + p.getName() + " &adołączył do klanu.");
    }

    private void info(Player p, String[] args) {
        Clan c = args.length >= 2 ? clans.get(args[1].toUpperCase(Locale.ROOT)) : byPlayer.get(p.getUniqueId());
        if (c == null) {
            msg(p, args.length >= 2 ? "&cNie ma klanu o takim tagu." : "&cNie jesteś w klanie.");
            return;
        }
        p.sendMessage(L.deserialize("&6===== Klan [" + c.tag + "] " + c.name + " ====="));
        p.sendMessage(L.deserialize("&7Właściciel: &f" + nameOf(c.owner)));
        p.sendMessage(L.deserialize("&7Zastępca: &f" + (c.deputy == null ? "Brak" : nameOf(c.deputy))));
        p.sendMessage(L.deserialize("&7Zabójstwa klanu: &a" + c.kills + " &7Śmierci klanu: &c" + c.deaths));
        p.sendMessage(L.deserialize("&7PVP w klanie: " + (c.pvp ? "&awłączone" : "&cwyłączone")));
        p.sendMessage(L.deserialize("&7Gracze (" + c.members.size() + "/" + MAX_MEMBERS + ") &8(zabójstwa/śmierci):"));
        for (UUID u : c.members) {
            OfflinePlayer op = Bukkit.getOfflinePlayer(u);
            int k = 0, d = 0;
            try {
                k = op.getStatistic(Statistic.PLAYER_KILLS);
                d = op.getStatistic(Statistic.DEATHS);
            } catch (Exception ignored) {
            }
            String color = op.isOnline() ? "&a" : "&7";
            p.sendMessage(L.deserialize(" &8- " + color + nameOf(u) + " &8(&f" + k + "&8/&f" + d + "&8)"));
        }
    }

    private void deputy(Player p, String[] args) {
        Clan c = byPlayer.get(p.getUniqueId());
        if (c == null) {
            msg(p, "&cNie jesteś w klanie.");
            return;
        }
        if (!p.getUniqueId().equals(c.owner)) {
            msg(p, "&cTylko właściciel może ustawić zastępcę.");
            return;
        }
        if (args.length < 2) {
            msg(p, "&cUżycie: /klan zastępca <nick>");
            return;
        }
        UUID target = findMember(c, args[1]);
        if (target == null) {
            msg(p, "&cTen gracz nie jest w Twoim klanie.");
            return;
        }
        if (target.equals(c.owner)) {
            msg(p, "&cWłaściciel nie może być zastępcą.");
            return;
        }
        if (target.equals(c.deputy)) {
            msg(p, "&cTen gracz już jest zastępcą.");
            return;
        }
        c.deputy = target; // tylko jeden zastępca - poprzedni zostaje zastąpiony
        save();
        broadcast(c, "&f" + nameOf(target) + " &ajest teraz zastępcą klanu.");
    }

    private void delete(Player p) {
        Clan c = byPlayer.get(p.getUniqueId());
        if (c == null) {
            msg(p, "&cNie jesteś w klanie.");
            return;
        }
        if (!p.getUniqueId().equals(c.owner)) {
            msg(p, "&cTylko właściciel może usunąć klan.");
            return;
        }
        broadcast(c, "&cKlan &6[" + c.tag + "] " + c.name + " &czostał usunięty.");
        for (UUID u : new ArrayList<>(c.members)) byPlayer.remove(u);
        clans.remove(c.tag.toUpperCase(Locale.ROOT));
        save();
    }

    private void togglePvp(Player p) {
        Clan c = byPlayer.get(p.getUniqueId());
        if (c == null) {
            msg(p, "&cNie jesteś w klanie.");
            return;
        }
        if (!isLeader(c, p.getUniqueId())) {
            msg(p, "&cTylko właściciel i zastępca mogą zmienić pvp.");
            return;
        }
        c.pvp = !c.pvp;
        save();
        broadcast(c, c.pvp ? "&aPVP w klanie zostało &lwłączone&a." : "&cPVP w klanie zostało &lwyłączone&c.");
    }

    private void leave(Player p) {
        Clan c = byPlayer.get(p.getUniqueId());
        if (c == null) {
            msg(p, "&cNie jesteś w klanie.");
            return;
        }
        if (p.getUniqueId().equals(c.owner)) {
            msg(p, "&cJesteś właścicielem. Użyj &e/klan usuń&c, aby usunąć klan.");
            return;
        }
        removeMember(c, p.getUniqueId());
        save();
        msg(p, "&aOpuściłeś klan &6[" + c.tag + "] " + c.name + "&a.");
        broadcast(c, "&f" + p.getName() + " &copuścił klan.");
    }

    private void kick(Player p, String[] args) {
        Clan c = byPlayer.get(p.getUniqueId());
        if (c == null) {
            msg(p, "&cNie jesteś w klanie.");
            return;
        }
        if (!isLeader(c, p.getUniqueId())) {
            msg(p, "&cTylko właściciel i zastępca mogą wyrzucać graczy.");
            return;
        }
        if (args.length < 2) {
            msg(p, "&cUżycie: /klan wyrzuć <nick>");
            return;
        }
        UUID target = findMember(c, args[1]);
        if (target == null) {
            msg(p, "&cTen gracz nie jest w Twoim klanie.");
            return;
        }
        if (target.equals(c.owner)) {
            msg(p, "&cNie możesz wyrzucić właściciela.");
            return;
        }
        if (target.equals(p.getUniqueId())) {
            msg(p, "&cNie możesz wyrzucić samego siebie. Użyj &e/klan opuść&c.");
            return;
        }
        if (target.equals(c.deputy) && !p.getUniqueId().equals(c.owner)) {
            msg(p, "&cZastępcę może wyrzucić tylko właściciel.");
            return;
        }
        String targetName = nameOf(target);
        removeMember(c, target);
        save();
        broadcast(c, "&f" + targetName + " &czostał wyrzucony z klanu.");
        Player online = Bukkit.getPlayer(target);
        if (online != null) msg(online, "&cZostałeś wyrzucony z klanu &6[" + c.tag + "] " + c.name + "&c.");
    }

    // ====== PVP W KLANIE ======
    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victim)) return;
        Player attacker = null;
        if (e.getDamager() instanceof Player pl) attacker = pl;
        else if (e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player shooter) attacker = shooter;
        if (attacker == null || attacker.equals(victim)) return;

        Clan a = byPlayer.get(attacker.getUniqueId());
        Clan v = byPlayer.get(victim.getUniqueId());
        if (a != null && a == v && !a.pvp) {
            e.setCancelled(true);
            msg(attacker, "&cPVP w Twoim klanie jest wyłączone.");
        }
    }

    // ====== ZABÓJSTWA / ŚMIERCI KLANU ======
    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player victim = e.getEntity();
        Player killer = victim.getKiller();
        Clan v = byPlayer.get(victim.getUniqueId());
        Clan k = killer == null ? null : byPlayer.get(killer.getUniqueId());
        boolean changed = false;
        if (v != null) {
            v.deaths++;
            changed = true;
        }
        if (k != null && k != v) {
            k.kills++;
            changed = true;
        }
        if (changed) save();
    }

    // ====== TAB ======
    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            for (String s : List.of("stwórz", "zaproś", "dołącz", "info", "zastępca", "usuń", "pvp", "opuść", "wyrzuć")) {
                if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(s);
            }
        } else if (args.length == 2) {
            String sub = norm(args[0]);
            if (sub.equals("zapros")) {
                for (Player pl : Bukkit.getOnlinePlayers()) out.add(pl.getName());
            } else if ((sub.equals("zastepca") || sub.equals("wyrzuc") || sub.equals("wyzuc")) && sender instanceof Player p) {
                Clan c = byPlayer.get(p.getUniqueId());
                if (c != null) for (UUID u : c.members) out.add(nameOf(u));
            }
            out.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT)));
        }
        return out;
    }
}
