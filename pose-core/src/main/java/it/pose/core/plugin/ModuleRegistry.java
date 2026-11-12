package it.pose.core.plugin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** The Pose plugins currently enabled on this server (shown by {@code /posecore modules}). */
public final class ModuleRegistry {

    private final List<PosePlugin> modules = new CopyOnWriteArrayList<>();

    void register(PosePlugin plugin) {
        if (!modules.contains(plugin)) modules.add(plugin);
    }

    void unregister(PosePlugin plugin) {
        modules.remove(plugin);
    }

    public List<PosePlugin> all() {
        return Collections.unmodifiableList(new ArrayList<>(modules));
    }

    /** @return the enabled Pose plugin with this name (case-insensitive), or null. */
    public PosePlugin get(String name) {
        for (PosePlugin p : modules) if (p.getName().equalsIgnoreCase(name)) return p;
        return null;
    }
}
