package pl.kiwihub.szafka;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Parrot;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

public class KiwiHubSzafka extends JavaPlugin implements Listener, TabExecutor {

    // ====================== USTAWIENIA ======================
    static final long DAY = 86_400_000L;
    static final int COSTUME_PRICE = 1000;          // $ za dzień kostiumu
    static final int PET_PRICE = 500;               // $ za dzień peta
    static final int REROLL_BASE = 200;             // pierwszy rolling papugi, potem x2
    static final int PANEL_DAYS = 30;               // na ile dni daje kliknięcie w panelu OP
    static final double SPAWN_CHANCE = 0.05;        // szansa na papugę przy każdej próbie (na gracza)
    static final double GOLDEN_CHANCE = 0.01;       // szansa, że papuga jest złota
    static final int SPAWN_INTERVAL_SEC = 30;       // co ile sekund próba respawnu
    static final int MAX_WILD_PARROTS = 20;         // limit papug na mapie
    static final int WILD_LIFETIME_SEC = 300;       // po ilu sekundach papuga znika
    static final String PREFIX = "&8[&6Szafka&8] &7";

    // ---------- Efekty kostiumów ----------
    static class Fx {
        double defense, fall, dmg, waterDmg, steal, lifesteal;
        int hearts, haste, speed;
        boolean doubleHeartSteal, negImmune, doubleJump, totem, dolphin, snow, melody, grinch, mirror;
        String mark;

        Fx defense(double v) { defense = v; return this; }
        Fx fall(double v) { fall = v; return this; }
        Fx dmg(double v) { dmg = v; return this; }
        Fx waterDmg(double v) { waterDmg = v; return this; }
        Fx steal(double v) { steal = v; return this; }
        Fx lifesteal(double v) { lifesteal = v; return this; }
        Fx hearts(int v) { hearts = v; return this; }
        Fx haste(int v) { haste = v; return this; }
        Fx speed(int v) { speed = v; return this; }
        Fx doubleHeartSteal() { doubleHeartSteal = true; return this; }
        Fx negImmune() { negImmune = true; return this; }
        Fx doubleJump() { doubleJump = true; return this; }
        Fx totem() { totem = true; return this; }
        Fx dolphin() { dolphin = true; return this; }
        Fx snow() { snow = true; return this; }
        Fx melody() { melody = true; return this; }
        Fx grinch() { grinch = true; return this; }
        Fx mirror() { mirror = true; return this; }
        Fx mark(String v) { mark = v; return this; }
    }

    static class Cos {
        final String id, name, title;
        final Material icon;
        final List<String> lore;
        final int color;
        final Fx fx;

        Cos(String id, String name, Material icon) {
            this(id, name, icon, null, List.of(), -1, null);
        }

        Cos(String id, String name, Material icon, String title, List<String> lore, int color, Fx fx) {
            this.id = id;
            this.name = name;
            this.icon = icon;
            this.title = title;
            this.lore = lore;
            this.color = color;
            this.fx = fx;
        }

        String id() { return id; }
        String name() { return name; }
        Material icon() { return icon; }
    }

    private static String b(String s) {
        return " &8» &7" + s;
    }

    private static List<String> costumeLore(String e1, String e2, String... bonuses) {
        List<String> l = new ArrayList<>();
        l.add("&8Unikatowa wersja!");
        l.add(e1);
        l.add(e2);
        l.add("");
        l.add("&7Dzięki temu przedmiotowi otrzymasz &funikatowy &7wygląd oraz &fepickie &7bonusy");
        l.add("");
        l.add("&7Lista bonusów:");
        l.addAll(Arrays.asList(bonuses));
        l.add("");
        l.add("&7Koszt przedłużenia: &c" + COSTUME_PRICE + "$ za dzień");
        return l;
    }

    private static Cos costume(String id, String nameColor, String shortName, int rgb, Fx fx, List<String> lore) {
        return new Cos(id, "Kostium " + shortName, Material.LEATHER_CHESTPLATE, "&7Kostium " + nameColor + shortName, lore, rgb, fx);
    }

    static final String EV = "&7Został on wydany w trakcie ";

    // Kostiumy - kolejność jak na liście na serwerze
    static final List<Cos> COSTUMES = List.of(
            costume("walentynkowy", "&d", "walentynkowy", 0xD9669A,
                    new Fx().defense(0.05).fall(1.0).dmg(0.12).hearts(5),
                    costumeLore("&7Został on wydany jako pierwszy w historii serwerów", "&7w dniu &aWalentynek (2026)&7, aby uczcić miłość!",
                            b("&b+5% &7obrony"), b("&e100% &7odporności od upadku"), b("&c12% &7dodatkowych obrażeń"), b("&4+5 &7serc"))),
            costume("przeciwzakazeniowy", "&a", "przeciwzakażeniowy", 0xD8A31C,
                    new Fx().defense(0.10).negImmune().mark("infect").hearts(3),
                    costumeLore(EV + "&funikatowego", "&7wydarzenia &f21 marca 2025 roku &7(&2ZARAZA&7)",
                            b("&b+10% &7obrony"), b("Odporność na &cnegatywne efekty"), b("Po kliknięciu &azarażasz &7przeciwnika,"),
                            "&7zadając mu większe &cobrażenia", b("&4+3 &7serc"))),
            costume("krolik", "&f", "zabójczego królika", 0xF2F2F2,
                    new Fx().fall(1.0).haste(2).doubleJump().totem(),
                    costumeLore(EV + "&fwydarzenia", "&fwielkanocnego 2026&7.",
                            b("&e100% &7odporności od upadku"), b("Stały efekt &eszybkiego kopania 2"),
                            b("Możliwość &bpodwójnego skoku &7co &315 sekund"), b("Po pęknięciu &etotemu &7otrzymasz &csiłę 2"))),
            costume("urwis", "&f", "małego urwisa", 0xE9E22A,
                    new Fx().steal(0.03).fall(0.5).speed(2).dmg(0.10),
                    costumeLore(EV + "&fwydarzenia", "&fz okazji dnia dziecka 2026&7.",
                            b("Po zabiciu gracza kradniesz mu &e3% &7majątku"), b("&e50% &7odporności od upadku"),
                            b("Stały efekt &bszybkości biegania 2"), b("&c10% &7dodatkowych obrażeń"))),
            costume("pirat", "&6", "pirata", 0x4A2F2C,
                    new Fx().steal(0.03).defense(-0.05).doubleHeartSteal().dmg(0.13),
                    costumeLore(EV + "&fwydarzenia", "&fpirackiego 2026&7.",
                            b("Po zabiciu gracza kradniesz mu &e3% &7majątku"), b("&3-5% &7obrony"),
                            b("Podwójna &ckradzież serc &7po zabiciu gracza"), b("&c13% &7dodatkowych obrażeń"))),
            costume("nurek", "&b", "nurka głębinowego", 0x1F7A1F,
                    new Fx().waterDmg(0.30).dolphin().speed(2).hearts(4),
                    costumeLore(EV + "&fWydarzenia", "&fWakacyjnego 2026&7.",
                            b("&3+30% &7obrażeń w wodzie"), b("Po wejściu do wody otrzymujesz"), "&7co jakiś czas &bgracje delfina",
                            b("Stały efekt &bszybkości biegania 2"), b("&4+4 &7serc"))),
            costume("prezydent", "&d", "prezydenta", 0x161616,
                    new Fx().mark("mark").negImmune().dmg(0.05).hearts(3),
                    costumeLore(EV + "&funikatowego", "&7wydarzenia &fwyborów prezydenckich 2026&7.",
                            b("Po kliknięciu &3oznaczasz &7przeciwnika,"), "&7zadając mu większe &cobrażenia",
                            b("Odporność na &cnegatywne efekty"), b("&c5% &7dodatkowych obrażeń"), b("&4+3 &7serc"))),
            costume("wampir", "&c", "wampira", 0xD98B7C,
                    new Fx().steal(0.02).dmg(0.10).hearts(4).lifesteal(0.07),
                    costumeLore(EV + "&fwydarzenia", "&fhalloween 2026&7.",
                            b("Po zabiciu gracza kradniesz mu &e2% &7majątku"), b("&c10% &7dodatkowych obrażeń"), b("&4+4 &7serc"),
                            b("&cPocałunek wampira &7leczy gracza za &e7%"), "&ezadanych obrażeń&7!")),
            costume("mikolaj", "&c", "mikołaja", 0xC0302A,
                    new Fx().defense(0.05).dmg(0.08).snow().melody().hearts(6),
                    costumeLore(EV + "&fwydarzenia", "&fmikołajkowego 2026&7.",
                            b("&b+5% &7obrony"), b("&c8% &7dodatkowych obrażeń"), b("Podczas chodzenia zostawiasz za sobą &fśnieg&7,"),
                            "&7który &bspowalnia &7przeciwników", b("Podwójny &fshift &7gra &cświąteczną melodię"),
                            "&7dzwonków, którą słyszą gracze obok", b("&4+6 &7serc"))),
            costume("grinch", "&a", "grincha", 0x5BA616,
                    new Fx().steal(0.03).dmg(0.10).grinch().hearts(3),
                    costumeLore(EV + "&fwydarzenia", "&fświątecznego 2025&7.",
                            b("Po zabiciu gracza kradniesz mu &e3% &7majątku"), b("&c10% &7dodatkowych obrażeń"),
                            b("&aWybuch Grincha &8(&73x shift&8)&7, który blokuje"), "&7nakładanie &cstałych eventówek &7na Ciebie przez &f10s&7!",
                            b("&4+3 &7serc"))),
            costume("mim", "&5", "mima", 0x141414,
                    new Fx().mirror().dmg(0.11).hearts(4),
                    costumeLore(EV + "&funikatowego", "&7wydarzenia &fszkolnego 2026&7.",
                            b("&cLustro bólu&7, które przenosi obrażenia"), "&7otrzymane na &ewroga &8(3x shift)",
                            b("&c11% &7dodatkowych obrażeń"), b("&4+4 &7serc"))));

