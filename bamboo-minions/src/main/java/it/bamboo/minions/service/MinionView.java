package it.bamboo.minions.service;

import it.bamboo.core.BambooCore;
import it.bamboo.core.hologram.OwnedHologram;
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
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;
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
 * Crops only appear on soil that is already there (it never makes farmland): the minion looks at its field, and
 * every spot with the right soil, air above and, for farmland, water within 4 blocks gets a crop. Spots it finds
 * after it was placed are planted one by one, the minion turning to each: a seedling that grows. A harvest is shown
 * the same way: the crop breaks (particles, its own sound) and grows back.
 */
public final class MinionView {

    private static final EquipmentSlot[] LOCKED = {EquipmentSlot.HAND, EquipmentSlot.OFF_HAND, EquipmentSlot.HEAD,
            EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final Set<Material> WATER_PLANTS = Set.of(Material.WATER, Material.BUBBLE_COLUMN, Material.KELP,
            Material.KELP_PLANT, Material.SEAGRASS, Material.TALL_SEAGRASS);
    private static final EulerAngle ARM_REST = new EulerAngle(Math.toRadians(-20), 0, Math.toRadians(-10));
    private static final EulerAngle ARM_SWING = new EulerAngle(Math.toRadians(-95), 0, Math.toRadians(-10));
    private static final EulerAngle LEFT_ARM = new EulerAngle(Math.toRadians(-15), 0, Math.toRadians(10));
    /** Size a crop starts growing from (planted, or harvested). */
    private static final float SEEDLING = 0.1f;
    /** Ticks between two spots the minion plants. */
    private static final int PLANT_GAP = 3;

    private final BambooMinions plugin;
    private final Minion minion;
    private final MinionType type;
    private final List<int[]> offsets;
    /** One per field spot (same order as {@link #offsets}); null = the spot can't be farmed right now. */
    private final Spot[] spots;
    private BlockData crop;
    private ArmorStand stand;
    /** Its text: the owner's version for the owner, the one saying whose minion it is for everyone else. */
    private OwnedHologram hologram;
    private BukkitTask armTask;
    private boolean alive;
    /** Farmland spots that only miss water, at the last look. */
    private int dry;

    private static final class Spot {
        final int index, x, y, z;
        BlockDisplay display;
        /** When the crop is fully grown (epoch millis): harvests pick grown crops first. */
        long grownAt;

        Spot(int index, int x, int y, int z) {
            this.index = index;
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

    /** @param planting just placed: it plants its field one spot after another (else the field is there, grown) */
    void spawn(boolean planting) {
        World w = minion.pos().bukkitWorld();
        if (w == null) return;
        alive = true;
        crop = cropData(type.crop());
        spawnStand(w);
        MinionsSettings s = plugin.settings();
        if (s.hologram()) {
            hologram = BambooCore.get().holograms().createOwned(plugin, minion.pos().center().add(0, s.hologramHeight(), 0),
                    minion.owner(), List.of(" "), List.of(" "), true);
        }
        rescan(!planting);
    }

    private void spawnStand(World w) {
        stand = w.spawn(standingSpot(), ArmorStand.class, a -> {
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

    /** The bottom middle of its block, or on top of what it stands in: a carpet over the water, a snow layer... */
    private Location standingSpot() {
        Location at = minion.pos().center();
        Block in = minion.pos().block();
        if (in != null) {
            BoundingBox box = in.getBoundingBox();
            if (box.getHeight() > 0 && box.getHeight() < 0.5) at.setY(box.getMaxY());
        }
        return at;
    }

    void despawn() {
        alive = false;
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
    boolean owns(Entity e) {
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

    /** @param mine what the owner reads; {@code others} what everyone else reads */
    void hologram(List<String> mine, List<String> others) {
        if (hologram != null) hologram.setLines(mine, others);
    }

    /** Farmland spots that only miss water within 4 blocks. */
    public int dry() {
        return dry;
    }

    // ------------------------------------------------------------------ the field

    /** Looks at every spot again: spots that became farmable are planted, those that can't be farmed lose their crop. */
    public void rescan() {
        rescan(false);
    }

    /** @param instant new spots get a grown crop at once (the chunk just loaded: the field was already there) */
    private void rescan(boolean instant) {
        World w = minion.pos().bukkitWorld();
        if (w == null || !alive) return;
        MinionsSettings s = plugin.settings();
        int span = s.radius() + Field.WATER_REACH;
        boolean[][] water = s.needsWater() && type.soil().contains(Material.FARMLAND) ? waterAround(w, span) : null;
        int usable = 0, dryNow = 0, planted = 0, x0 = minion.pos().x(), y = minion.pos().y(), z0 = minion.pos().z();
        for (int i = 0; i < offsets.size(); i++) {
            int dx = offsets.get(i)[0], dz = offsets.get(i)[1], x = x0 + dx, z = z0 + dz;
            boolean ok = false;
            // Never load a chunk to look at a field: a spot in an unloaded one waits for the next look.
            if (w.isChunkLoaded(x >> 4, z >> 4) && w.getBlockAt(x, y, z).getType().isAir()) {
                Material soil = w.getBlockAt(x, y - 1, z).getType();
                if (type.soil().contains(soil)) {
                    if (soil == Material.FARMLAND && water != null && !Field.wet(water, span, dx, dz)) dryNow++;
                    else ok = true;
                }
            }
            Spot spot = spots[i];
            if (ok) {
                usable++;
                if (spot == null) {
                    spot = spots[i] = new Spot(i, x, y, z);
                    if (instant) {
                        if (s.showCrops()) spot.display = spawnCrop(w, spot, 1f);
                    } else {
                        plant(spot, 1 + planted++ * PLANT_GAP);
                    }
                }
            } else if (spot != null) {
                if (spot.display != null) spot.display.remove();
                spots[i] = null;
            }
        }
        dry = dryNow;
        minion.spots(usable);
    }

    /** Which columns around the minion have water at the farmland's height or just above (the vanilla rule). */
    private boolean[][] waterAround(World w, int span) {
        boolean[][] water = new boolean[2 * span + 1][2 * span + 1];
        int x0 = minion.pos().x(), y = minion.pos().y() - 1, z0 = minion.pos().z();
        for (int dx = -span; dx <= span; dx++) {
            for (int dz = -span; dz <= span; dz++) {
                int x = x0 + dx, z = z0 + dz;
                if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
                water[dx + span][dz + span] = isWater(w.getBlockAt(x, y, z)) || isWater(w.getBlockAt(x, y + 1, z));
            }
        }
        return water;
    }

    private static boolean isWater(Block b) {
        return WATER_PLANTS.contains(b.getType()) || (b.getBlockData() instanceof Waterlogged wl && wl.isWaterlogged());
    }

    /** The minion plants a spot after {@code delay} ticks: it turns to it, and a seedling grows there. */
    private void plant(Spot spot, int delay) {
        MinionsSettings s = plugin.settings();
        spot.grownAt = System.currentTimeMillis() + (delay + 2L + s.regrowTicks()) * 50L + 500;
        plugin.tasks().later(() -> {
            World w = minion.pos().bukkitWorld();
            if (!alive || w == null || spots[spot.index] != spot) return;
            Location middle = new Location(w, spot.x + 0.5, spot.y + 0.2, spot.z + 0.5);
            if (isValid()) {
                face(middle);
                swing();
            }
            if (s.harvestParticles()) w.spawnParticle(Particle.HAPPY_VILLAGER, middle, 4, 0.25, 0.15, 0.25, 0);
            if (s.harvestVolume() > 0) w.playSound(middle, Sound.ITEM_CROP_PLANT, SoundCategory.BLOCKS, s.harvestVolume(), 1f);
            if (s.showCrops()) {
                spot.display = spawnCrop(w, spot, SEEDLING);
                grow(spot.display, s.regrowTicks());
            }
        }, delay);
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

    /** Two ticks later, when the client has the seedling: it then animates the growth instead of jumping to it. */
    private void grow(BlockDisplay d, int ticks) {
        plugin.tasks().later(() -> {
            if (!d.isValid()) return;
            d.setInterpolationDelay(0);
            d.setInterpolationDuration(ticks);
            d.setTransformation(size(1f));
        }, 2L);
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
        List<Spot> grown = new ArrayList<>();
        for (Spot s : spots) if (s != null && s.grownAt <= now) grown.add(s);
        if (grown.isEmpty()) return; // everything is still growing (just planted): nothing to show
        Spot spot = grown.get(rng.nextInt(grown.size()));
        Location middle = new Location(w, spot.x + 0.5, spot.y + 0.4, spot.z + 0.5);

        face(middle);
        swing();
        MinionsSettings s = plugin.settings();
        if (s.harvestParticles()) w.spawnParticle(Particle.BLOCK, middle, 14, 0.25, 0.2, 0.25, 0, crop);
        if (s.harvestVolume() > 0) {
            w.playSound(middle, crop.getSoundGroup().getBreakSound(), SoundCategory.BLOCKS, s.harvestVolume(), 0.9f + rng.nextFloat() * 0.2f);
        }
        BlockDisplay d = spot.display;
        if (d != null && d.isValid()) {
            d.setInterpolationDuration(0);
            d.setTransformation(size(SEEDLING));
            spot.grownAt = now + (2L + s.regrowTicks()) * 50L + 500;
            grow(d, s.regrowTicks());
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
