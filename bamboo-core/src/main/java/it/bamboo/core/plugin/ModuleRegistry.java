package it.bamboo.core.plugin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** The Bamboo plugins currently enabled on this server (shown by {@code /bbcore modules}). */
public final class ModuleRegistry {

    private final List<BambooPlugin> modules = new CopyOnWriteArrayList<>();

    void register(BambooPlugin plugin) {
        if (!modules.contains(plugin)) modules.add(plugin);
    }

    void unregister(BambooPlugin plugin) {
        modules.remove(plugin);
    }

    public List<BambooPlugin> all() {
        return Collections.unmodifiableList(new ArrayList<>(modules));
    }

    /** @return the enabled Bamboo plugin with this name (case-insensitive), or null. */
    public BambooPlugin get(String name) {
        for (BambooPlugin p : modules) if (p.getName().equalsIgnoreCase(name)) return p;
        return null;
    }
}
