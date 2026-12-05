package pl.kiwihub;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public class StatsListener implements Listener {

    private final KiwiHub plugin;

    public StatsListener(KiwiHub plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        plugin.data().player(p.getUniqueId(), p.getName());
        plugin.boards().create(p);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        plugin.boards().remove(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent e) {
        Player victim = e.getEntity();
        PlayerData vd = plugin.data().player(victim.getUniqueId(), victim.getName());
        vd.deaths++;

        Player killer = victim.getKiller();
        if (killer != null && !killer.equals(victim)) {
            PlayerData kd = plugin.data().player(killer.getUniqueId(), killer.getName());
            kd.kills++;
            kd.money += plugin.getConfig().getDouble("nagroda-za-zabojstwo", 100);
        }

        // odśwież od razu (następny tick, żeby gracz był już po śmierci)
        Bukkit.getScheduler().runTask(plugin, () -> {
            plugin.boards().update(victim);
            if (killer != null && killer.isOnline()) plugin.boards().update(killer);
        });
    }

    /** Blokuje bicie członków własnego klanu, dopóki /klan pvp nie jest włączone. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victim)) return;

        Player attacker = null;
        if (e.getDamager() instanceof Player p) {
            attacker = p;
        } else if (e.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player p) {
            attacker = p;
        }
        if (attacker == null || attacker.equals(victim)) return;

        Clan a = plugin.data().clanOf(attacker.getUniqueId());
        if (a == null) return;
        Clan v = plugin.data().clanOf(victim.getUniqueId());

        if (a == v && !a.pvp) {
            e.setCancelled(true);
            Msg.send(attacker, "&cNie możesz bić członka swojego klanu! &7(PvP klanu jest wyłączone)");
        }
    }
}
