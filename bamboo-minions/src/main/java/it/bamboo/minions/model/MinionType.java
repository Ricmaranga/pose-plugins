package it.bamboo.minions.model;

import it.bamboo.core.economy.Price;
import org.bukkit.Color;
import org.bukkit.Material;

import java.util.List;
import java.util.Set;

/**
 * A kind of minion ({@code minions.yml} {@code types}): the crop it grows, the blocks it grows it on, what a harvest
 * gives and how it looks.
 *
 * @param crop        the block shown growing in its field (crops are shown fully grown)
 * @param soil        blocks under a field spot the minion can farm on
 * @param till        dirt and grass in its field are turned into farmland when it works them
 * @param harvestTime multiplier on the tier's seconds (1.5 = harvests take 50% longer)
 * @param head        {@code owner} (the owner's skin), a head texture (base64) or a material worn as the head
 * @param price       the shop price of a tier 1 minion; null = not sold in the shop
 */
public record MinionType(String id, String name, Material icon, Material crop, Set<Material> soil, boolean till,
                         double harvestTime, List<Drop> drops, Color color, String head, Price price) {

    public MinionType {
        soil = Set.copyOf(soil);
        drops = List.copyOf(drops);
        harvestTime = Double.isFinite(harvestTime) ? Math.max(0.1, harvestTime) : 1;
    }

    /** Seconds between harvests at this tier. */
    public double seconds(Tier tier) {
        return Math.max(1, tier.seconds() * harvestTime);
    }
}
