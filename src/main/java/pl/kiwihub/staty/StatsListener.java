package pl.kiwihub.staty;

import org.bukkit.Material;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;

public class StatsListener implements Listener {

    private final KiwiHubStaty plugin;

    public StatsListener(KiwiHubStaty plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        plugin.data().player(p.getUniqueId(), p.getName());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent e) {
        Player victim = e.getEntity();
        plugin.data().player(victim.getUniqueId(), victim.getName()).deaths++;

        Player killer = victim.getKiller();
        if (killer != null && !killer.equals(victim)) {
            PlayerData kd = plugin.data().player(killer.getUniqueId(), killer.getName());
            kd.kills++;
            plugin.money().add(killer.getName(), Math.round(plugin.getConfig().getDouble("nagroda-za-zabojstwo", 100)));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        Material m = e.getBlock().getType();
        PlayerData d = plugin.data().player(p.getUniqueId(), p.getName());
        if (m == Material.STONE || m == Material.COBBLESTONE) d.stone++;
        else if (m.name().endsWith("_ORE") || m == Material.ANCIENT_DEBRIS) d.ores++;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        Player p = e.getPlayer();
        plugin.data().player(p.getUniqueId(), p.getName()).placed++;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent e) {
        Player p = e.getPlayer();
        Material m = e.getItem().getType();
        PlayerData d = plugin.data().player(p.getUniqueId(), p.getName());
        if (m == Material.ENCHANTED_GOLDEN_APPLE) d.koxes++;
        else if (m == Material.GOLDEN_APPLE) d.refils++;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPearl(ProjectileLaunchEvent e) {
        if (e.getEntity() instanceof EnderPearl pearl && pearl.getShooter() instanceof Player p) {
            plugin.data().player(p.getUniqueId(), p.getName()).pearls++;
        }
    }

    @EventHandler
    public void onGuiClick(InventoryClickEvent e) {
        if (e.getInventory().getHolder(false) instanceof StatsGui) {
            e.setCancelled(true);
            if (e.getRawSlot() == StatsGui.CLOSE_SLOT && e.getWhoClicked() instanceof Player p) {
                p.closeInventory();
            }
        }
    }

    @EventHandler
    public void onGuiDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder(false) instanceof StatsGui) e.setCancelled(true);
    }
}
