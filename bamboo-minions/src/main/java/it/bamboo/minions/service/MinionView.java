package it.bamboo.minions.service;

import it.bamboo.core.BambooCore;
import it.bamboo.core.hologram.OwnedHologram;
import it.bamboo.core.item.ItemBuilder;
import it.bamboo.core.item.Skulls;
import it.bamboo.minions.BambooMinions;
import it.bamboo.minions.MinionsSettings;
import it.bamboo.minions.model.Field;
import it.bamboo.minions.model.FieldPlan;
import it.bamboo.minions.model.Growth;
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
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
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
 * Crops only appear where they could grow in vanilla, on soil that is already there (it never makes farmland): see
 * {@link FieldPlan}. Melons and pumpkins are stems, each bent towards its fruit on the free spot beside it. Spots it
 * finds after it was placed are planted one by one, the minion turning to each: a seedling that grows. A harvest is
 * shown the same way: the crop (or fruit) breaks, with particles and its own sound, and grows back.
 */
public final class MinionView {

    private static final EquipmentSlot[] LOCKED = {EquipmentSlot.HAND, EquipmentSlot.OFF_HAND, EquipmentSlot.HEAD,
            EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final Set<Material> WATER_PLANTS = Set.of(Material.WATER, Material.BUBBLE_COLUMN, Material.KELP,
            Material.KELP_PLANT, Material.SEAGRASS, Material.TALL_SEAGRASS);
    private static final BlockFace[] SIDES = {BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST};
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
    private final Growth growth;
    private final List<int[]> offsets;
    /** One per field spot (same order as {@link #offsets}); null = nothing grows there right now. */
    private final Spot[] spots;
    /** The crop as it looks grown; for melons and pumpkins the stem before it has a fruit. */
    private BlockData crop;
    /** Melons and pumpkins: the fruit, and the stem once it is bent towards one. */
    private BlockData fruit;
    private Material attachedStem;
    private ArmorStand stand;
    /** Its text: the owner's version for the owner, the one saying whose minion it is for everyone else. */
    private OwnedHologram hologram;
    private BukkitTask armTask;
    private boolean alive;
    /** At the last look: spots that only miss water, and spots that only miss room ({@link FieldPlan}). */
    private int dry, cramped;

    /** A crop, or a stem with (or without) room for its fruit on the spot at fx, fz. */
    private static final class Spot {
        final int index, x, y, z;
        /** The stem's fruit spot; -1 for a crop, or for a stem with no room for a fruit. */
        final int fruit, fx, fz;
        /** It gives harvests: a crop, or a stem with room for its fruit. */
        final boolean harvests;
        BlockDisplay display, fruitDisplay;
        /** When it is grown (epoch millis): harvests pick grown crops first. */
        long grownAt;

        Spot(int index, int x, int y, int z, int fruit, int fx, int fz, boolean harvests) {
            this.index = index;
            this.x = x;
            this.y = y;
            this.z = z;
            this.fruit = fruit;
            this.fx = fx;
            this.fz = fz;
            this.harvests = harvests;
            this.grownAt = harvests ? 0 : Long.MAX_VALUE;
        }

        void remove() {
            if (display != null) display.remove();
            if (fruitDisplay != null) fruitDisplay.remove();
        }
    }

    MinionView(BambooMinions plugin, Minion minion, MinionType type) {
        this.plugin = plugin;
        this.minion = minion;
        this.type = type;
        this.growth = type.growth();
        this.offsets = Field.offsets(plugin.settings().radius());
        this.spots = new Spot[offsets.size()];
    }

    // ------------------------------------------------------------------ lifecycle

    /** @param planting just placed: it plants its field one spot after another (else the field is there, grown) */
    void spawn(boolean planting) {
        World w = minion.pos().bukkitWorld();
        if (w == null) return;
        alive = true;
        if (growth == Growth.STEM) {
            crop = cropData(Growth.stem(type.crop()));
            fruit = Growth.fruit(type.crop()).createBlockData();
            attachedStem = Growth.attachedStem(type.crop());
        } else {
            crop = cropData(type.crop());
        }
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
            if (spots[i] != null) spots[i].remove();
            spots[i] = null;
        }
        if (hologram != null) hologram.delete();
        hologram = null;
    }

