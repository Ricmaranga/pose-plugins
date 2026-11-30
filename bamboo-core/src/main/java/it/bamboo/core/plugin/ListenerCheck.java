package it.bamboo.core.plugin;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Event handlers must not be {@code public} in a public class. For those, Paper generates a class per method and
 * keeps it in {@code EventExecutor.eventExecutorMap}, a static map it never empties: after a {@code /reload} the old
 * copy of the plugin (every class, and everything it had loaded) stays in memory, one more copy per reload.
 * Package-private handlers are called through a method handle instead, which goes away with the plugin; Bukkit finds
 * and calls them all the same.
 * <p>
 * For unit tests: every Bamboo module checks its compiled classes with {@link #leakingHandlers(Path)}.
 */
public final class ListenerCheck {

    private ListenerCheck() {
    }

    /** "it.bamboo.x.FieldListener#onPlaced" for each handler Paper would keep in memory for good. */
    public static List<String> leakingHandlers(Class<?> type) {
        List<String> out = new ArrayList<>();
        if (!Listener.class.isAssignableFrom(type) || !Modifier.isPublic(type.getModifiers())) return out;
        for (Method m : type.getDeclaredMethods()) {
            if (m.isAnnotationPresent(EventHandler.class) && Modifier.isPublic(m.getModifiers())) {
                out.add(type.getName() + "#" + m.getName());
            }
        }
        return out;
    }

    /** {@link #leakingHandlers(Class)} for every class compiled into {@code classes}, e.g. {@code target/classes}. */
    public static List<String> leakingHandlers(Path classes) throws IOException {
        List<String> out = new ArrayList<>();
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        if (loader == null) loader = ListenerCheck.class.getClassLoader();
        List<Path> files;
        try (Stream<Path> walk = Files.walk(classes)) {
            files = walk.filter(f -> f.toString().endsWith(".class")).sorted().toList();
        }
        for (Path f : files) {
            String name = classes.relativize(f).toString().replace(File.separatorChar, '.');
            name = name.substring(0, name.length() - ".class".length());
            if (name.endsWith("package-info") || name.endsWith("module-info")) continue;
            try {
                out.addAll(leakingHandlers(Class.forName(name, false, loader)));
            } catch (ClassNotFoundException | LinkageError e) {
                out.add(name + " (could not be checked: " + e + ")");
            }
        }
        return out;
    }
}
