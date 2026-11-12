package it.bamboo.spawners.gui.admin;

import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.PaginatedGui;
import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.service.Names;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/** Lists every mob allowed by {@code entities.allowed/blocked} and returns the admin's choice. */
public final class EntityPickerMenu extends PaginatedGui<BambooSpawners, EntityType> {

    private final Consumer<EntityType> onPick;
    private final Runnable onBack;

    public EntityPickerMenu(BambooSpawners plugin, Player viewer, Consumer<EntityType> onPick, Runnable onBack) {
        super(plugin, viewer, "&8Pick a mob", 6, 0);
        this.onPick = onPick;
        this.onBack = onBack;
    }

    @Override
    protected List<EntityType> entries() {
        List<EntityType> list = new ArrayList<>();
        for (EntityType t : EntityType.values()) if (plugin.settings().isAllowed(t)) list.add(t);
        list.sort(Comparator.comparing(EntityType::name));
        return list;
    }

    @Override
    protected GuiButton entryButton(EntityType type, int slot) {
        return GuiButton.builder().material(Names.eggOf(type)).name("&e" + plugin.names().entity(type))
                .lore("&7" + type.name(), "", "&eClick to choose").slot(slot)
                .onLeft(e -> {
                    close();
                    onPick.accept(type);
                }).build();
    }

    @Override
    protected void decorate() {
        setButton(GuiButton.backButton(inventory.getSize() - 9, e -> {
            close();
            if (onBack != null) onBack.run();
        }));
    }
}
