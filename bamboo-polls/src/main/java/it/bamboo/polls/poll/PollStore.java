package it.bamboo.polls.poll;

import it.bamboo.core.storage.AsyncWriter;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Every poll, one file each in {@code data/polls/<id>.yml}, plus {@code data/state.yml} (the next poll number). Changes
 * are saved by {@link #flush()} (every second and on shutdown); writes and deletions run on one background thread,
 * in order, so an older copy never lands after a newer one or brings back a deleted poll. Main thread only.
 */
public final class PollStore {

    private final Logger log;
    private final File folder;
    private final File stateFile;
    private final Map<Integer, Poll> polls = new TreeMap<>();
    private final Set<Integer> dirty = new HashSet<>();
    private final ExecutorService writer = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "bbPolls writer");
        t.setDaemon(true);
        return t;
    });
    private int nextId = 1;

    public PollStore(File dataFolder, Logger log) {
        this.log = log;
        File data = new File(dataFolder, "data");
        this.folder = new File(data, "polls");
        this.stateFile = new File(data, "state.yml");
    }

    public void load() {
        polls.clear();
        dirty.clear();
        int maxId = 0;
        File[] files = folder.listFiles((dir, name) -> name.endsWith(".yml"));
        if (files != null) {
            for (File f : files) {
                YamlConfiguration y = new YamlConfiguration();
                try {
                    y.load(f);
                    Poll p = PollCodec.read(y);
                    if (p == null) {
                        log.warning("data/polls/" + f.getName() + " has no poll number; it is skipped (the file is kept).");
                        continue;
                    }
                    polls.put(p.id(), p);
                    maxId = Math.max(maxId, p.id());
                } catch (Exception e) {
                    log.log(Level.SEVERE, "data/polls/" + f.getName() + " could not be read; it is skipped (the file is kept).", e);
                }
            }
        }
        int saved = stateFile.exists() ? YamlConfiguration.loadConfiguration(stateFile).getInt("next-id", 1) : 1;
        nextId = Math.max(saved, maxId + 1);
    }

    /** Every poll, oldest first. */
    public List<Poll> all() {
        return new ArrayList<>(polls.values());
    }

    public Poll get(int id) {
        return polls.get(id);
    }

    /** A new draft with the next number. Numbers are never reused, even after a deletion. */
    public Poll create(String question, String author, long now) {
        Poll p = new Poll(nextId++, question, now);
        p.author(author);
        polls.put(p.id(), p);
        markDirty(p);
        saveState();
        return p;
    }

    public void delete(Poll p) {
        polls.remove(p.id());
        dirty.remove(p.id());
        File f = file(p.id());
        submit(() -> {
            try {
                Files.deleteIfExists(f.toPath());
            } catch (IOException e) {
                log.log(Level.WARNING, "Could not delete " + f, e);
            }
        });
    }

    public void markDirty(Poll p) {
        dirty.add(p.id());
    }

    /** Writes every changed poll in the background (the text is made now, on the server thread). */
    public void flush() {
        for (int id : dirty) {
            Poll p = polls.get(id);
            if (p == null) continue;
            String text = PollCodec.write(p);
            File f = file(id);
            submit(() -> AsyncWriter.writeNow(f, text, log));
        }
        dirty.clear();
    }

    /** Shutdown: everything changed is written before this returns. */
    public void close() {
        flush();
        writer.shutdown();
        try {
            if (!writer.awaitTermination(10, TimeUnit.SECONDS)) log.warning("Poll files took too long to write.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void saveState() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("next-id", nextId);
        String text = y.saveToString();
        submit(() -> AsyncWriter.writeNow(stateFile, text, log));
    }

    private void submit(Runnable task) {
        try {
            writer.execute(task);
        } catch (RejectedExecutionException stopping) {
            task.run();
        }
    }

    private File file(int id) {
        return new File(folder, id + ".yml");
    }
}