    /** Whether the entity is this minion's armour stand or one of its crops. */
    boolean owns(Entity e) {
        if (stand != null && stand.getUniqueId().equals(e.getUniqueId())) return true;
        for (Spot s : spots) {
            if (s == null) continue;
            if (s.display != null && s.display.getUniqueId().equals(e.getUniqueId())) return true;
            if (s.fruitDisplay != null && s.fruitDisplay.getUniqueId().equals(e.getUniqueId())) return true;
        }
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

    /** Spots that only miss water, at the last look (farmland without water within 4 blocks, dry sugar cane). */
    public int dry() {
        return dry;
    }

    /** Spots that only miss room, at the last look (a stem with no free spot beside it, a cactus next to a block). */
    public int cramped() {
        return cramped;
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
        FieldPlan plan = FieldPlan.of(growth, type.soil(), s.needsWater(), s.radius(), ground(w, s));
        int planted = 0, x0 = minion.pos().x(), y = minion.pos().y(), z0 = minion.pos().z();
        for (int i = 0; i < offsets.size(); i++) {
            int want = plan.at(i), fruitAt = Math.max(FieldPlan.PLANT, want);
            Spot spot = spots[i];
            if (spot != null && (want == FieldPlan.NOTHING || spot.fruit != fruitAt)) {
                spot.remove();
                spots[i] = spot = null;
            }
            if (want == FieldPlan.NOTHING || spot != null) continue;
            int x = x0 + offsets.get(i)[0], z = z0 + offsets.get(i)[1];
            int fx = fruitAt >= 0 ? x0 + offsets.get(fruitAt)[0] : x, fz = fruitAt >= 0 ? z0 + offsets.get(fruitAt)[1] : z;
            spot = spots[i] = new Spot(i, x, y, z, fruitAt, fx, fz, growth != Growth.STEM || fruitAt >= 0);
            if (instant) showGrown(w, spot);
            else plant(spot, 1 + planted++ * PLANT_GAP);
        }
        dry = plan.dry();
        cramped = plan.cramped();
        minion.spots(plan.usable());
    }

    /** What is at every spot, for the plan: only what this crop's rules look at. */
    private FieldPlan.Ground[] ground(World w, MinionsSettings s) {
        int radius = s.radius(), span = radius + Field.WATER_REACH, near = radius + 1;
        boolean farmland = s.needsWater() && growth.wantsWetFarmland() && type.soil().contains(Material.FARMLAND);
        boolean cane = s.needsWater() && growth == Growth.CANE, cactus = growth == Growth.CACTUS;
        boolean[][] wet = farmland ? water(w, span, true) : null, beside = cane ? water(w, near, false) : null;
        int x0 = minion.pos().x(), y = minion.pos().y(), z0 = minion.pos().z();
        FieldPlan.Ground[] out = new FieldPlan.Ground[offsets.size()];
        for (int i = 0; i < out.length; i++) {
            int dx = offsets.get(i)[0], dz = offsets.get(i)[1], x = x0 + dx, z = z0 + dz;
            // Never load a chunk to look at a field: a spot in an unloaded one waits for the next look.
            if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
            Block spot = w.getBlockAt(x, y, z);
            out[i] = new FieldPlan.Ground(spot.getType().isAir(), w.getBlockAt(x, y - 1, z).getType(),
                    wet != null && Field.wet(wet, span, dx, dz), beside != null && Field.beside(beside, near, dx, dz),
                    cactus && blockBeside(w, spot));
        }
        return out;
    }

    /**
     * Which columns around the minion have water at the soil's height. {@code above}: or one higher (what keeps
     * farmland wet), else frosted ice counts too (what sugar cane takes for water).
     */
    private boolean[][] water(World w, int span, boolean above) {
        boolean[][] water = new boolean[2 * span + 1][2 * span + 1];
        int x0 = minion.pos().x(), y = minion.pos().y() - 1, z0 = minion.pos().z();
        for (int dx = -span; dx <= span; dx++) {
            for (int dz = -span; dz <= span; dz++) {
                int x = x0 + dx, z = z0 + dz;
                if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
                Block b = w.getBlockAt(x, y, z);
                water[dx + span][dz + span] = isWater(b)
                        || (above ? isWater(w.getBlockAt(x, y + 1, z)) : b.getType() == Material.FROSTED_ICE);
            }
        }
        return water;
    }

    private static boolean isWater(Block b) {
        return WATER_PLANTS.contains(b.getType()) || (b.getBlockData() instanceof Waterlogged wl && wl.isWaterlogged());
    }

    /** A solid block (or lava) right next to the spot: a cactus there would break. */
    private static boolean blockBeside(World w, Block spot) {
        for (BlockFace f : SIDES) {
            int x = spot.getX() + f.getModX(), z = spot.getZ() + f.getModZ();
            if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
            Material m = w.getBlockAt(x, spot.getY(), z).getType();
            if (m.isSolid() || m == Material.LAVA) return true;
        }
        return false;
    }

    /** The chunk just loaded: the field is shown as it was, grown. */
    private void showGrown(World w, Spot spot) {
        if (!plugin.settings().showCrops()) return;
        spot.display = spawnBlock(w, spot.x, spot.z, spot.fruit >= 0 ? attached(spot) : crop, 1f);
        if (spot.fruit >= 0) spot.fruitDisplay = spawnBlock(w, spot.fx, spot.fz, fruit, 1f);
    }

    /**
     * The minion plants a spot after {@code delay} ticks: it turns to it, and a seedling grows there. A stem then puts
     * out its fruit: it bends towards the spot beside it, where the fruit grows.
     */
    private void plant(Spot spot, int delay) {
        MinionsSettings s = plugin.settings();
        int regrow = s.regrowTicks();
        if (spot.harvests) {
            long ticks = delay + 2L + regrow + (spot.fruit >= 0 ? 2L + regrow : 0);
            spot.grownAt = System.currentTimeMillis() + ticks * 50L + 500;
        }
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
            if (!s.showCrops()) return;
            spot.display = spawnBlock(w, spot.x, spot.z, crop, SEEDLING);
            grow(spot.display, regrow);
            if (spot.fruit >= 0) plugin.tasks().later(() -> putOutFruit(spot), regrow + 2L);
        }, delay);
    }

    /** A grown stem bends towards the spot beside it, and its fruit grows there. */
    private void putOutFruit(Spot spot) {
        World w = minion.pos().bukkitWorld();
        if (!alive || w == null || spots[spot.index] != spot) return;
        if (spot.display != null && spot.display.isValid()) spot.display.setBlock(attached(spot));
        spot.fruitDisplay = spawnBlock(w, spot.fx, spot.fz, fruit, SEEDLING);
        grow(spot.fruitDisplay, plugin.settings().regrowTicks());
    }

    /** The stem bent towards its fruit. */
    private BlockData attached(Spot spot) {
        BlockData data = attachedStem.createBlockData();
        if (data instanceof Directional d) {
            int dx = spot.fx - spot.x, dz = spot.fz - spot.z;
            d.setFacing(dx > 0 ? BlockFace.EAST : dx < 0 ? BlockFace.WEST : dz > 0 ? BlockFace.SOUTH : BlockFace.NORTH);
        }
        return data;
    }

    private BlockDisplay spawnBlock(World w, int x, int z, BlockData data, float scale) {
        return w.spawn(new Location(w, x, minion.pos().y(), z), BlockDisplay.class, d -> {
            d.setPersistent(false);
            d.setBlock(data);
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

    /** Shows one harvest on a grown crop of the field (for melons and pumpkins: on a fruit). */
    void harvest(RandomGenerator rng) {
        World w = minion.pos().bukkitWorld();
        if (w == null || !isValid()) return;
        long now = System.currentTimeMillis();
        List<Spot> grown = new ArrayList<>();
        for (Spot s : spots) if (s != null && s.grownAt <= now) grown.add(s);
        if (grown.isEmpty()) return; // everything is still growing (just planted): nothing to show
        Spot spot = grown.get(rng.nextInt(grown.size()));
        boolean onFruit = spot.fruit >= 0;
        BlockData what = onFruit ? fruit : crop;
        Location middle = new Location(w, (onFruit ? spot.fx : spot.x) + 0.5, spot.y + 0.4, (onFruit ? spot.fz : spot.z) + 0.5);

        face(middle);
        swing();
        MinionsSettings s = plugin.settings();
        if (s.harvestParticles()) w.spawnParticle(Particle.BLOCK, middle, 14, 0.25, 0.2, 0.25, 0, what);
        if (s.harvestVolume() > 0) {
            w.playSound(middle, what.getSoundGroup().getBreakSound(), SoundCategory.BLOCKS, s.harvestVolume(), 0.9f + rng.nextFloat() * 0.2f);
        }
        spot.grownAt = now + (2L + s.regrowTicks()) * 50L + 500;
        BlockDisplay d = onFruit ? spot.fruitDisplay : spot.display;
        if (d != null && d.isValid()) {
            d.setInterpolationDuration(0);
            d.setTransformation(size(SEEDLING));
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
