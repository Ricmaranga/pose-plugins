package it.bamboo.trophies.model;

import org.bukkit.Color;
import org.bukkit.Material;

import java.util.ArrayList;
import java.util.List;

/** One trophy as defined in {@code trophies.yml}. Edited in place by the admin editor, then saved. */
public final class Trophy {

    /** Whether a player must unlock the trophy before placing it. */
    public enum PlacementMode {
        UNLOCK_REQUIRED,
        ALWAYS_PLACEABLE
    }

    private final String id;
    private String name;
    private int slot;
    private Material material;
    private List<String> lore;
    private String customHeadTexture;
    private Color particleColor;
    private PlacementMode placementMode;
    private Material lockedMaterial;

    public Trophy(String id, String name, int slot, Material material, List<String> lore, String customHeadTexture,
                  Color particleColor, PlacementMode placementMode, Material lockedMaterial) {
        this.id = id;
        this.name = name;
        this.slot = slot;
        this.material = material == null ? Material.GOLD_BLOCK : material;
        this.lore = lore == null ? new ArrayList<>() : new ArrayList<>(lore);
        this.customHeadTexture = customHeadTexture;
        this.particleColor = particleColor == null ? Color.YELLOW : particleColor;
        this.placementMode = placementMode == null ? PlacementMode.UNLOCK_REQUIRED : placementMode;
        this.lockedMaterial = lockedMaterial;
    }

    public static Trophy createDefault(String id) {
        return new Trophy(id, "&eTrophy " + id, 0, Material.GOLD_BLOCK, new ArrayList<>(), null, Color.YELLOW,
                PlacementMode.UNLOCK_REQUIRED, null);
    }

    public String id() {
        return id;
    }

    public String name() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public int slot() {
        return slot;
    }

    public void setSlot(int slot) {
        this.slot = slot;
    }

    public Material material() {
        return material;
    }

    public void setMaterial(Material material) {
        if (material != null) this.material = material;
    }

    public List<String> lore() {
        return List.copyOf(lore);
    }

    public void setLore(List<String> lore) {
        this.lore = lore == null ? new ArrayList<>() : new ArrayList<>(lore);
    }

    public String customHeadTexture() {
        return customHeadTexture;
    }

    public void setCustomHeadTexture(String texture) {
        this.customHeadTexture = texture == null || texture.isBlank() ? null : texture;
    }

    public boolean hasCustomHead() {
        return customHeadTexture != null && !customHeadTexture.isEmpty();
    }

    public Color particleColor() {
        return particleColor;
    }

    public void setParticleColor(Color color) {
        if (color != null) this.particleColor = color;
    }

    public PlacementMode placementMode() {
        return placementMode;
    }

    public void setPlacementMode(PlacementMode mode) {
        if (mode != null) this.placementMode = mode;
    }

    /** The trophy's own locked block, or null to use the config default. */
    public Material lockedMaterial() {
        return lockedMaterial;
    }

    public void setLockedMaterial(Material lockedMaterial) {
        this.lockedMaterial = lockedMaterial;
    }
}
