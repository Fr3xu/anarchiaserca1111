package pl.anarchia.serca;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class AnarchiaSerca extends JavaPlugin implements Listener, TabExecutor {

    // ====== USTAWIENIA ======
    private static final int START_HEARTS = 30;      // ile serc ma nowy gracz po wejściu na serwer
    private static final int MIN_HEARTS = 10;        // minimalna ilość serc (niżej nie spadnie po śmierci)
    private static final int NORMAL_MAX = 30;        // limit zwykłych serc
    private static final int ANARCHIC_MAX = 40;      // limit z anarchicznymi
    private static final int MAX_WITHDRAW = 10;      // ile serc łącznie można wypłacić (zmień na 20 jeśli chcesz)

    private NamespacedKey heartsKey, withdrawnKey, itemKey;

    @Override
    public void onEnable() {
        heartsKey = new NamespacedKey(this, "hearts");
        withdrawnKey = new NamespacedKey(this, "withdrawn");
        itemKey = new NamespacedKey(this, "heart_type");
        getServer().getPluginManager().registerEvents(this, this);
        getCommand("anarchiczne").setExecutor(this);
        getCommand("anarchiczne").setTabCompleter(this);
        getCommand("wyplac").setExecutor(this);
        getCommand("wyplac").setTabCompleter(this);
        for (Player p : getServer().getOnlinePlayers()) applyHealth(p);
    }

    // ====== DANE GRACZA ======
    private int getHearts(Player p) {
        return p.getPersistentDataContainer().getOrDefault(heartsKey, PersistentDataType.INTEGER, START_HEARTS);
    }

    private void setHearts(Player p, int hearts) {
        p.getPersistentDataContainer().set(heartsKey, PersistentDataType.INTEGER, hearts);
        applyHealth(p);
    }

    private int getWithdrawn(Player p) {
        return p.getPersistentDataContainer().getOrDefault(withdrawnKey, PersistentDataType.INTEGER, 0);
    }

    private void applyHealth(Player p) {
        AttributeInstance attr = p.getAttribute(Attribute.MAX_HEALTH);
        if (attr == null) return;
        double max = getHearts(p) * 2.0;
        attr.setBaseValue(max);
        if (p.getHealth() > max) p.setHealth(max);
    }

    // ====== ITEMY ======
    private ItemStack createHeart(boolean anarchic, int amount) {
        ItemStack item = new ItemStack(anarchic ? Material.NETHER_STAR : Material.RED_DYE, amount);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(anarchic ? "Anarchiczne serce" : "Zwykłe serce",
                anarchic ? NamedTextColor.DARK_PURPLE : NamedTextColor.RED)
                .decoration(TextDecoration.ITALIC, false).decoration(TextDecoration.BOLD, true));
        meta.lore(List.of(Component.text("Kliknij prawym przyciskiem myszy, aby użyć",
                NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)));
        meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, anarchic ? "anarchic" : "normal");
        item.setItemMeta(meta);
        return item;
    }

    private String heartType(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(itemKey, PersistentDataType.STRING);
    }

    private void msg(Player p, String text, NamedTextColor color) {
        p.sendMessage(Component.text(text, color));
    }

    // ====== UŻYCIE SERCA (PPM) ======
    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack item = e.getItem();
        String type = heartType(item);
        if (type == null) return;
        e.setCancelled(true);

        Player p = e.getPlayer();
        int hearts = getHearts(p);

        if (type.equals("normal")) {
            if (hearts >= NORMAL_MAX) {
                msg(p, "Osiągnąłeś maksymalną ilość serc " + NORMAL_MAX + ".", NamedTextColor.RED);
                return;
            }
            item.setAmount(item.getAmount() - 1);
            setHearts(p, hearts + 1);
            if (hearts + 1 >= NORMAL_MAX) {
                msg(p, "Osiągnąłeś maksymalną ilość serc " + NORMAL_MAX + ".", NamedTextColor.GOLD);
            } else {
                msg(p, "Użyłeś zwykłego serca. Masz teraz " + (hearts + 1) + " serc.", NamedTextColor.GREEN);
            }
        } else {
            if (hearts < NORMAL_MAX) {
                msg(p, "Najpierw musisz użyć zwykłych serc do " + NORMAL_MAX + ".", NamedTextColor.RED);
                return;
            }
            if (hearts >= ANARCHIC_MAX) {
                msg(p, "Osiągnąłeś maksymalną ilość serc " + ANARCHIC_MAX + ".", NamedTextColor.RED);
                return;
            }
            item.setAmount(item.getAmount() - 1);
            setHearts(p, hearts + 1);
            msg(p, "Użyłeś anarchicznego serca. Masz teraz " + (hearts + 1) + " serc.", NamedTextColor.DARK_PURPLE);
        }
    }

    // ====== ŚMIERĆ ======
    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player p = e.getEntity();
        int hearts = getHearts(p);
        ItemStack drop = null;

        if (hearts > NORMAL_MAX) {
            drop = createHeart(true, 1);      // 40 -> 30: wypadają anarchiczne
        } else if (hearts > MIN_HEARTS) {
            drop = createHeart(false, 1);     // 30 -> 10: wypadają zwykłe
        }
        if (drop == null) return;

        p.getWorld().dropItemNaturally(p.getLocation(), drop);
        setHearts(p, hearts - 1);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        getServer().getScheduler().runTask(this, () -> {
            applyHealth(p);
            AttributeInstance attr = p.getAttribute(Attribute.MAX_HEALTH);
            if (attr != null) p.setHealth(attr.getValue());
        });
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        applyHealth(e.getPlayer());
    }

    // ====== KOMENDY ======
    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (cmd.getName().equalsIgnoreCase("anarchiczne")) return adminCommand(sender, args);
        if (cmd.getName().equalsIgnoreCase("wyplac")) return withdrawCommand(sender, args);
        return false;
    }

    private boolean adminCommand(CommandSender sender, String[] args) {
        if (!sender.isOp()) {
            sender.sendMessage(Component.text("Ta komenda jest tylko dla operatorów serwera.", NamedTextColor.RED));
            return true;
        }
        if (args.length == 0 || !(args[0].equalsIgnoreCase("serca") || args[0].equalsIgnoreCase("zwykle"))) {
            sender.sendMessage(Component.text("Użycie: /anarchiczne serca [ilość] [gracz]  (lub /anarchiczne zwykle [ilość] [gracz])", NamedTextColor.YELLOW));
            return true;
        }
        boolean anarchic = args[0].equalsIgnoreCase("serca");
        int amount = 1;
        if (args.length >= 2) {
            try { amount = Math.max(1, Math.min(64, Integer.parseInt(args[1]))); }
            catch (NumberFormatException ex) {
                sender.sendMessage(Component.text("Ilość musi być liczbą.", NamedTextColor.RED));
                return true;
            }
        }
        Player target = null;
        if (args.length >= 3) target = getServer().getPlayerExact(args[2]);
        else if (sender instanceof Player pl) target = pl;
        if (target == null) {
            sender.sendMessage(Component.text("Nie znaleziono gracza.", NamedTextColor.RED));
            return true;
        }
        giveOrDrop(target, createHeart(anarchic, amount));
        sender.sendMessage(Component.text("Dano " + amount + "x " + (anarchic ? "anarchiczne" : "zwykłe")
                + " serce graczowi " + target.getName() + ".", NamedTextColor.GREEN));
        return true;
    }

    private boolean withdrawCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Tylko dla graczy.");
            return true;
        }
        if (args.length == 0 || !args[0].equalsIgnoreCase("serca")) {
            msg(p, "Użycie: /wyplac serca [ilość]", NamedTextColor.YELLOW);
            return true;
        }
        int amount = 1;
        if (args.length >= 2) {
            try { amount = Math.max(1, Integer.parseInt(args[1])); }
            catch (NumberFormatException ex) {
                msg(p, "Ilość musi być liczbą.", NamedTextColor.RED);
                return true;
            }
        }

        int done = 0;
        for (int i = 0; i < amount; i++) {
            int withdrawn = getWithdrawn(p);
            int hearts = getHearts(p);
            if (withdrawn >= MAX_WITHDRAW) {
                msg(p, "Wypłaciłeś maksymalną ilość serc.", NamedTextColor.RED);
                break;
            }
            if (hearts <= MIN_HEARTS) {
                msg(p, "Nie możesz mieć mniej niż " + MIN_HEARTS + " serc.", NamedTextColor.RED);
                break;
            }
            boolean anarchic = hearts > NORMAL_MAX; // najpierw wypłacasz anarchiczne
            setHearts(p, hearts - 1);
            p.getPersistentDataContainer().set(withdrawnKey, PersistentDataType.INTEGER, withdrawn + 1);
            giveOrDrop(p, createHeart(anarchic, 1));
            done++;
        }
        if (done > 0) {
            msg(p, "Wypłaciłeś " + done + " serc. Masz teraz " + getHearts(p) + " serc.", NamedTextColor.GREEN);
        }
        return true;
    }

    private void giveOrDrop(Player p, ItemStack item) {
        Map<Integer, ItemStack> left = p.getInventory().addItem(item);
        for (ItemStack rest : left.values()) p.getWorld().dropItemNaturally(p.getLocation(), rest);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            if (cmd.getName().equalsIgnoreCase("wyplac")) out.add("serca");
            else if (sender.isOp()) { out.add("serca"); out.add("zwykle"); }
        }
        return out;
    }
}
