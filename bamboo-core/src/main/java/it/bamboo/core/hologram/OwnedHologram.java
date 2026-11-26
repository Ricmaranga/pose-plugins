package it.bamboo.core.hologram;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.UUID;

/**
 * A hologram that reads differently for its owner (API 8): the owner sees {@code ownerLines}, everyone else
 * {@code othersLines}, for example the same text plus "Owner: Steve". One text display shows the same text to
 * everyone who sees it, so these are two {@link Hologram}s in one place: the owner's, shown only to the owner, and the
 * others', hidden from the owner. Without an owner there is only the others' one.
 * <p>
 * Visible by default: everyone sees their version, the owner also while offline now (once they join). Not visible by
 * default: nobody sees it until {@link #show(Player)}, which shows each player the right version.
 */
public final class OwnedHologram {

    private final UUID owner;
    private final Hologram mine;
    private final Hologram others;
    private final boolean visibleByDefault;

    OwnedHologram(HologramService service, Plugin plugin, Location location, UUID owner, List<String> ownerLines,
                  List<String> othersLines, boolean visibleByDefault) {
        this.owner = owner;
        this.visibleByDefault = visibleByDefault;
        this.mine = owner == null ? null : service.create(plugin, location, ownerLines, false);
        this.others = service.create(plugin, location, othersLines, visibleByDefault);
        if (owner != null) {
            if (visibleByDefault) mine.show(owner);
            others.exclude(owner);
        }
    }

    /** The owner this was made for (null: nobody's). A different owner needs a new one. */
    public UUID owner() {
        return owner;
    }

    public boolean isVisibleByDefault() {
        return visibleByDefault;
    }

    /** New text for the owner and for everyone else; only what changed is sent. */
    public void setLines(List<String> ownerLines, List<String> othersLines) {
        if (mine != null) mine.setLines(ownerLines);
        others.setLines(othersLines);
    }

    /** Not visible by default: lets this player see it, the owner's version for the owner. */
    public void show(Player player) {
        if (player == null) return;
        if (mine != null && player.getUniqueId().equals(owner)) mine.show(player);
        else others.show(player);
    }

    public void hide(Player player) {
        if (player == null) return;
        if (mine != null) mine.hide(player);
        others.hide(player);
    }

    public void teleport(Location to) {
        if (mine != null) mine.teleport(to);
        others.teleport(to);
    }

    public void delete() {
        if (mine != null) mine.delete();
        others.delete();
    }

    public boolean isDeleted() {
        return others.isDeleted();
    }
}