    // Pety (maks. 18). Latają obok gracza.
    static final List<Cos> PETS = List.of(
            new Cos("slime", "Slime", Material.SLIME_BALL),
            new Cos("pszczola", "Pszczoła", Material.HONEYCOMB),
            new Cos("wilk", "Wilk", Material.BONE),
            new Cos("kot", "Kot", Material.COD),
            new Cos("smoczek", "Mały smok", Material.DRAGON_EGG),
            new Cos("ghast", "Ghast", Material.GHAST_TEAR),
            new Cos("lis", "Lis", Material.SWEET_BERRIES),
            new Cos("diament", "Diament", Material.DIAMOND),
            new Cos("gwiazda", "Gwiazdka", Material.NETHER_STAR),
            new Cos("serce", "Serduszko", Material.RED_DYE));

    static final String[] POSITIVE = {"speed", "haste", "strength", "jump_boost", "regeneration",
            "resistance", "fire_resistance", "night_vision", "absorption", "water_breathing"};
    static final String[] NEGATIVE = {"slowness", "weakness", "mining_fatigue", "hunger"};
    static final Map<String, String> EFFECT_NAMES = new LinkedHashMap<>();
    static final List<String> ALL_EFFECTS = new ArrayList<>();

    static {
        EFFECT_NAMES.put("speed", "Szybkość");
        EFFECT_NAMES.put("haste", "Pośpiech");
        EFFECT_NAMES.put("strength", "Siła");
        EFFECT_NAMES.put("jump_boost", "Skok");
        EFFECT_NAMES.put("regeneration", "Regeneracja");
        EFFECT_NAMES.put("resistance", "Odporność");
        EFFECT_NAMES.put("fire_resistance", "Odporność na ogień");
        EFFECT_NAMES.put("night_vision", "Noktowizor");
        EFFECT_NAMES.put("absorption", "Absorpcja");
        EFFECT_NAMES.put("water_breathing", "Oddychanie pod wodą");
        EFFECT_NAMES.put("slowness", "Spowolnienie");
        EFFECT_NAMES.put("weakness", "Osłabienie");
        EFFECT_NAMES.put("mining_fatigue", "Zmęczenie");
        EFFECT_NAMES.put("hunger", "Głód");
        ALL_EFFECTS.addAll(EFFECT_NAMES.keySet());
    }

    private static final LegacyComponentSerializer L = LegacyComponentSerializer.legacyAmpersand();
    private final Random rnd = new Random();

    // ====================== DANE ======================
    static class PetParrot {
        boolean golden;
        Parrot.Variant variant = Parrot.Variant.RED;
        String[] keys = {"speed", "strength", "regeneration"};
        int[] levels = {1, 1, 1};
        double dmg;
        int rerolls;

        PetParrot copy() {
            PetParrot c = new PetParrot();
            c.golden = golden;
            c.variant = variant;
            c.keys = keys.clone();
            c.levels = levels.clone();
            c.dmg = dmg;
            c.rerolls = rerolls;
            return c;
        }
    }

    static class PlayerData {
        Map<String, Long> costumes = new HashMap<>();
        Map<String, Long> pets = new HashMap<>();
        String costume, pet;
        boolean petHidden;
        PetParrot parrot;
    }

    static class Live {
        ItemDisplay pet;
        String costumeId, petId;
        Parrot parrot;
        boolean parrotGolden;

        void removeAll() {
            for (Entity e : new Entity[]{pet, parrot}) if (e != null && e.isValid()) e.remove();
            pet = null;
            parrot = null;
        }
    }

    static class Menu implements InventoryHolder {
        Inventory inv;
        final Map<Integer, Consumer<InventoryClickEvent>> actions = new HashMap<>();

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private final Map<UUID, PlayerData> data = new HashMap<>();
    private final Map<UUID, Live> live = new HashMap<>();
    private final Map<UUID, Long> wild = new HashMap<>();   // papugi na mapie -> czas zniknięcia
    private NamespacedKey followKey, wildKey;
    private File file;
    private boolean dirty;
    private int ticks;

    // Vault (refleksja)
    private Object eco;
    private Method ecoHas, ecoWithdraw, ecoBalance, ecoDeposit;

    // ---- stan umiejętności kostiumów ----
    static class Trail {
        final Location loc;
        final long until;

        Trail(Location loc, long until) {
            this.loc = loc;
            this.until = until;
        }
    }

    static class Mark {
        final long until;
        final String type;

        Mark(long until, String type) {
            this.until = until;
            this.type = type;
        }
    }

    static final double MARK_BONUS = 0.25;          // +25% obrażeń od oznaczonego/zarażonego gracza
    static final int MARK_SECONDS = 8;
    static final int TOTEM_STRENGTH_SECONDS = 15;
    static final int MARK_COOLDOWN_SEC = 150;       // prezydent i przeciwzakażeniowy
    static final int MIRROR_SECONDS = 10;           // Lustro bólu (mim): czas działania
    static final int MIRROR_COOLDOWN_SEC = 150;     // Lustro bólu (mim): cooldown
    static final int MELODY_COOLDOWN_SEC = 15;      // Mikołaj: melodia
    static final int GRINCH_COOLDOWN_SEC = 40;      // Grinch: wybuch
    static final int GRINCH_SECONDS = 10;           // Grinch: czas blokady eventówek
    static final int DJ_COOLDOWN_SEC = 15;          // Królik: podwójny skok
    static final Set<String> NEG_KEYS = Set.of("slowness", "mining_fatigue", "nausea", "blindness", "hunger",
            "weakness", "poison", "wither", "levitation", "darkness", "unluck");

    private final Map<String, Long> cds = new HashMap<>();
    private final Map<UUID, Mark> marks = new HashMap<>();
    private final Map<UUID, Long> mirrorUntil = new HashMap<>();
    private final Map<UUID, Long> grinchUntil = new HashMap<>();
    private final Map<UUID, Long> dolphinNext = new HashMap<>();
    private final Map<UUID, Integer> sneakCount = new HashMap<>();
    private final Map<UUID, Long> sneakLast = new HashMap<>();
    private final Map<UUID, List<Trail>> trails = new HashMap<>();
    private final Set<UUID> djFlag = new HashSet<>();
    private final Map<UUID, BossBar> bars = new HashMap<>();
    private NamespacedKey heartsModKey;
    private boolean reflecting;     // zabezpieczenie przed pętlą przy odbijaniu obrażeń
    private boolean bypassImmunity; // efekty papugi omijają odporność kostiumu

    // ====================== START / STOP ======================
    @Override
    public void onEnable() {
        followKey = new NamespacedKey(this, "follower");
        wildKey = new NamespacedKey(this, "wild_parrot");
        heartsModKey = new NamespacedKey(this, "costume_hearts");
        file = new File(getDataFolder(), "dane.yml");
        load();
        getServer().getPluginManager().registerEvents(this, this);
        for (String c : new String[]{"szafka", "kostium", "pet", "papuga"}) {
            getCommand(c).setExecutor(this);
            getCommand(c).setTabCompleter(this);
        }
        getServer().getScheduler().runTaskTimer(this, this::tick, 1L, 1L);
    }

    @Override
    public void onDisable() {
        for (Player p : getServer().getOnlinePlayers()) {
            removeBar(p);
            syncCostumeHearts(p, 0);
            if (djFlag.remove(p.getUniqueId())) p.setAllowFlight(false);
        }
        for (Live l : live.values()) l.removeAll();
        live.clear();
        for (UUID id : wild.keySet()) {
            Entity e = Bukkit.getEntity(id);
            if (e != null) e.remove();
        }
        wild.clear();
        save();
    }

    private PlayerData data(UUID id) {
        return data.computeIfAbsent(id, k -> new PlayerData());
    }

