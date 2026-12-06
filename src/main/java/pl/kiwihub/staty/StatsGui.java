package pl.kiwihub.staty;


import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Locale;
import java.util.UUID;

/**
 * GUI /staty - 5 rzędów (45 slotów), układ jak na zrzutach.
 * Rząd 2: sloty 10-16, rząd 3: sloty 19-22, przycisk zamknięcia: slot 40.
 */
public class StatsGui implements InventoryHolder {

    public static final int CLOSE_SLOT = 40;

    private final KiwiHubStaty plugin;
    private final UUID target;
    private final Inventory inv;

    public StatsGui(KiwiHubStaty plugin, PlayerData target) {
        this.plugin = plugin;
        this.target = target.uuid;
        this.inv = Bukkit.createInventory(this, 45, Msg.c(plugin.getConfig().getString("statystyki-tytul", "&fkiwi&ahub.pl &7staty").replace("{gracz}", target.name)));
        fill();
    }

    /** Wypełnia / odświeża wszystkie sloty aktualnymi danymi. */
    public void fill() {
        PlayerData d = plugin.data().playerOrNull(target);
        if (d == null) return;
        String currency = plugin.getConfig().getString("waluta", "$");

        inv.setItem(10, item(Material.EMERALD, "Stan konta", "&a", compact(plugin.money().get(d.name)) + currency, true, false));
        inv.setItem(11, item(Material.DIAMOND_SWORD, "Zabójstw", "&c", String.valueOf(d.kills), false, false));
        inv.setItem(12, item(Material.SKELETON_SKULL, "Śmierci", "&c", String.valueOf(d.deaths), true, false));
        inv.setItem(13, item(Material.CLOCK, "Czas gry", "&b", formatTime(d.playSeconds), true, false));
        inv.setItem(14, item(Material.COBBLESTONE, "Wykopanego kamienia", "&7", compact(d.stone), true, false));
        inv.setItem(15, item(Material.ENDER_PEARL, "Wystrzelonych pereł", "&d", String.valueOf(d.pearls), true, false));
        inv.setItem(16, item(Material.GOLDEN_APPLE, "Zjedzonych refilli", "&e", String.valueOf(d.refils), true, true));

        inv.setItem(19, item(Material.ENCHANTED_GOLDEN_APPLE, "Zjedzonych koxów", "&d", String.valueOf(d.koxes), true, false));
        inv.setItem(20, plain(Material.TRIPWIRE_HOOK, "&fWkrótce dostępne"));
        inv.setItem(21, item(Material.GRASS_BLOCK, "Postawionych bloków", "&6", compact(d.placed), true, false));
        inv.setItem(22, item(Material.DIAMOND_PICKAXE, "Wykopanych rud", "&b", compact(d.ores), true, false));

        inv.setItem(CLOSE_SLOT, plain(Material.BARRIER, "&cZamknij"));
    }

    @Override
    public Inventory getInventory() {
        return inv;
    }

    // ---------------------------------------------------------------- pomocnicze

    private ItemStack item(Material m, String label, String color, String value, boolean hideAttributes, boolean glint) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Msg.c("&f" + label + ": " + color + value).decoration(TextDecoration.ITALIC, false));
        if (hideAttributes) meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        if (glint) meta.setEnchantmentGlintOverride(true);
        it.setItemMeta(meta);
        return it;
    }

    private ItemStack plain(Material m, String name) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        Component c = Msg.c(name).decoration(TextDecoration.ITALIC, false);
        meta.displayName(c);
        it.setItemMeta(meta);
        return it;
    }

    /** 24360 -> 24.36k, 1500000 -> 1.5M */
    private static String compact(double n) {
        if (n >= 1_000_000) return trim(n / 1_000_000) + "M";
        if (n >= 1_000) return trim(n / 1_000) + "k";
        return String.valueOf((long) n);
    }

    private static String trim(double v) {
        String s = String.format(Locale.US, "%.2f", v);
        if (s.contains(".")) s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
        return s;
    }

    private static String formatTime(long seconds) {
        long days = seconds / 86400;
        long hours = (seconds % 86400) / 3600;
        long minutes = (seconds % 3600) / 60;
        return days + "d " + hours + "h " + minutes + "m";
    }
}
