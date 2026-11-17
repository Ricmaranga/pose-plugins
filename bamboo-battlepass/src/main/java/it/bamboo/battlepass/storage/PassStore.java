package it.bamboo.battlepass.storage;

import it.bamboo.battlepass.BambooBattlepass;
import it.bamboo.battlepass.model.Pass;
import it.bamboo.core.config.YamlFile;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Every pass, kept in memory and written to {@code passes.yml} in the background after every change.
 * Main thread only.
 */
public final class PassStore {

    private final BambooBattlepass plugin;
    private final YamlFile file;
    private final Map<String, Pass> passes = new LinkedHashMap<>();

    public PassStore(BambooBattlepass plugin) {
        this.plugin = plugin;
        // Not auto-updated: admins delete passes and rewards on purpose, they must never come back.
        this.file = new YamlFile(plugin, "passes.yml", false);
        load();
    }

    /** Re-reads passes.yml (on a YAML error the previous passes stay loaded). */
    public void load() {
        file.reload();
        passes.clear();
        passes.putAll(PassCodec.read(file.get(), plugin.settings().zone(), plugin.getLogger()));
        plugin.getLogger().info("Loaded " + passes.size() + " battle pass" + (passes.size() == 1 ? "" : "es") + ".");
    }

    private void save() {
        PassCodec.write(file.get(), passes.values(), plugin.settings().zone());
        file.saveAsync();
    }

    /** Exact id first, then case-insensitive. */
    public Pass get(String id) {
        if (id == null) return null;
        Pass p = passes.get(id);
        if (p != null) return p;
        for (Pass candidate : passes.values()) if (candidate.id().equalsIgnoreCase(id.trim())) return candidate;
        return null;
    }

    public Collection<Pass> all() {
        return Collections.unmodifiableCollection(passes.values());
    }

    public List<String> ids() {
        return new ArrayList<>(passes.keySet());
    }

    /** Passes that give XP right now. */
    public List<Pass> active(Instant now) {
        List<Pass> out = new ArrayList<>();
        for (Pass p : passes.values()) if (p.status(now) == Pass.Status.ACTIVE) out.add(p);
        return out;
    }

    /** Passes players can open: active ones, plus ended ones while {@code claims-after-end} is on. */
    public List<Pass> visible(Instant now) {
        List<Pass> out = new ArrayList<>();
        for (Pass p : passes.values()) if (isVisible(p, now)) out.add(p);
        return out;
    }

    public boolean isVisible(Pass p, Instant now) {
        Pass.Status s = p.status(now);
        return s == Pass.Status.ACTIVE || (s == Pass.Status.ENDED && plugin.settings().claimsAfterEnd());
    }

    /** Adds or replaces a pass and saves. */
    public void put(Pass pass) {
        passes.put(pass.id(), pass);
        save();
    }

    /** Saves after a pass was edited in place. */
    public void changed(Pass pass) {
        if (passes.get(pass.id()) == pass) save();
        else put(pass);
    }

    public void delete(String id) {
        if (passes.remove(id) != null) save();
    }
}
