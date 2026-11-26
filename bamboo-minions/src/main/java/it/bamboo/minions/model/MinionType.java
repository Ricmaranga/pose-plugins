package it.bamboo.minions.model;

import it.bamboo.core.economy.Price;
import org.bukkit.Color;
import org.bukkit.Material;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * A kind of minion ({@code minions.yml} {@code types}): the crop it grows, the blocks it grows it on, what a harvest
 * gives and how it looks.
 *
 * @param crop        the block shown growing in its field (crops are shown fully grown)
 * @param soil        blocks under a field spot the minion can farm on (it never makes them: they must be there), in
 *                    minions.yml's order; only blocks its crop grows on in vanilla ({@link Growth#allowedSoil})
 * @param harvestTime multiplier on the tier's seconds (1.5 = harvests take 50% longer)
 * @param head        {@code owner} (the owner's skin), a head texture (base64) or a material worn as the head
 * @param price       the shop price of a tier 1 minion; null = not sold in the shop
 */
public record MinionType(String id, String name, Material icon, Material crop, Set<Material> soil, double harvestTime,
                         List<Drop> drops, Color color, String head, Price price) {

    public MinionType {
        soil = Collections.unmodifiableSet(new LinkedHashSet<>(soil));
        drops = List.copyOf(drops);
        harvestTime = Double.isFinite(harvestTime) ? Math.max(0.1, harvestTime) : 1;
    }

    /** How its crop grows (the vanilla rules): where in the field it plants. */
    public Growth growth() {
        return Growth.of(crop);
    }

    /** Seconds between harvests at this tier. */
    public double seconds(Tier tier) {
        return Math.max(1, tier.seconds() * harvestTime);
    }
}