    // ====================== ZAPIS / ODCZYT ======================
    private void load() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = y.getConfigurationSection("gracze");
        if (root == null) return;
        for (String key : root.getKeys(false)) {
            try {
                UUID id = UUID.fromString(key);
                ConfigurationSection s = root.getConfigurationSection(key);
                PlayerData d = new PlayerData();
                ConfigurationSection c = s.getConfigurationSection("kostiumy");
                if (c != null) for (String k : c.getKeys(false)) d.costumes.put(k, c.getLong(k));
                ConfigurationSection p = s.getConfigurationSection("pety");
                if (p != null) for (String k : p.getKeys(false)) d.pets.put(k, p.getLong(k));
                d.costume = s.getString("kostium");
                d.pet = s.getString("pet");
                d.petHidden = s.getBoolean("pet-ukryty");
                ConfigurationSection pr = s.getConfigurationSection("papuga");
                if (pr != null) {
                    PetParrot pp = new PetParrot();
                    pp.golden = pr.getBoolean("zlota");
                    pp.variant = Parrot.Variant.valueOf(pr.getString("wariant", "RED"));
                    List<String> keys = pr.getStringList("efekty");
                    List<Integer> lv = pr.getIntegerList("poziomy");
                    for (int i = 0; i < 3 && i < keys.size() && i < lv.size(); i++) {
                        pp.keys[i] = keys.get(i);
                        pp.levels[i] = Math.max(1, Math.min(2, lv.get(i)));
                    }
                    pp.dmg = Math.max(0, Math.min(3.0, pr.getDouble("dmg")));
                    pp.rerolls = pr.getInt("rolle");
                    d.parrot = pp;
                }
                data.put(id, d);
            } catch (Exception e) {
                getLogger().warning("Nie udało się wczytać gracza " + key + ": " + e.getMessage());
            }
        }
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<UUID, PlayerData> en : data.entrySet()) {
            String b = "gracze." + en.getKey() + ".";
            PlayerData d = en.getValue();
            for (Map.Entry<String, Long> c : d.costumes.entrySet()) y.set(b + "kostiumy." + c.getKey(), c.getValue());
            for (Map.Entry<String, Long> c : d.pets.entrySet()) y.set(b + "pety." + c.getKey(), c.getValue());
            y.set(b + "kostium", d.costume);
            y.set(b + "pet", d.pet);
            y.set(b + "pet-ukryty", d.petHidden);
            if (d.parrot != null) {
                y.set(b + "papuga.zlota", d.parrot.golden);
                y.set(b + "papuga.wariant", d.parrot.variant.name());
                y.set(b + "papuga.efekty", Arrays.asList(d.parrot.keys));
                List<Integer> lv = new ArrayList<>();
                for (int v : d.parrot.levels) lv.add(v);
                y.set(b + "papuga.poziomy", lv);
                y.set(b + "papuga.dmg", d.parrot.dmg);
                y.set(b + "papuga.rolle", d.parrot.rerolls);
            }
        }
        try {
            getDataFolder().mkdirs();
            y.save(file);
            dirty = false;
        } catch (IOException e) {
            getLogger().severe("Nie udało się zapisać dane.yml: " + e.getMessage());
        }
    }

    // ====================== POMOCNICZE ======================
    private void msg(CommandSender s, String text) {
        s.sendMessage(L.deserialize(PREFIX + text));
    }

    private void later(Runnable r) {
        getServer().getScheduler().runTask(this, r);
    }

    private String norm(String s) {
        String n = Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.replace('ł', 'l');
    }

    private Cos find(List<Cos> list, String id) {
        for (Cos c : list) if (c.id().equalsIgnoreCase(id)) return c;
        return null;
    }

    private String labelOf(List<Cos> list, String id) {
        Cos c = id == null ? null : find(list, id);
        return c == null ? "&7Brak" : "&a" + c.name();
    }

    private ItemStack costumeItem(Cos c, boolean withLore) {
        ItemStack it = new ItemStack(Material.LEATHER_CHESTPLATE);
        LeatherArmorMeta m = (LeatherArmorMeta) it.getItemMeta();
        m.setColor(Color.fromRGB(c.color));
        m.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_DYE);
        if (withLore) {
            m.displayName(L.deserialize(c.title).decoration(TextDecoration.ITALIC, false));
        }
        it.setItemMeta(m);
        return it;
    }

    private boolean active(Map<String, Long> map, String id, long now) {
        Long exp = map.get(id);
        return exp != null && exp > now;
    }

    private String timeLeft(long expiry) {
        long ms = expiry - System.currentTimeMillis();
        if (ms <= 0) return "wygasł";
        long d = ms / DAY, h = (ms % DAY) / 3_600_000L, m = (ms % 3_600_000L) / 60_000L;
        return d > 0 ? d + "d " + h + "h" : h + "h " + m + "m";
    }

    private String roman(int level) {
        return level >= 2 ? "II" : "I";
    }

    private String fmt(double v) {
        return String.format(Locale.US, "%.2f", v).replace('.', ',');
    }

    private void removeEntity(Entity e) {
        if (e != null && e.isValid()) e.remove();
    }

    private ItemStack icon(Material m, String name, List<String> lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(L.deserialize(name).decoration(TextDecoration.ITALIC, false));
        List<Component> lines = new ArrayList<>();
        for (String s : lore) lines.add(L.deserialize(s).decoration(TextDecoration.ITALIC, false));
        meta.lore(lines);
        it.setItemMeta(meta);
        return it;
    }

    private ItemStack icon(Material m, String name, String... lore) {
        return icon(m, name, Arrays.asList(lore));
    }

    private ItemStack glow(ItemStack it) {
        ItemMeta meta = it.getItemMeta();
        meta.setEnchantmentGlintOverride(true);
        it.setItemMeta(meta);
        return it;
    }

    private Menu menu(int size, String title) {
        Menu m = new Menu();
        m.inv = Bukkit.createInventory(m, size, L.deserialize(title));
        return m;
    }

    private void fill(Menu m) {
        ItemStack pane = icon(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < m.inv.getSize(); i++) m.inv.setItem(i, pane);
    }

    // ====================== EKONOMIA (Vault) ======================
    @SuppressWarnings("unchecked")
    private void setupEco() {
        if (eco != null || !getServer().getPluginManager().isPluginEnabled("Vault")) return;
        try {
            Class<Object> ec = (Class<Object>) Class.forName("net.milkbowl.vault.economy.Economy");
            RegisteredServiceProvider<Object> rsp = getServer().getServicesManager().getRegistration(ec);
            if (rsp == null) return;
            eco = rsp.getProvider();
            ecoHas = ec.getMethod("has", OfflinePlayer.class, double.class);
            ecoWithdraw = ec.getMethod("withdrawPlayer", OfflinePlayer.class, double.class);
            ecoBalance = ec.getMethod("getBalance", OfflinePlayer.class);
            ecoDeposit = ec.getMethod("depositPlayer", OfflinePlayer.class, double.class);
        } catch (Exception ignored) {
        }
    }

    private boolean charge(Player p, long amount) {
        setupEco();
        if (eco == null) {
            msg(p, "&cBrak pluginu ekonomii (Vault) - nie można pobrać opłaty.");
            return false;
        }
        try {
            boolean has = (boolean) ecoHas.invoke(eco, p, (double) amount);
            if (!has) {
                msg(p, "&cNie masz tyle pieniędzy. Koszt: &f$" + amount + "&c.");
                return false;
            }
            Object r = ecoWithdraw.invoke(eco, p, (double) amount);
            boolean ok = (boolean) r.getClass().getMethod("transactionSuccess").invoke(r);
            if (!ok) msg(p, "&cPłatność nie powiodła się.");
            return ok;
        } catch (Exception e) {
            msg(p, "&cBłąd ekonomii.");
            return false;
        }
    }

    // ====================== PAPUGA - LOSOWANIE ======================
    private String pick(String[] arr) {
        return arr[rnd.nextInt(arr.length)];
    }

    private void rollEffects(PetParrot p) {
        List<String> used = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            String key;
            do {
                boolean positive = p.golden || rnd.nextDouble() < 0.7;
                key = pick(positive ? POSITIVE : NEGATIVE);
            } while (used.contains(key));
            used.add(key);
            p.keys[i] = key;
            p.levels[i] = rnd.nextDouble() < (p.golden ? 0.6 : 0.35) ? 2 : 1;
        }
    }

    private PetParrot rollParrot(boolean golden) {
        PetParrot p = new PetParrot();
        p.golden = golden;
        Parrot.Variant[] vs = Parrot.Variant.values();
        p.variant = vs[rnd.nextInt(vs.length)];
        rollEffects(p);
        // dmg: zwykła 0,00-1,50, złota 1,00-3,00 (co 0,25)
        p.dmg = golden ? 1.0 + rnd.nextInt(9) * 0.25 : rnd.nextInt(7) * 0.25;
        return p;
    }

    private long rerollCost(PetParrot p) {
        return REROLL_BASE * (1L << Math.min(p.rerolls, 30));
    }

    private List<String> parrotLines(PetParrot p) {
        List<String> lines = new ArrayList<>();
        lines.add(p.golden ? "&6Złota papuga &7(zawsze pozytywne efekty)" : "&bZwykła papuga");
        for (int i = 0; i < 3; i++) {
            lines.add("&8- &f" + EFFECT_NAMES.getOrDefault(p.keys[i], p.keys[i]) + " " + roman(p.levels[i]));
        }
        lines.add("&8- &cDodatkowe obrażenia: &f+" + fmt(p.dmg));
        return lines;
    }

    // ====================== GŁÓWNE MENU /szafka ======================
    private void openMain(Player p) {
        PlayerData d = data(p.getUniqueId());
        Menu m = menu(27, "&8Szafka");
        fill(m);
        long now = System.currentTimeMillis();

        // Kostiumy
        String cName = labelOf(COSTUMES, d.costume);
        m.inv.setItem(10, icon(Material.ARMOR_STAND, "&6Kostiumy", "&7Założony: " + cName, "", "&eKliknij, aby zobaczyć kostiumy"));
        m.actions.put(10, e -> later(() -> openWardrobe(p, true)));

        // Pety (główka gracza)
        ItemStack head = icon(Material.PLAYER_HEAD, "&6Pety", "&7Założony: " + labelOf(PETS, d.pet),
                "", "&eKliknij, aby zobaczyć pety");
        SkullMeta sm = (SkullMeta) head.getItemMeta();
        sm.setOwningPlayer(p);
        head.setItemMeta(sm);
        m.inv.setItem(12, head);
        m.actions.put(12, e -> later(() -> openWardrobe(p, false)));

        // Papuga + zielony barwnik (rolowanie)
        if (d.parrot == null) {
            m.inv.setItem(14, icon(Material.PARROT_SPAWN_EGG, "&6Papuga", "&7Nie masz papugi.",
                    "&7Znajdź świecącą papugę na mapie", "&7i kliknij ją prawym przyciskiem myszy."));
        } else {
            List<String> lore = new ArrayList<>(parrotLines(d.parrot));
            ItemStack egg = icon(Material.PARROT_SPAWN_EGG, "&6Papuga", lore);
            m.inv.setItem(14, d.parrot.golden ? glow(egg) : egg);
            long cost = rerollCost(d.parrot);
            m.inv.setItem(23, icon(Material.LIME_DYE, "&aRolluj efekty", "&7Koszt: &f$" + cost, "&7Każdy kolejny rolling kosztuje x2"));
            m.actions.put(23, e -> {
                if (d.parrot == null) return;
                long c = rerollCost(d.parrot);
                if (!charge(p, c)) return;
                rollEffects(d.parrot);
                d.parrot.rerolls++;
                dirty = true;
                msg(p, "&aWylosowano nowe efekty papugi.");
                later(() -> openMain(p));
            });
        }

        // Widoczność peta dla innych graczy
        m.inv.setItem(16, icon(d.petHidden ? Material.ENDER_PEARL : Material.ENDER_EYE, "&6Widoczność peta",
                "&7Inni gracze widzą Twojego peta: " + (d.petHidden ? "&cnie" : "&atak"), "", "&eKliknij, aby zmienić"));
        m.actions.put(16, e -> {
            d.petHidden = !d.petHidden;
            dirty = true;
            Live l = live.get(p.getUniqueId());
            if (l != null && l.pet != null) applyHidden(p, l.pet);
            later(() -> openMain(p));
        });
        p.openInventory(m.inv);
    }

    // ====================== KOSTIUMY / PETY - LISTA ======================
    private int wardrobeSlot(int i, boolean costumes) {
        if (costumes) return i < 7 ? 1 + i : 10 + (i - 7);   // układ jak na liście kostiumów
        return (i / 9) * 18 + (i % 9);
    }

    private ItemStack cosItem(Cos c, boolean costumes, List<String> extra, boolean glowing, boolean has) {
        ItemStack it;
        if (costumes) {
            it = costumeItem(c, true);
            ItemMeta meta = it.getItemMeta();
            List<Component> lines = new ArrayList<>();
            for (String s : c.lore) lines.add(L.deserialize(s).decoration(TextDecoration.ITALIC, false));
            for (String s : extra) lines.add(L.deserialize(s).decoration(TextDecoration.ITALIC, false));
            meta.lore(lines);
            it.setItemMeta(meta);
        } else {
            it = icon(c.icon(), (has ? "&a" : "&7") + c.name(), extra);
        }
        return glowing ? glow(it) : it;
    }

    private void openWardrobe(Player p, boolean costumes) {
        PlayerData d = data(p.getUniqueId());
        List<Cos> list = costumes ? COSTUMES : PETS;
        Map<String, Long> owned = costumes ? d.costumes : d.pets;
        int price = costumes ? COSTUME_PRICE : PET_PRICE;
        Menu m = menu(54, costumes ? "&8Lista kostiumów" : "&8Lista petów");
        long now = System.currentTimeMillis();
        String equipped = costumes ? d.costume : d.pet;

        for (int i = 0; i < list.size() && i < 18; i++) {
            Cos c = list.get(i);
            int slot = wardrobeSlot(i, costumes);
            int dyeSlot = costumes ? slot + 18 : slot + 9;
            boolean has = active(owned, c.id(), now);
            boolean isOn = c.id().equals(equipped);
            List<String> extra = new ArrayList<>();
            extra.add("");
            if (owned.containsKey(c.id())) {
                extra.add(has ? "&7Pozostało: &a" + timeLeft(owned.get(c.id())) : "&cWygasło - przedłuż zielonym barwnikiem");
            } else {
                extra.add("&7Nie posiadasz");
            }
            if (has) extra.add(isOn ? "&eKliknij, aby zdjąć" : "&eKliknij, aby założyć");
            m.inv.setItem(slot, cosItem(c, costumes, extra, isOn, has));
            m.actions.put(slot, e -> {
                if (!active(owned, c.id(), System.currentTimeMillis())) {
                    msg(p, "&cNie posiadasz tego " + (costumes ? "kostiumu" : "peta") + " (lub wygasł).");
                    return;
                }
                String cur = costumes ? d.costume : d.pet;
                String next = c.id().equals(cur) ? null : c.id();
                if (costumes) d.costume = next; else d.pet = next;
                dirty = true;
                later(() -> openWardrobe(p, costumes));
            });

            m.inv.setItem(dyeSlot, icon(Material.LIME_DYE, "&aPrzedłuż: " + c.name(),
                    "&7Koszt: &f$" + price + " &7za dzień", "&7Kliknij: +1 dzień", "&7Shift + klik: +7 dni"));
            m.actions.put(dyeSlot, e -> {
                if (!owned.containsKey(c.id())) {
                    msg(p, "&cNie posiadasz tego " + (costumes ? "kostiumu" : "peta") + ".");
                    return;
                }
                int days = e.isShiftClick() ? 7 : 1;
                if (!charge(p, (long) price * days)) return;
                grant(owned, c.id(), days);
                dirty = true;
                msg(p, "&aPrzedłużono &f" + c.name() + " &ao " + days + " dni.");
                later(() -> openWardrobe(p, costumes));
            });
        }
        m.inv.setItem(49, icon(Material.ARROW, "&cWróć"));
        m.actions.put(49, e -> later(() -> openMain(p)));
        p.openInventory(m.inv);
    }

    private void grant(Map<String, Long> map, String id, int days) {
        long base = Math.max(System.currentTimeMillis(), map.getOrDefault(id, 0L));
        map.put(id, base + days * DAY);
    }

    // ====================== PANEL OP ======================
    private void openPanel(Player p, boolean costumes) {
        List<Cos> list = costumes ? COSTUMES : PETS;
        Menu m = menu(54, costumes ? "&8Panel kostiumów (OP)" : "&8Panel petów (OP)");
        fill(m);
        for (int i = 0; i < list.size() && i < 45; i++) {
            Cos c = list.get(i);
            m.inv.setItem(i, cosItem(c, costumes, List.of("", "&7ID: &f" + c.id(), "&eKliknij, aby wziąć na " + PANEL_DAYS + " dni i założyć"), false, true));
            m.actions.put(i, e -> {
                if (!p.isOp()) return;
                PlayerData d = data(p.getUniqueId());
                grant(costumes ? d.costumes : d.pets, c.id(), PANEL_DAYS);
                if (costumes) d.costume = c.id(); else d.pet = c.id();
                dirty = true;
                msg(p, "&aOtrzymałeś &f" + c.name() + " &ana " + PANEL_DAYS + " dni.");
            });
        }
        p.openInventory(m.inv);
    }

    // ====================== EDYTOR PAPUGI (OP) - /papuga gui ======================
    private final Map<UUID, PetParrot> drafts = new HashMap<>();

    private PetParrot draftFor(Player p, boolean fresh) {
        PlayerData d = data(p.getUniqueId());
        PetParrot dr = drafts.get(p.getUniqueId());
        if (dr == null || fresh) {
            if (d.parrot != null) {
                dr = d.parrot.copy();
            } else {
                dr = new PetParrot();
                Parrot.Variant[] vs = Parrot.Variant.values();
                dr.variant = vs[rnd.nextInt(vs.length)];
            }
            drafts.put(p.getUniqueId(), dr);
        }
        return dr;
    }

    private boolean takenByOther(PetParrot dr, int idx, String key) {
        for (int j = 0; j < 3; j++) if (j != idx && dr.keys[j].equals(key)) return true;
        return false;
    }

    private void openParrotEditor(Player p, boolean fresh) {
        PlayerData d = data(p.getUniqueId());
        PetParrot dr = draftFor(p, fresh);
        Menu m = menu(27, "&8Efekty papugi (OP)");
        fill(m);
        int[] slots = {10, 12, 14};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            m.actions.put(slots[i], e -> {
                if (e.isRightClick()) {
                    dr.levels[idx] = dr.levels[idx] >= 2 ? 1 : 2;
                    renderEditor(m, dr);
                } else {
                    later(() -> openEffectPicker(p, idx));
                }
            });
        }
        m.actions.put(16, e -> {
            double v = dr.dmg + (e.isRightClick() ? -0.25 : 0.25);
            dr.dmg = Math.max(0, Math.min(3.0, Math.round(v * 100) / 100.0));
            renderEditor(m, dr);
        });
        m.actions.put(4, e -> {
            dr.golden = !dr.golden;
            if (dr.golden) {
                for (int i = 0; i < 3; i++) {
                    if (Arrays.asList(NEGATIVE).contains(dr.keys[i])) {
                        for (String cand : POSITIVE) {
                            if (!Arrays.asList(dr.keys).contains(cand)) {
                                dr.keys[i] = cand;
                                break;
                            }
                        }
                    }
                }
            }
            renderEditor(m, dr);
        });
        m.actions.put(22, e -> {
            if (!p.isOp()) return;
            PetParrot np = dr.copy();
            if (d.parrot != null) {
                np.variant = d.parrot.variant;
                np.rerolls = d.parrot.rerolls;
            }
            d.parrot = np;
            drafts.remove(p.getUniqueId());
            dirty = true;
            msg(p, "&aUstawiono papugę: efekty i obrażenia zapisane.");
            p.closeInventory();
        });
        renderEditor(m, dr);
        p.openInventory(m.inv);
    }

    private void openEffectPicker(Player p, int idx) {
        PetParrot dr = draftFor(p, false);
        List<String> pool = dr.golden ? Arrays.asList(POSITIVE) : ALL_EFFECTS;
        Menu m = menu(27, "&8Wybierz efekt " + (idx + 1));
        fill(m);
        for (int i = 0; i < pool.size() && i < 14; i++) {
            final String key = pool.get(i);
            boolean negative = Arrays.asList(NEGATIVE).contains(key);
            boolean selected = dr.keys[idx].equals(key);
            final boolean taken = takenByOther(dr, idx, key);
            ItemStack it = icon(Material.POTION, (negative ? "&c" : "&a") + EFFECT_NAMES.getOrDefault(key, key),
                    negative ? "&7Efekt negatywny" : "&7Efekt pozytywny", "",
                    taken ? "&8Użyty w innym slocie" : "&eKliknij, aby wybrać");
            m.inv.setItem(9 + i, selected ? glow(it) : it);
            m.actions.put(9 + i, e -> {
                if (taken) {
                    msg(p, "&cTen efekt jest już użyty w innym slocie.");
                    return;
                }
                dr.keys[idx] = key;
                later(() -> openParrotEditor(p, false));
            });
        }
        m.inv.setItem(26, icon(Material.ARROW, "&cWróć"));
        m.actions.put(26, e -> later(() -> openParrotEditor(p, false)));
        p.openInventory(m.inv);
    }

    private void renderEditor(Menu m, PetParrot dr) {
        int[] slots = {10, 12, 14};
        for (int i = 0; i < 3; i++) {
            m.inv.setItem(slots[i], icon(Material.POTION, "&dEfekt " + (i + 1) + ": &f" + EFFECT_NAMES.getOrDefault(dr.keys[i], dr.keys[i]) + " " + roman(dr.levels[i]),
                    "&7Lewy klik: wybierz efekt z listy", "&7Prawy klik: poziom (1-2)"));
        }
        m.inv.setItem(16, icon(Material.IRON_SWORD, "&cDodatkowe obrażenia: &f+" + fmt(dr.dmg),
                "&7Lewy klik: +0,25", "&7Prawy klik: -0,25", "&7Maksimum: 3,00"));
        m.inv.setItem(4, icon(dr.golden ? Material.GOLD_INGOT : Material.IRON_INGOT, dr.golden ? "&6Złota papuga" : "&bZwykła papuga",
                "&7Kliknij, aby zmienić", "&7Złota ma tylko pozytywne efekty"));
        m.inv.setItem(22, icon(Material.EMERALD, "&aZatwierdź", "&7Ustawia Twoją papugę"));
    }

    // ====================== KOMENDY ======================
    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        String name = cmd.getName().toLowerCase(Locale.ROOT);
        if (name.equals("szafka")) {
            if (!(sender instanceof Player p)) {
                sender.sendMessage("Tylko dla graczy.");
                return true;
            }
            openMain(p);
            return true;
        }
        if (!sender.isOp()) {
            msg(sender, "&cTa komenda jest tylko dla operatorów serwera.");
            return true;
        }
        String sub = args.length > 0 ? norm(args[0]) : "";
        switch (name) {
            case "kostium", "pet" -> {
                boolean costumes = name.equals("kostium");
                if (sub.equals("panel") && sender instanceof Player p) {
                    openPanel(p, costumes);
                } else if (sub.equals("daj") && args.length >= 2 && sender instanceof Player p) {
                    String days = args.length >= 3 ? args[2] : String.valueOf(PANEL_DAYS);
                    giveCmd(sender, costumes, new String[]{"dac", p.getName(), args[1], days});
                } else if (sub.equals("dac") && args.length >= 3) {
                    giveCmd(sender, costumes, args);
                } else {
                    msg(sender, "&cUżycie: /" + name + " panel  |  /" + name + " daj <id> <dni>  |  /" + name + " dać <nick> <id> [dni]");
                }
            }
            case "papuga" -> {
                if ((sub.equals("gui") || sub.equals("efekty")) && sender instanceof Player p) openParrotEditor(p, true);
                else msg(sender, "&cUżycie: /papuga gui");
            }
            default -> {
            }
        }
        return true;
    }

    private void giveCmd(CommandSender sender, boolean costumes, String[] args) {
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            msg(sender, "&cGracz musi być online.");
            return;
        }
        Cos c = find(costumes ? COSTUMES : PETS, args[2]);
        if (c == null) {
            msg(sender, "&cNie ma takiego ID.");
            return;
        }
        int days = PANEL_DAYS;
        if (args.length >= 4) {
            try {
                days = Math.max(1, Integer.parseInt(args[3]));
            } catch (NumberFormatException ex) {
                msg(sender, "&cLiczba dni musi być liczbą.");
                return;
            }
        }
        PlayerData d = data(target.getUniqueId());
        grant(costumes ? d.costumes : d.pets, c.id(), days);
        dirty = true;
        msg(sender, "&aDano &f" + c.name() + " &agraczowi " + target.getName() + " na " + days + " dni.");
        msg(target, "&aOtrzymałeś &f" + c.name() + " &ana " + days + " dni. Załóż w &e/szafka&a.");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (!sender.isOp()) return out;
        String name = cmd.getName().toLowerCase(Locale.ROOT);
        boolean cosCmd = name.equals("kostium") || name.equals("pet");
        String sub = args.length > 0 ? norm(args[0]) : "";
        if (args.length == 1) {
            if (name.equals("papuga")) {
                out.add("gui");
                out.add("efekty");
            } else if (cosCmd) {
                out.add("panel");
                out.add("daj");
                out.add("dać");
            }
        } else if (cosCmd && sub.equals("daj")) {
            if (args.length == 2) for (Cos c : name.equals("kostium") ? COSTUMES : PETS) out.add(c.id());
            else if (args.length == 3) out.addAll(List.of("1", "7", "30"));
        } else if (cosCmd && sub.equals("dac")) {
            if (args.length == 2) for (Player pl : Bukkit.getOnlinePlayers()) out.add(pl.getName());
            else if (args.length == 3) for (Cos c : name.equals("kostium") ? COSTUMES : PETS) out.add(c.id());
        }
        String last = args[args.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(x -> !x.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }

    // ====================== GUI - ZDARZENIA ======================
    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Menu m)) return;
        e.setCancelled(true);
        if (e.getClickedInventory() != e.getView().getTopInventory()) return;
        Consumer<InventoryClickEvent> a = m.actions.get(e.getSlot());
        if (a != null) a.accept(e);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Menu) e.setCancelled(true);
    }

    // ====================== GŁÓWNA PĘTLA (co tick) ======================
    private void tick() {
        ticks++;
        boolean second = ticks % 20 == 0;
        long now = System.currentTimeMillis();
        for (Player p : getServer().getOnlinePlayers()) {
            if (p.isDead()) continue;
            PlayerData d = data(p.getUniqueId());
            Live l = live.computeIfAbsent(p.getUniqueId(), k -> new Live());
            if (second) {
                if (d.costume != null && !active(d.costumes, d.costume, now)) {
                    d.costume = null;
                    dirty = true;
                    msg(p, "&cTwój kostium wygasł. Przedłuż go w &e/szafka&c.");
                }
                if (d.pet != null && !active(d.pets, d.pet, now)) {
                    d.pet = null;
                    dirty = true;
                    msg(p, "&cTwój pet wygasł. Przedłuż go w &e/szafka&c.");
                }
                if (d.costume != null && find(COSTUMES, d.costume) == null) d.costume = null;
                if (d.pet != null && find(PETS, d.pet) == null) d.pet = null;
                if (d.parrot != null) {
                    bypassImmunity = true;
                    try {
                        for (int i = 0; i < 3; i++) {
                            PotionEffectType t = Registry.POTION_EFFECT_TYPE.get(NamespacedKey.minecraft(d.parrot.keys[i]));
                            if (t != null) p.addPotionEffect(new PotionEffect(t, 60, d.parrot.levels[i] - 1, true, false, true));
                        }
                    } finally {
                        bypassImmunity = false;
                    }
                }
                secondTick(p, fxOf(p), now);
            }
            if (ticks % 5 == 0) {
                Fx fx5 = fxOf(p);
                djCheck(p, fx5);
                tickSnow(p, fx5, now);
                updateBar(p, fx5, now);
            }
            syncCostume(p, d, l);
            syncPet(p, d, l);
            syncParrot(p, d, l);
        }
        if (second) {
            marks.entrySet().removeIf(en -> {
                Player t = Bukkit.getPlayer(en.getKey());
                if (t == null || en.getValue().until < now) return true;
                if (en.getValue().type.equals("infect")) {
                    t.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, t.getLocation().add(0, 1, 0), 10, 0.4, 0.6, 0.4, 0);
                } else {
                    t.getWorld().spawnParticle(Particle.ANGRY_VILLAGER, t.getLocation().add(0, 2.1, 0), 3, 0.3, 0.1, 0.3, 0);
                }
                return false;
            });
            wild.entrySet().removeIf(en -> {
                Entity ent = Bukkit.getEntity(en.getKey());
                if (ent == null || !ent.isValid()) return true;
                if (en.getValue() < now) {
                    ent.remove();
                    return true;
                }
                return false;
            });
            if (dirty && ticks % 100 == 0) save();
        }
        if (ticks % (SPAWN_INTERVAL_SEC * 20) == 0) spawnWild();
    }

    private ItemDisplay spawnDisplay(Location loc, Material mat, ItemDisplay.ItemDisplayTransform tr, float scale, float ty, int tpDuration) {
        return loc.getWorld().spawn(loc, ItemDisplay.class, d -> {
            d.setItemStack(new ItemStack(mat));
            d.setItemDisplayTransform(tr);
            d.setTransformation(new Transformation(new Vector3f(0f, ty, 0f), new AxisAngle4f(),
                    new Vector3f(scale, scale, scale), new AxisAngle4f()));
            d.setPersistent(false);
            d.setInvulnerable(true);
            if (tpDuration > 0) d.setTeleportDuration(tpDuration);
            d.getPersistentDataContainer().set(followKey, PersistentDataType.BYTE, (byte) 1);
        });
    }

    // Kostium = kolorowy skórzany napierśnik pokazywany innym graczom (pakiet ekwipunku, nie zmienia prawdziwego pancerza)
    private void sendChest(Player owner, ItemStack item) {
        for (Player v : owner.getWorld().getPlayers()) {
            if (v.equals(owner) || v.getLocation().distanceSquared(owner.getLocation()) > 4096) continue;
            v.sendEquipmentChange(owner, EquipmentSlot.CHEST, item);
        }
    }

    private void syncCostume(Player p, PlayerData d, Live l) {
        if (d.costume == null) {
            if (l.costumeId != null) {
                ItemStack real = p.getInventory().getChestplate();
                sendChest(p, real == null ? new ItemStack(Material.AIR) : real);
                l.costumeId = null;
            }
            return;
        }
        boolean changed = !d.costume.equals(l.costumeId);
        if (changed || ticks % 10 == 0) {
            Cos c = find(COSTUMES, d.costume);
            if (c == null) {
                d.costume = null;
                return;
            }
            sendChest(p, costumeItem(c, false));
            l.costumeId = d.costume;
        }
    }

    private Location petTarget(Player p) {
        Location loc = p.getLocation();
        double yaw = Math.toRadians(loc.getYaw());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);       // przód
        double rx = -Math.cos(yaw), rz = -Math.sin(yaw);      // prawa strona
        double bob = Math.sin(ticks / 10.0) * 0.12;
        Location t = loc.clone().add(-fx * 1.1 - rx * 0.9, 1.0 + bob, -fz * 1.1 - rz * 0.9);
        t.setYaw(loc.getYaw());
        t.setPitch(0f);
        return t;
    }

    private Location parrotTarget(Player p) {
        Location loc = p.getLocation();
        double yaw = Math.toRadians(loc.getYaw());
        double rx = -Math.cos(yaw), rz = -Math.sin(yaw);
        Location t = loc.clone().add(rx * 0.45, p.isSneaking() ? 1.15 : 1.4, rz * 0.45);
        t.setPitch(0f);
        return t;
    }

    private void syncPet(Player p, PlayerData d, Live l) {
        if (d.pet == null) {
            removeEntity(l.pet);
            l.pet = null;
            l.petId = null;
            return;
        }
        if (l.pet == null || !l.pet.isValid() || !d.pet.equals(l.petId) || !l.pet.getWorld().equals(p.getWorld())) {
            removeEntity(l.pet);
            Cos c = find(PETS, d.pet);
            if (c == null) {
                d.pet = null;
                return;
            }
            l.pet = spawnDisplay(petTarget(p), c.icon(), ItemDisplay.ItemDisplayTransform.GROUND, 0.7f, 0f, 2);
            l.petId = d.pet;
            applyHidden(p, l.pet);
        }
        l.pet.teleport(petTarget(p));
    }

    private void syncParrot(Player p, PlayerData d, Live l) {
        if (d.parrot == null) {
            removeEntity(l.parrot);
            l.parrot = null;
            return;
        }
        if (l.parrot == null || !l.parrot.isValid() || l.parrotGolden != d.parrot.golden || !l.parrot.getWorld().equals(p.getWorld())) {
            removeEntity(l.parrot);
            PetParrot pp = d.parrot;
            l.parrot = p.getWorld().spawn(parrotTarget(p), Parrot.class, e -> {
                e.setVariant(pp.variant);
                e.setAI(false);
                e.setGravity(false);
                e.setInvulnerable(true);
                e.setSilent(true);
                e.setPersistent(false);
                e.setCollidable(false);
                e.setGlowing(pp.golden);
                e.getPersistentDataContainer().set(followKey, PersistentDataType.BYTE, (byte) 1);
            });
            l.parrotGolden = pp.golden;
        }
        l.parrot.teleport(parrotTarget(p));
    }

    // Ukrywanie peta przed innymi graczami
    private void applyHidden(Player owner, ItemDisplay pet) {
        boolean hidden = data(owner.getUniqueId()).petHidden;
        for (Player v : getServer().getOnlinePlayers()) {
            if (v.equals(owner)) continue;
            if (hidden) v.hideEntity(this, pet);
            else v.showEntity(this, pet);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player viewer = e.getPlayer();
        for (Map.Entry<UUID, Live> en : live.entrySet()) {
            PlayerData od = data.get(en.getKey());
            Live l = en.getValue();
            if (od != null && od.petHidden && l.pet != null && l.pet.isValid()) viewer.hideEntity(this, l.pet);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player qp = e.getPlayer();
        bars.remove(qp.getUniqueId());
        syncCostumeHearts(qp, 0);
        if (djFlag.remove(qp.getUniqueId())) qp.setAllowFlight(false);
        trails.remove(qp.getUniqueId());
        drafts.remove(qp.getUniqueId());
        Live l = live.remove(qp.getUniqueId());
        if (l != null) l.removeAll();
        if (dirty) save();
    }

    // ====================== PAPUGI NA MAPIE ======================
    private void spawnWild() {
        for (Player p : getServer().getOnlinePlayers()) {
            if (wild.size() >= MAX_WILD_PARROTS) return;
            if (rnd.nextDouble() >= SPAWN_CHANCE) continue;
            World w = p.getWorld();
            if (w.getEnvironment() != World.Environment.NORMAL) continue;
            double angle = rnd.nextDouble() * Math.PI * 2;
            double dist = 8 + rnd.nextDouble() * 16;
            int x = (int) Math.floor(p.getLocation().getX() + Math.cos(angle) * dist);
            int z = (int) Math.floor(p.getLocation().getZ() + Math.sin(angle) * dist);
            if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
            int y = w.getHighestBlockYAt(x, z);
            if (!w.getBlockAt(x, y, z).getType().isSolid()) continue;
            Location loc = new Location(w, x + 0.5, y + 1, z + 0.5);
            boolean golden = rnd.nextDouble() < GOLDEN_CHANCE;
            Parrot.Variant[] vs = Parrot.Variant.values();
            Parrot par = w.spawn(loc, Parrot.class, e -> {
                e.setVariant(vs[rnd.nextInt(vs.length)]);
                e.setAI(false);
                e.setInvulnerable(true);
                e.setSilent(true);
                e.setPersistent(false);
                e.setGlowing(true);
                if (golden) {
                    e.customName(L.deserialize("&6Złota papuga"));
                    e.setCustomNameVisible(true);
                }
                e.getPersistentDataContainer().set(wildKey, PersistentDataType.STRING, golden ? "golden" : "normal");
            });
            wild.put(par.getUniqueId(), System.currentTimeMillis() + WILD_LIFETIME_SEC * 1000L);
        }
    }

    @EventHandler
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        Entity target = e.getRightClicked();
        if (target.getPersistentDataContainer().has(followKey, PersistentDataType.BYTE)) {
            e.setCancelled(true);
            return;
        }
        String kind = target.getPersistentDataContainer().get(wildKey, PersistentDataType.STRING);
        if (kind == null) return;
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        PlayerData d = data(p.getUniqueId());
        if (d.parrot != null) {
            msg(p, "&cMasz już papugę.");
            return;
        }
        d.parrot = rollParrot(kind.equals("golden"));
        dirty = true;
        wild.remove(target.getUniqueId());
        target.remove();
        msg(p, d.parrot.golden ? "&6Złapałeś złotą papugę! &7Sprawdź ją w &e/szafka&7." : "&aZłapałeś papugę! &7Sprawdź ją w &e/szafka&7.");
    }

    // ====================== UMIEJĘTNOŚCI KOSTIUMÓW ======================
    private Fx fxOf(Player p) {
        PlayerData d = data.get(p.getUniqueId());
        if (d == null || d.costume == null) return null;
        Cos c = find(COSTUMES, d.costume);
        return c == null ? null : c.fx;
    }

    private String clanTag(Player p) {
        Plugin k = getServer().getPluginManager().getPlugin("KiwiHubKlany");
        if (k == null || !k.isEnabled()) return null;
        try {
            return (String) k.getClass().getMethod("getClanTag", UUID.class).invoke(k, p.getUniqueId());
        } catch (Exception e) {
            return null;
        }
    }

    private boolean allies(Player a, Player b) {
        String x = clanTag(a), y = clanTag(b);
        return x != null && x.equalsIgnoreCase(y);
    }

    private boolean useCd(Player p, String key, long ms, boolean notify) {
        String k = p.getUniqueId() + key;
        long now = System.currentTimeMillis();
        Long next = cds.get(k);
        if (next != null && next > now) {
            if (notify) msg(p, "&cBonus kostiumu będzie gotowy za &f" + ((next - now + 999) / 1000) + "s&c.");
            return false;
        }
        cds.put(k, now + ms);
        return true;
    }

    private long cdLeft(UUID id, String key) {
        Long next = cds.get(id + key);
        return next == null ? 0 : Math.max(0, next - System.currentTimeMillis());
    }

    /** Dla innych pluginów: czy gracz ma aktywną blokadę stałych eventówek (Wybuch Grincha). */
    public boolean isEventBlocked(UUID id) {
        return grinchUntil.getOrDefault(id, 0L) > System.currentTimeMillis();
    }

    private void syncCostumeHearts(Player p, int hearts) {
        AttributeInstance a = p.getAttribute(Attribute.MAX_HEALTH);
        if (a == null) return;
        AttributeModifier cur = null;
        for (AttributeModifier m : a.getModifiers()) {
            if (heartsModKey.equals(m.getKey())) cur = m;
        }
        double want = hearts * 2.0;
        if (cur != null && (hearts == 0 || cur.getAmount() != want)) {
            a.removeModifier(cur);
            cur = null;
        }
        if (cur == null && hearts > 0) {
            a.addModifier(new AttributeModifier(heartsModKey, want, AttributeModifier.Operation.ADD_NUMBER));
        }
        if (p.getHealth() > a.getValue()) p.setHealth(a.getValue());
    }

    private void secondTick(Player p, Fx fx, long now) {
        syncCostumeHearts(p, fx == null ? 0 : fx.hearts);
        if (fx == null) return;
        if (fx.haste > 0) p.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 60, fx.haste - 1, true, false, true));
        if (fx.speed > 0) p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 60, fx.speed - 1, true, false, true));
        if (fx.dolphin && p.isInWater() && now >= dolphinNext.getOrDefault(p.getUniqueId(), 0L)) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.DOLPHINS_GRACE, 200, 0, true, false, true));
            dolphinNext.put(p.getUniqueId(), now + 30_000L);
        }
    }

    // ---- boss bar: ile shiftów / sekund do użycia bonusu ----
    private int secs(long ms) {
        return (int) ((ms + 999) / 1000);
    }

    private void removeBar(Player p) {
        BossBar bar = bars.remove(p.getUniqueId());
        if (bar != null) p.hideBossBar(bar);
    }

    private void updateBar(Player p, Fx fx, long now) {
        // Boss bar tylko dla kostiumów aktywowanych shiftem. Sekundy cooldownu pojawiają się na czacie przy próbie użycia bonusu.
        if (fx == null || !(fx.melody || fx.grinch || fx.mirror)) {
            removeBar(p);
            return;
        }
        UUID id = p.getUniqueId();
        String label, key;
        int need;
        long activeLeft = 0, activeTotal = 1;
        if (fx.melody) {
            label = "Melodia dzwonków";
            key = "melody";
            need = 2;
        } else if (fx.grinch) {
            label = "Wybuch Grincha";
            key = "grinch";
            need = 3;
            activeLeft = Math.max(0, grinchUntil.getOrDefault(id, 0L) - now);
            activeTotal = GRINCH_SECONDS * 1000L;
        } else {
            label = "Lustro bólu";
            key = "mirror";
            need = 3;
            activeLeft = Math.max(0, mirrorUntil.getOrDefault(id, 0L) - now);
            activeTotal = MIRROR_SECONDS * 1000L;
        }

        String text;
        float prog;
        BossBar.Color color;
        if (activeLeft > 0) {
            text = "&c" + label + " &7- aktywne";
            prog = activeLeft / (float) activeTotal;
            color = BossBar.Color.RED;
        } else if (cdLeft(id, key) > 0) {
            removeBar(p);   // w trakcie cooldownu bar jest ukryty
            return;
        } else {
            int cnt = (now - sneakLast.getOrDefault(id, 0L) <= 600) ? sneakCount.getOrDefault(id, 0) : 0;
            text = "&a" + label + " &7- wciśnij shift jeszcze &f" + (need - cnt) + "x";
            prog = cnt / (float) need;
            color = BossBar.Color.GREEN;
        }
        prog = Math.max(0f, Math.min(1f, prog));

        BossBar bar = bars.get(id);
        if (bar == null) {
            bar = BossBar.bossBar(L.deserialize(text), prog, color, BossBar.Overlay.PROGRESS);
            bars.put(id, bar);
            p.showBossBar(bar);
        } else {
            bar.name(L.deserialize(text));
            bar.progress(prog);
            bar.color(color);
        }
    }

    // ---- podwójny skok (Zabójczy królik) ----
    private void djCheck(Player p, Fx fx) {
        UUID id = p.getUniqueId();
        GameMode gm = p.getGameMode();
        boolean normalMode = gm == GameMode.SURVIVAL || gm == GameMode.ADVENTURE;
        boolean eligible = fx != null && fx.doubleJump && normalMode;
        if (!eligible) {
            if (djFlag.remove(id) && normalMode) {
                p.setAllowFlight(false);
                p.setFlying(false);
            }
            return;
        }
        boolean ready = cdLeft(id, "dj") <= 0;
        if (ready && !djFlag.contains(id) && p.isOnGround()) {
            p.setAllowFlight(true);
            djFlag.add(id);
        } else if (!ready && djFlag.contains(id)) {
            p.setAllowFlight(false);
            djFlag.remove(id);
        }
    }

    @EventHandler
    public void onToggleFlight(PlayerToggleFlightEvent e) {
        Player p = e.getPlayer();
        UUID id = p.getUniqueId();
        if (!djFlag.contains(id) || !e.isFlying()) return;
        e.setCancelled(true);
        p.setAllowFlight(false);
        p.setFlying(false);
        djFlag.remove(id);
        cds.put(id + "dj", System.currentTimeMillis() + DJ_COOLDOWN_SEC * 1000L);
        Vector dir = p.getLocation().getDirection();
        dir.setY(0);
        if (dir.lengthSquared() > 0) dir.normalize().multiply(0.35);
        dir.setY(0.85);
        p.setVelocity(dir);
        p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation(), 12, 0.3, 0.1, 0.3, 0.02);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_RABBIT_JUMP, SoundCategory.PLAYERS, 1f, 1.3f);
    }

    // ---- śnieg (Mikołaj) ----
    private void tickSnow(Player p, Fx fx, long now) {
        UUID id = p.getUniqueId();
        List<Trail> list = trails.get(id);
        if (fx == null || !fx.snow) {
            if (list != null) trails.remove(id);
            return;
        }
        if (list == null) {
            list = new ArrayList<>();
            trails.put(id, list);
        }
        list.removeIf(t -> t.until < now);
        Location cur = p.getLocation();
        if (p.isOnGround()) {
            boolean far = list.isEmpty();
            if (!far) {
                Location last = list.get(list.size() - 1).loc;
                far = !last.getWorld().equals(cur.getWorld()) || last.distanceSquared(cur) > 0.8;
            }
            if (far) {
                if (list.size() >= 14) list.remove(0);
                list.add(new Trail(cur.clone(), now + 4000L));
            }
        }
        for (Trail t : list) {
            World w = t.loc.getWorld();
            w.spawnParticle(Particle.SNOWFLAKE, t.loc.clone().add(0, 0.1, 0), 4, 0.3, 0.05, 0.3, 0);
            for (Player o : w.getNearbyPlayers(t.loc, 1.2)) {
                GameMode gm = o.getGameMode();
                if (o.equals(p) || (gm != GameMode.SURVIVAL && gm != GameMode.ADVENTURE) || allies(o, p)) continue;
                o.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 30, 1, true, false, true));
            }
        }
    }

    // ---- 2x / 3x shift ----
    @EventHandler
    public void onSneak(PlayerToggleSneakEvent e) {
        if (!e.isSneaking()) return;
        Player p = e.getPlayer();
        Fx fx = fxOf(p);
        if (fx == null || !(fx.melody || fx.grinch || fx.mirror)) return;
        UUID id = p.getUniqueId();
        long now = System.currentTimeMillis();
        int cnt = (now - sneakLast.getOrDefault(id, 0L) <= 600) ? sneakCount.getOrDefault(id, 0) + 1 : 1;
        sneakLast.put(id, now);
        sneakCount.put(id, cnt);
        int need = fx.melody ? 2 : 3;
        if (cnt >= need) {
            sneakCount.put(id, 0);
            if (fx.melody) playMelody(p);
            else if (fx.grinch) grinchBlast(p);
            else mirror(p);
        }
        updateBar(p, fx, System.currentTimeMillis());
    }

    // Prosta melodia dzwonków (numery półtonów dla bloku nutowego, opóźnienie w tickach)
    private static final int[][] MELODY = {{10, 0}, {10, 5}, {10, 10}, {10, 20}, {10, 25}, {10, 30},
            {10, 40}, {13, 45}, {6, 52}, {8, 57}, {10, 62}};

    private void playMelody(Player p) {
        if (!useCd(p, "melody", MELODY_COOLDOWN_SEC * 1000L, true)) return;
        for (int[] n : MELODY) {
            float pitch = (float) Math.pow(2.0, (n[0] - 12) / 12.0);
            getServer().getScheduler().runTaskLater(this, () -> {
                if (!p.isOnline()) return;
                p.getWorld().playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, SoundCategory.PLAYERS, 1.5f, pitch);
                p.getWorld().spawnParticle(Particle.NOTE, p.getLocation().add(0, 2.2, 0), 1, 0.3, 0.1, 0.3, 0);
            }, n[1]);
        }
    }

    private void grinchBlast(Player p) {
        if (!useCd(p, "grinch", GRINCH_COOLDOWN_SEC * 1000L, true)) return;
        grinchUntil.put(p.getUniqueId(), System.currentTimeMillis() + GRINCH_SECONDS * 1000L);
        Location loc = p.getLocation().add(0, 1, 0);
        p.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, loc, 60, 1.5, 1, 1.5, 0.1);
        p.getWorld().spawnParticle(Particle.EXPLOSION, loc, 1);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_WITCH_CELEBRATE, SoundCategory.PLAYERS, 1.2f, 0.8f);
        msg(p, "&aWybuch Grincha! &7Przez &f10s &7stałe eventówki nie działają na Ciebie.");
    }

    private void mirror(Player p) {
        if (!useCd(p, "mirror", MIRROR_COOLDOWN_SEC * 1000L, true)) return;
        mirrorUntil.put(p.getUniqueId(), System.currentTimeMillis() + MIRROR_SECONDS * 1000L);
        p.getWorld().spawnParticle(Particle.END_ROD, p.getLocation().add(0, 1, 0), 40, 0.6, 0.9, 0.6, 0.02);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 1.5f, 1.2f);
        msg(p, "&cLustro bólu &7aktywne przez &f" + MIRROR_SECONDS + "s&7 - obrażenia wracają do wroga.");
    }

    // ---- oznaczanie / zarażanie (Prezydent, Przeciwzakażeniowy) ----
    @EventHandler
    public void onMark(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || !(e.getRightClicked() instanceof Player target)) return;
        Player p = e.getPlayer();
        Fx fx = fxOf(p);
        if (fx == null || fx.mark == null || target.equals(p) || allies(p, target)) return;
        if (!useCd(p, "mark", MARK_COOLDOWN_SEC * 1000L, true)) return;
        long until = System.currentTimeMillis() + MARK_SECONDS * 1000L;
        marks.put(target.getUniqueId(), new Mark(until, fx.mark));
        target.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, MARK_SECONDS * 20, 0, true, false, false));
        int bonus = (int) Math.round(MARK_BONUS * 100);
        if (fx.mark.equals("mark")) {
            msg(p, "&3Oznaczyłeś gracza &f" + target.getName() + "&3. Przez " + MARK_SECONDS + "s świeci i otrzymuje o &c" + bonus + "% &3więcej obrażeń.");
            msg(target, "&cZostałeś oznaczony przez &f" + p.getName() + "&c! Otrzymujesz o " + bonus + "% więcej obrażeń.");
        } else {
            msg(p, "&aZaraziłeś gracza &f" + target.getName() + "&a. Przez " + MARK_SECONDS + "s świeci i otrzymuje o &c" + bonus + "% &awięcej obrażeń.");
            msg(target, "&cZostałeś zarażony przez &f" + p.getName() + "&c! Otrzymujesz o " + bonus + "% więcej obrażeń.");
        }
    }

    // ---- odporność na negatywne efekty ----
    @EventHandler(ignoreCancelled = true)
    public void onEffect(EntityPotionEffectEvent e) {
        if (bypassImmunity || !(e.getEntity() instanceof Player p)) return;
        Fx fx = fxOf(p);
        if (fx == null || !fx.negImmune) return;
        PotionEffect ne = e.getNewEffect();
        if (ne != null && NEG_KEYS.contains(ne.getType().getKey().getKey())) e.setCancelled(true);
    }

    // ---- totem -> siła 2 (Zabójczy królik) ----
    @EventHandler(ignoreCancelled = true)
    public void onTotem(EntityResurrectEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        Fx fx = fxOf(p);
        if (fx == null || !fx.totem) return;
        getServer().getScheduler().runTask(this, () ->
                p.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, TOTEM_STRENGTH_SECONDS * 20, 1, true, true, true)));
    }

    // ---- obrażenia: obrona, upadek, bonusy, papuga, oznaczenie, lustro ----
    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onDamage(EntityDamageEvent e) {
        if (reflecting) return;
        double dmg = e.getDamage();
        Player victim = e.getEntity() instanceof Player v ? v : null;

        if (e instanceof EntityDamageByEntityEvent ee) {
            Entity damager = ee.getDamager();
            LivingEntity source = null;
            Player attacker = null;
            if (damager instanceof Player pl) {
                attacker = pl;
                source = pl;
            } else if (damager instanceof Projectile pr && pr.getShooter() instanceof LivingEntity sh) {
                source = sh;
                if (sh instanceof Player pl2) attacker = pl2;
            } else if (damager instanceof LivingEntity le) {
                source = le;
            }

            // Lustro bólu (Mim): obrażenia wracają do wroga
            if (victim != null && source != null && !source.equals(victim)
                    && mirrorUntil.getOrDefault(victim.getUniqueId(), 0L) > System.currentTimeMillis()) {
                e.setCancelled(true);
                reflecting = true;
                try {
                    source.damage(dmg, victim);
                } finally {
                    reflecting = false;
                }
                return;
            }

            if (attacker != null) {
                double mult = 1.0;
                Fx afx = fxOf(attacker);
                if (afx != null) {
                    mult += afx.dmg;
                    if (afx.waterDmg > 0 && attacker.isInWater()) mult += afx.waterDmg;
                }
                dmg *= mult;
                PlayerData ad = data.get(attacker.getUniqueId());
                if (ad != null && ad.parrot != null && ad.parrot.dmg > 0) dmg += ad.parrot.dmg;
                if (victim != null) {
                    Mark mk = marks.get(victim.getUniqueId());
                    if (mk != null && mk.until > System.currentTimeMillis()) dmg *= 1.0 + MARK_BONUS;
                }
            }
        }

        if (victim != null) {
            Fx vfx = fxOf(victim);
            EntityDamageEvent.DamageCause cause = e.getCause();
            if (vfx != null && cause != EntityDamageEvent.DamageCause.VOID && cause != EntityDamageEvent.DamageCause.KILL
                    && cause != EntityDamageEvent.DamageCause.SUICIDE) {
                if (vfx.defense != 0) dmg *= (1.0 - vfx.defense);
                if (cause == EntityDamageEvent.DamageCause.FALL && vfx.fall > 0) dmg *= (1.0 - vfx.fall);
            }
        }
        e.setDamage(Math.max(0, dmg));
    }

    // ---- Pocałunek wampira: leczenie za część zadanych obrażeń ----
    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onLifesteal(EntityDamageByEntityEvent e) {
        if (reflecting) return;
        Player attacker = null;
        if (e.getDamager() instanceof Player pl) attacker = pl;
        else if (e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player sh) attacker = sh;
        if (attacker == null || !(e.getEntity() instanceof LivingEntity)) return;
        Fx fx = fxOf(attacker);
        if (fx == null || fx.lifesteal <= 0) return;
        AttributeInstance max = attacker.getAttribute(Attribute.MAX_HEALTH);
        if (max == null) return;
        attacker.setHealth(Math.min(max.getValue(), attacker.getHealth() + e.getFinalDamage() * fx.lifesteal));
    }

    // ---- kradzież majątku i serc po zabiciu gracza ----
    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player victim = e.getEntity();
        Player killer = victim.getKiller();
        if (killer == null || killer.equals(victim)) return;
        Fx fx = fxOf(killer);
        if (fx == null) return;
        if (fx.steal > 0) stealMoney(killer, victim, fx.steal);
        if (fx.doubleHeartSteal) {
            Plugin hs = getServer().getPluginManager().getPlugin("AnarchiaSerca");
            if (hs != null && hs.isEnabled()) {
                try {
                    hs.getClass().getMethod("extraHeartLoss", Player.class).invoke(hs, victim);
                } catch (Exception ex) {
                    getLogger().warning("Nie udało się wywołać AnarchiaSerca#extraHeartLoss: " + ex.getMessage());
                }
            }
        }
    }

    private void stealMoney(Player killer, Player victim, double pct) {
        setupEco();
        if (eco == null || ecoBalance == null || ecoDeposit == null) return;
        try {
            double bal = (double) ecoBalance.invoke(eco, victim);
            long amount = (long) Math.floor(bal * pct);
            if (amount < 1) return;
            ecoWithdraw.invoke(eco, victim, (double) amount);
            ecoDeposit.invoke(eco, killer, (double) amount);
            msg(killer, "&aSkradłeś &f$" + amount + " &agraczowi &f" + victim.getName() + "&a.");
            msg(victim, "&cGracz &f" + killer.getName() + " &cskradł Ci &f$" + amount + "&c.");
        } catch (Exception ignored) {
        }
    }
}
