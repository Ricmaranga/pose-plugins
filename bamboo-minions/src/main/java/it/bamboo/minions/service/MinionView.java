package it.bamboo.minions.service;

import it.bamboo.core.BambooCore;
import it.bamboo.core.hologram.Hologram;
import it.bamboo.core.item.ItemBuilder;
import it.bamboo.core.item.Skulls;
import it.bamboo.minions.BambooMinions;
import it.bamboo.minions.MinionsSettings;
import it.bamboo.minions.model.Field;
import it.bamboo.minions.model.Minion;
import it.bamboo.minions.model.MinionType;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Farmland;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.EulerAngle;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * A loaded minion in the world: a small armour stand wearing the owner's head, the crops of its field (block displays:
 * nothing to break, nothing that drops) and its hologram. Spawned when the chunk loads, removed when it unloads;
 * none of it is saved with the world.
 * <p>
 * A harvest is shown on one crop: the minion turns to it and swings, the crop breaks (particles and its own sound)
 * and grows back. Dirt and grass it works on are tilled into farmland.
 */
public final class MinionView {

    private static final Set<Material> TILLABLE = Set.of(Material.DIRT, Material.GRASS_BLOCK, Material.DIRT_PATH);
    private static final EquipmentSlot[] LOCKED = {EquipmentSlot.HAND, EquipmentSlot.OFF_HAND, EquipmentSlot.HEAD,
            EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final EulerAngle ARM_REST = new EulerAngle(Math.toRadians(-20), 0, Math.toRadians(-10));
    private static final EulerAngle ARM_SWING = new EulerAngle(Math.toRadians(-95), 0, Math.toRadians(-10));
    private static final EulerAngle LEFT_ARM = new EulerAngle(Math.toRadians(-15), 0, Math.toRadians(10));
    /** Size a harvested crop starts growing back from. */
    private static final float SEEDLING = 0.1f;

    private final BambooMinions plugin;
    private final Minion minion;
    private final MinionType type;
    private final List<int[]> offsets;
    /** One per field spot (same order as {@link #offsets}); null = the spot can't be farmed right now. */
    private final Spot[] spots;
    private BlockData crop;
    private ArmorStand stand;
    private Hologram hologram;
    private BukkitTask armTask;

    private static final class Spot {
        final int x, y, z;
        BlockDisplay display;
        /** When the crop has grown back (epoch millis): harvests pick grown crops first. */
        long grownAt;

        Spot(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    MinionView(BambooMinions plugin, Minion minion, MinionType type) {
        this.plugin = plugin;
        this.minion = minion;
        this.type = type;
        this.offsets = Field.offsets(plugin.settings().radius());
        this.spots = new Spot[offsets.size()];
    }

    // ------------------------------------------------------------------ lifecycle

    void spawn() {
        World w = minion.pos().bukkitWorld();
        if (w == null) return;
        crop = cropData(type.crop());
        spawnStand(w);
        MinionsSettings s = plugin.settings();
        if (s.hologram()) {
            hologram = BambooCore.get().holograms().create(plugin,
                    minion.pos().center().add(0, s.hologramHeight(), 0), List.of(" "));
        }
        rescan();
    }

    private void spawnStand(World w) {
        Location at = minion.pos().center(); // the bottom middle of its block
        stand = w.spawn(at, ArmorStand.class, a -> {
            a.setPersistent(false);
            a.setSmall(true);
            a.setBasePlate(false);
            a.setArms(true);
            a.setGravity(false);
            a.setInvulnerable(true);
            a.setSilent(true);
            a.setCollidable(false);
            a.setCanPickupItems(false);
            a.setRemoveWhenFarAway(false);
            a.getPersistentDataContainer().set(plugin.minionKey(), PersistentDataType.STRING, minion.id().toString());
            a.setRightArmPose(ARM_REST);
            a.setLeftArmPose(LEFT_ARM);
            for (EquipmentSlot slot : LOCKED) {
                a.addEquipmentLock(slot, ArmorStand.LockType.ADDING_OR_CHANGING);
                a.addEquipmentLock(slot, ArmorStand.LockType.REMOVING_OR_CHANGING);
            }
            equip(a);
        });
    }

    void despawn() {
        if (armTask != null) armTask.cancel();
        if (stand != null) stand.remove();
        stand = null;
        for (int i = 0; i < spots.length; i++) {
            if (spots[i] != null && spots[i].display != null) spots[i].display.remove();
            spots[i] = null;
        }
        if (hologram != null) hologram.delete();
        hologram = null;
    }

    /** Whether the entity is this minion's armour stand or one of its crops. */
    boolean owns(org.bukkit.entity.Entity e) {
        if (stand != null && stand.getUniqueId().equals(e.getUniqueId())) return true;
        for (Spot s : spots) if (s != null && s.display != null && s.display.getUniqueId().equals(e.getUniqueId())) return true;
        return false;
    }

    /** Whether the armour stand is still there (another plugin or a /kill may remove it). */
    boolean isValid() {
        return stand != null && stand.isValid();
    }

    /** Brings back a removed armour stand. */
    void respawnStand() {
        World w = minion.pos().bukkitWorld();
        if (w != null && minion.pos().isLoaded()) spawnStand(w);
    }

    /** New tool after a tier change. */
    void refreshEquipment() {
        if (isValid()) equip(stand);
    }

    void hologram(List<String> lines) {
        if (hologram != null) hologram.setLines(lines);
    }

    // ------------------------------------------------------------------ the field

    /** Looks at every spot again: crops appear where one can grow and go where one can't any more. */
    public void rescan() {
        World w = minion.pos().bukkitWorld();
        if (w == null) return;
        MinionsSettings s = plugin.settings();
        int usable = 0, x0 = minion.pos().x(), y = minion.pos().y(), z0 = minion.pos().z();
        for (int i = 0; i < offsets.size(); i++) {
            int x = x0 + offsets.get(i)[0], z = z0 + offsets.get(i)[1];
            // Never load a chunk to look at a field: a spot in an unloaded one waits for the next look.
            boolean ok = w.isChunkLoaded(x >> 4, z >> 4) && w.getBlockAt(x, y, z).getType().isAir()
                    && type.soil().contains(w.getBlockAt(x, y - 1, z).getType());
            Spot spot = spots[i];
            if (ok) {
                usable++;
                if (spot == null) {
                    spot = spots[i] = new Spot(x, y, z);
                    if (s.showCrops()) spot.display = spawnCrop(w, spot, 1f);
                }
            } else if (spot != null) {
                if (spot.display != null) spot.display.remove();
                spots[i] = null;
            }
        }
        minion.spots(usable);
    }

    private BlockDisplay spawnCrop(World w, Spot spot, float scale) {
        return w.spawn(new Location(w, spot.x, spot.y, spot.z), BlockDisplay.class, d -> {
            d.setPersistent(false);
            d.setBlock(crop);
            d.setViewRange(plugin.settings().viewRange());
            d.setTransformation(size(scale));
            d.getPersistentDataContainer().set(plugin.minionKey(), PersistentDataType.STRING, minion.id().toString());
        });
    }

    /** A crop scaled around the middle of its bottom face, so it grows up out of the ground. */
    private static Transformation size(float scale) {
        float offset = (1 - scale) / 2f;
        return new Transformation(new Vector3f(offset, 0, offset), new AxisAngle4f(), new Vector3f(scale, scale, scale), new AxisAngle4f());
    }

    /** The crop as it looks fully grown. */
    private static BlockData cropData(Material m) {
        BlockData data = m.createBlockData();
        if (data instanceof Ageable a && !(m == Material.CACTUS || m == Material.SUGAR_CANE)) a.setAge(a.getMaximumAge());
        return data;
    }

    // ------------------------------------------------------------------ a harvest

    /** Shows one harvest on a grown crop of the field. */
    void harvest(RandomGenerator rng) {
        World w = minion.pos().bukkitWorld();
        if (w == null || !isValid()) return;
        long now = System.currentTimeMillis();
        List<Spot> grown = new ArrayList<>(), any = new ArrayList<>();
        for (Spot s : spots) {
            if (s == null) continue;
            any.add(s);
            if (s.grownAt <= now) grown.add(s);
        }
        List<Spot> pick = grown.isEmpty() ? any : grown;
        if (pick.isEmpty()) return;
        Spot spot = pick.get(rng.nextInt(pick.size()));
        Location middle = new Location(w, spot.x + 0.5, spot.y + 0.4, spot.z + 0.5);

        face(middle);
        swing();
        MinionsSettings s = plugin.settings();
        if (s.harvestParticles()) w.spawnParticle(Particle.BLOCK, middle, 14, 0.25, 0.2, 0.25, 0, crop);
        if (s.harvestVolume() > 0) {
            w.playSound(middle, crop.getSoundGroup().getBreakSound(), SoundCategory.BLOCKS, s.harvestVolume(), 0.9f + rng.nextFloat() * 0.2f);
        }
        // Tilled only for a type that farms on farmland, or the spot would stop counting as its soil.
        if (type.till() && type.soil().contains(Material.FARMLAND)) till(w.getBlockAt(spot.x, spot.y - 1, spot.z));

        BlockDisplay d = spot.display;
        if (d != null && d.isValid()) {
            d.setInterpolationDuration(0);
            d.setTransformation(size(SEEDLING));
            int ticks = s.regrowTicks();
            spot.grownAt = now + ticks * 50L + 500;
            // Next tick: the client has the seedling, so it animates the growth instead of jumping to it.
            plugin.tasks().later(() -> {
                if (!d.isValid()) return;
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(ticks);
                d.setTransformation(size(1f));
            }, 2L);
        }
    }

    private static void till(Block soil) {
        if (!TILLABLE.contains(soil.getType())) return;
        soil.setType(Material.FARMLAND, false);
        if (soil.getBlockData() instanceof Farmland f) {
            f.setMoisture(f.getMaximumMoisture());
            soil.setBlockData(f, false);
        }
    }

    private void face(Location target) {
        Location from = stand.getLocation();
        double dx = target.getX() - from.getX(), dz = target.getZ() - from.getZ();
        stand.setRotation((float) Math.toDegrees(Math.atan2(-dx, dz)), 0);
    }

    private void swing() {
        stand.setRightArmPose(ARM_SWING);
        if (armTask != null) armTask.cancel();
        ArmorStand a = stand;
        armTask = plugin.tasks().later(() -> {
            if (a.isValid()) a.setRightArmPose(ARM_REST);
        }, 5L);
    }

    // ------------------------------------------------------------------ looks

    private void equip(ArmorStand a) {
        EntityEquipment eq = a.getEquipment();
        if (eq == null) return;
        eq.setHelmet(head());
        eq.setChestplate(leather(Material.LEATHER_CHESTPLATE));
        eq.setLeggings(leather(Material.LEATHER_LEGGINGS));
        eq.setBoots(leather(Material.LEATHER_BOOTS));
        eq.setItemInMainHand(new ItemStack(plugin.catalog().tier(minion.tier()).tool()));
    }

    private ItemStack head() {
        String h = type.head();
        if (h.length() > 40) return Skulls.fromBase64(h);
        if (!h.equalsIgnoreCase("owner")) {
            Material m = Material.matchMaterial(h);
            if (m != null && m.isItem() && !m.isAir()) return new ItemStack(m);
        }
        return ItemBuilder.of(Material.PLAYER_HEAD).skullOwner(Bukkit.getOfflinePlayer(minion.owner())).build();
    }

    private ItemStack leather(Material piece) {
        ItemStack item = new ItemStack(piece);
        if (item.getItemMeta() instanceof LeatherArmorMeta meta) {
            meta.setColor(type.color());
            item.setItemMeta(meta);
        }
        return item;
    }
}
