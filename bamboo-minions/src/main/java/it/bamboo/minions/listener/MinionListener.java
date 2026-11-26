package it.bamboo.minions.listener;

import it.bamboo.minions.BambooMinions;
import it.bamboo.minions.gui.MinionMenu;
import it.bamboo.minions.model.Minion;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;
import java.util.UUID;

/** Right-clicking a minion (its menu, or fertilizer from the hand), keeping it unbreakable, and owners joining. */
public final class MinionListener implements Listener {

    private final BambooMinions plugin;

    public MinionListener(BambooMinions plugin) {
        this.plugin = plugin;
    }

    /** The minion an entity belongs to (its armour stand or a crop of its field), or null. */
    private Minion minionOf(Entity entity) {
        String id = entity.getPersistentDataContainer().get(plugin.minionKey(), PersistentDataType.STRING);
        if (id == null) return null;
        try {
            return plugin.registry().get(UUID.fromString(id));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private boolean isMinion(Entity entity) {
        return entity instanceof ArmorStand && entity.getPersistentDataContainer().has(plugin.minionKey(), PersistentDataType.STRING);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteractAt(PlayerInteractAtEntityEvent e) {
        if (!isMinion(e.getRightClicked())) return;
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        Minion m = minionOf(e.getRightClicked());
        if (m == null) {
            plugin.messages().send(p, "minion.gone");
            return;
        }
        if (!plugin.service().mayManage(p, m)) {
            plugin.messages().send(p, "minion.not-yours", "owner", m.ownerName());
            return;
        }
        if (plugin.settings().fertilizers().containsKey(p.getInventory().getItemInMainHand().getType())) {
            plugin.service().fertilize(p, m, p.isSneaking());
            return;
        }
        new MinionMenu(plugin, p, m).open();
    }

    /** The plain interaction the client sends after the one above: nothing else may use it on a minion. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEntityEvent e) {
        if (isMinion(e.getRightClicked())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onManipulate(PlayerArmorStandManipulateEvent e) {
        if (isMinion(e.getRightClicked())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDamage(EntityDamageEvent e) {
        if (isMinion(e.getEntity())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        List<Minion> owned = plugin.registry().owned(p.getUniqueId());
        if (owned.isEmpty()) return;
        for (Minion m : owned) m.ownerName(p.getName());
        // A moment after joining, so the message isn't lost among the join messages.
        plugin.tasks().later(() -> {
            if (p.isOnline()) plugin.service().payEarnings(p, plugin.registry().owned(p.getUniqueId()), "earnings.paid-away");
        }, 60L);
    }
}
