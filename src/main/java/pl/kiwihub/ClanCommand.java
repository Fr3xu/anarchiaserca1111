package pl.kiwihub;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.util.StringUtil;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public class ClanCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBCOMMANDS =
            List.of("stwórz", "zaproś", "dołącz", "info", "zastępca", "usuń", "pvp", "opuść", "wyrzuć");

    private record Invite(String tag, long expiresAt) {
    }

    private final KiwiHub plugin;
    private final DataManager data;
    private final Map<UUID, Invite> invites = new HashMap<>();
    private final Map<UUID, Long> deleteConfirm = new HashMap<>();

    public ClanCommand(KiwiHub plugin) {
        this.plugin = plugin;
        this.data = plugin.data();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Tej komendy może użyć tylko gracz.");
            return true;
        }
        if (args.length == 0) {
            help(p);
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "stwórz", "stworz", "utwórz", "utworz", "załóż", "zaloz" -> create(p, args);
            case "zaproś", "zapros" -> invite(p, args);
            case "dołącz", "dolacz", "akceptuj" -> join(p, args);
            case "info" -> info(p, args);
            case "zastępca", "zastepca" -> deputy(p, args);
            case "usuń", "usun" -> delete(p);
            case "pvp" -> pvp(p);
            case "opuść", "opusc" -> leave(p);
            case "wyrzuć", "wyrzuc" -> kick(p, args);
            default -> help(p);
        }
        return true;
    }

    // ---------------------------------------------------------------- komendy

    private void help(Player p) {
        Msg.raw(p, "&8&m          &r &a&lKLANY &8&m          ");
        Msg.raw(p, "&a/klan stwórz <tag> <nazwa> &7- tworzy klan");
        Msg.raw(p, "&a/klan zaproś <nick> &7- zaprasza gracza");
        Msg.raw(p, "&a/klan dołącz &7- przyjmuje zaproszenie");
        Msg.raw(p, "&a/klan info [tag] &7- informacje o klanie");
        Msg.raw(p, "&a/klan zastępca <nick> &7- ustawia zastępcę");
        Msg.raw(p, "&a/klan pvp &7- włącza/wyłącza PvP w klanie");
        Msg.raw(p, "&a/klan wyrzuć <nick> &7- wyrzuca gracza");
        Msg.raw(p, "&a/klan opuść &7- opuszczasz klan");
        Msg.raw(p, "&a/klan usuń &7- usuwa cały klan");
    }

    private void create(Player p, String[] args) {
        if (data.clanOf(p.getUniqueId()) != null) {
            Msg.send(p, "&cMasz już klan! Najpierw go opuść.");
            return;
        }
        if (args.length < 3) {
            Msg.send(p, "&cUżycie: &f/klan stwórz <tag> <nazwa>");
            return;
        }

        int min = plugin.getConfig().getInt("klan.tag-min", 2);
        int max = plugin.getConfig().getInt("klan.tag-max", 5);
        String tag = args[1];
        if (!tag.matches("[A-Za-z0-9]{" + min + "," + max + "}")) {
            Msg.send(p, "&cTag musi mieć &f" + min + "-" + max + " &cznaków (litery i cyfry, bez polskich liter).");
            return;
        }

        String name = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
        if (!name.matches("[\\p{L}0-9 _-]{3,24}")) {
            Msg.send(p, "&cNazwa musi mieć 3-24 znaki (litery, cyfry, spacje).");
            return;
        }

        if (data.clanByTag(tag) != null) {
            Msg.send(p, "&cKlan o takim tagu już istnieje.");
            return;
        }
        if (data.nameTaken(name)) {
            Msg.send(p, "&cKlan o takiej nazwie już istnieje.");
            return;
        }

        Clan clan = data.createClan(tag, name, p.getUniqueId());
        Bukkit.broadcast(Msg.c(Msg.PREFIX + "Gracz &a" + p.getName() + " &7założył klan &a[" + clan.tag + "] " + clan.name + "&7!"));
        plugin.boards().update(p);
    }

    private void invite(Player p, String[] args) {
        Clan clan = data.clanOf(p.getUniqueId());
        if (clan == null) {
            Msg.send(p, "&cNie masz klanu.");
            return;
        }
        if (!isLeader(clan, p.getUniqueId())) {
            Msg.send(p, "&cTylko właściciel lub zastępca może zapraszać.");
            return;
        }
        if (args.length < 2) {
            Msg.send(p, "&cUżycie: &f/klan zaproś <nick>");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            Msg.send(p, "&cGracz &f" + args[1] + " &cnie jest online.");
            return;
        }
        if (data.clanOf(target.getUniqueId()) != null) {
            Msg.send(p, "&cTen gracz ma już klan.");
            return;
        }
        int maxMembers = plugin.getConfig().getInt("klan.max-czlonkow", 10);
        if (clan.members.size() >= maxMembers) {
            Msg.send(p, "&cTwój klan jest pełny (&f" + maxMembers + "&c).");
            return;
        }

        long seconds = plugin.getConfig().getLong("klan.zaproszenie-sekundy", 60);
        invites.put(target.getUniqueId(), new Invite(clan.tag, System.currentTimeMillis() + seconds * 1000L));

        Msg.send(p, "&7Zaprosiłeś &a" + target.getName() + " &7do klanu.");
        Msg.send(target, "&7Gracz &a" + p.getName() + " &7zaprosił Cię do klanu &a[" + clan.tag + "] " + clan.name + "&7.");
        target.sendMessage(Msg.c(Msg.PREFIX + "&7Masz &f" + seconds + "s &7na odpowiedź: ")
                .append(Msg.c("&a&l[KLIKNIJ ABY DOŁĄCZYĆ]")
                        .clickEvent(ClickEvent.runCommand("/klan dołącz " + clan.tag))));
    }

    private void join(Player p, String[] args) {
        if (data.clanOf(p.getUniqueId()) != null) {
            Msg.send(p, "&cMasz już klan.");
            return;
        }
        Invite inv = invites.get(p.getUniqueId());
        if (inv == null || inv.expiresAt() < System.currentTimeMillis()) {
            invites.remove(p.getUniqueId());
            Msg.send(p, "&cNie masz aktywnego zaproszenia do klanu.");
            return;
        }
        if (args.length >= 2 && !args[1].equalsIgnoreCase(inv.tag())) {
            Msg.send(p, "&cNie masz zaproszenia od klanu &f" + args[1] + "&c.");
            return;
        }
        Clan clan = data.clanByTag(inv.tag());
        if (clan == null) {
            invites.remove(p.getUniqueId());
            Msg.send(p, "&cTen klan już nie istnieje.");
            return;
        }
        int maxMembers = plugin.getConfig().getInt("klan.max-czlonkow", 10);
        if (clan.members.size() >= maxMembers) {
            Msg.send(p, "&cTen klan jest już pełny.");
            return;
        }

        invites.remove(p.getUniqueId());
        data.addMember(clan, p.getUniqueId());
        notifyClan(clan, "&a" + p.getName() + " &7dołączył do klanu!");
        refresh(clan);
    }

    private void info(Player p, String[] args) {
        Clan clan = args.length >= 2 ? data.clanByTag(args[1]) : data.clanOf(p.getUniqueId());
        if (clan == null) {
            Msg.send(p, args.length >= 2 ? "&cNie ma klanu o takim tagu." : "&cNie masz klanu. Użyj &f/klan stwórz");
            return;
        }

        int maxMembers = plugin.getConfig().getInt("klan.max-czlonkow", 10);
        Msg.raw(p, "&8&m          &r &a&l[" + clan.tag + "] " + clan.name + " &8&m          ");
        Msg.raw(p, "&eWłaściciel: &f" + nameOf(clan.owner));
        Msg.raw(p, "&bZastępca: &f" + (clan.deputy == null ? "brak" : nameOf(clan.deputy)));
        Msg.raw(p, "&dGracze: &f" + clan.members.size() + "&7/" + maxMembers);
        Msg.raw(p, "&6Zabójstwa: &f" + data.clanKills(clan) + "  &9Śmierci: &f" + data.clanDeaths(clan));
        Msg.raw(p, "&cPvP w klanie: " + (clan.pvp ? "&aWŁĄCZONE" : "&cWYŁĄCZONE"));
        Msg.raw(p, "&7Członkowie:");
        for (UUID id : clan.members) {
            PlayerData d = data.playerOrNull(id);
            boolean online = Bukkit.getPlayer(id) != null;
            String role = id.equals(clan.owner) ? " &6[Właściciel]" : id.equals(clan.deputy) ? " &b[Zastępca]" : "";
            Msg.raw(p, " " + (online ? "&a●" : "&7●") + " &f" + nameOf(id)
                    + " &7(zabójstwa: &6" + (d == null ? 0 : d.kills) + "&7, śmierci: &9" + (d == null ? 0 : d.deaths) + "&7)" + role);
        }
    }

    private void deputy(Player p, String[] args) {
        Clan clan = data.clanOf(p.getUniqueId());
        if (clan == null) {
            Msg.send(p, "&cNie masz klanu.");
            return;
        }
        if (!p.getUniqueId().equals(clan.owner)) {
            Msg.send(p, "&cTylko właściciel może ustawić zastępcę.");
            return;
        }
        if (args.length < 2) {
            Msg.send(p, "&cUżycie: &f/klan zastępca <nick>");
            return;
        }
        PlayerData target = data.playerByName(args[1]);
        if (target == null || data.clanOf(target.uuid) != clan) {
            Msg.send(p, "&cTen gracz nie jest w Twoim klanie.");
            return;
        }
        if (target.uuid.equals(clan.owner)) {
            Msg.send(p, "&cWłaściciel nie może być zastępcą.");
            return;
        }

        UUID old = clan.deputy;
        clan.deputy = target.uuid;
        if (old != null && !old.equals(target.uuid)) {
            notifyClan(clan, "&b" + nameOf(old) + " &7przestał być zastępcą (może być tylko jeden).");
        }
        notifyClan(clan, "&b" + target.name + " &7jest teraz zastępcą klanu!");
    }

    private void delete(Player p) {
        Clan clan = data.clanOf(p.getUniqueId());
        if (clan == null) {
            Msg.send(p, "&cNie masz klanu.");
            return;
        }
        if (!p.getUniqueId().equals(clan.owner)) {
            Msg.send(p, "&cTylko właściciel może usunąć klan.");
            return;
        }

        long now = System.currentTimeMillis();
        Long asked = deleteConfirm.get(p.getUniqueId());
        if (asked == null || now - asked > 10_000L) {
            deleteConfirm.put(p.getUniqueId(), now);
            Msg.send(p, "&c&lUWAGA! &7To usunie cały klan. Wpisz &f/klan usuń &7jeszcze raz w ciągu 10 sekund, aby potwierdzić.");
            return;
        }
        deleteConfirm.remove(p.getUniqueId());

        List<UUID> members = new ArrayList<>(clan.members);
        notifyClan(clan, "&cKlan &f[" + clan.tag + "] " + clan.name + " &czostał usunięty przez właściciela.");
        data.deleteClan(clan);
        for (UUID id : members) {
            Player online = Bukkit.getPlayer(id);
            if (online != null) plugin.boards().update(online);
        }
    }

    private void pvp(Player p) {
        Clan clan = data.clanOf(p.getUniqueId());
        if (clan == null) {
            Msg.send(p, "&cNie masz klanu.");
            return;
        }
        if (!isLeader(clan, p.getUniqueId())) {
            Msg.send(p, "&cTylko właściciel lub zastępca może zmienić PvP.");
            return;
        }
        clan.pvp = !clan.pvp;
        notifyClan(clan, "&7PvP w klanie zostało " + (clan.pvp ? "&aWŁĄCZONE" : "&cWYŁĄCZONE") + " &7przez &f" + p.getName() + "&7.");
    }

    private void leave(Player p) {
        Clan clan = data.clanOf(p.getUniqueId());
        if (clan == null) {
            Msg.send(p, "&cNie masz klanu.");
            return;
        }
        if (p.getUniqueId().equals(clan.owner)) {
            Msg.send(p, "&cWłaściciel nie może opuścić klanu. Użyj &f/klan usuń&c.");
            return;
        }
        data.removeMember(clan, p.getUniqueId());
        Msg.send(p, "&7Opuściłeś klan &a[" + clan.tag + "] " + clan.name + "&7.");
        notifyClan(clan, "&c" + p.getName() + " &7opuścił klan.");
        plugin.boards().update(p);
    }

    private void kick(Player p, String[] args) {
        Clan clan = data.clanOf(p.getUniqueId());
        if (clan == null) {
            Msg.send(p, "&cNie masz klanu.");
            return;
        }
        if (!isLeader(clan, p.getUniqueId())) {
            Msg.send(p, "&cTylko właściciel lub zastępca może wyrzucać graczy.");
            return;
        }
        if (args.length < 2) {
            Msg.send(p, "&cUżycie: &f/klan wyrzuć <nick>");
            return;
        }
        PlayerData target = data.playerByName(args[1]);
        if (target == null || data.clanOf(target.uuid) != clan) {
            Msg.send(p, "&cTen gracz nie jest w Twoim klanie.");
            return;
        }
        if (target.uuid.equals(clan.owner)) {
            Msg.send(p, "&cNie możesz wyrzucić właściciela.");
            return;
        }
        if (target.uuid.equals(p.getUniqueId())) {
            Msg.send(p, "&cNie możesz wyrzucić siebie. Użyj &f/klan opuść&c.");
            return;
        }
        if (target.uuid.equals(clan.deputy) && !p.getUniqueId().equals(clan.owner)) {
            Msg.send(p, "&cZastępcę może wyrzucić tylko właściciel.");
            return;
        }

        data.removeMember(clan, target.uuid);
        notifyClan(clan, "&c" + target.name + " &7został wyrzucony z klanu przez &f" + p.getName() + "&7.");
        Player online = Bukkit.getPlayer(target.uuid);
        if (online != null) {
            Msg.send(online, "&cZostałeś wyrzucony z klanu &f[" + clan.tag + "] " + clan.name + "&c.");
            plugin.boards().update(online);
        }
    }

    // ---------------------------------------------------------------- pomocnicze

    private boolean isLeader(Clan clan, UUID id) {
        return id.equals(clan.owner) || id.equals(clan.deputy);
    }

    private String nameOf(UUID id) {
        PlayerData d = data.playerOrNull(id);
        return d == null ? "?" : d.name;
    }

    private void notifyClan(Clan clan, String message) {
        for (UUID id : clan.members) {
            Player online = Bukkit.getPlayer(id);
            if (online != null) Msg.send(online, message);
        }
    }

    private void refresh(Clan clan) {
        for (UUID id : clan.members) {
            Player online = Bukkit.getPlayer(id);
            if (online != null) plugin.boards().update(online);
        }
    }

    // ---------------------------------------------------------------- tab-complete

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (!(sender instanceof Player p)) return out;

        if (args.length == 1) {
            StringUtil.copyPartialMatches(args[0], SUBCOMMANDS, out);
            return out;
        }
        if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            Clan clan = data.clanOf(p.getUniqueId());
            List<String> options = new ArrayList<>();
            switch (sub) {
                case "zaproś", "zapros" -> {
                    for (Player online : Bukkit.getOnlinePlayers()) {
                        if (data.clanOf(online.getUniqueId()) == null) options.add(online.getName());
                    }
                }
                case "wyrzuć", "wyrzuc", "zastępca", "zastepca" -> {
                    if (clan != null) {
                        for (UUID id : clan.members) options.add(nameOf(id));
                    }
                }
                case "info", "dołącz", "dolacz" -> {
                    for (Clan c : data.clans()) options.add(c.tag);
                }
                default -> {
                }
            }
            StringUtil.copyPartialMatches(args[1], options, out);
        }
        return out;
    }
}
