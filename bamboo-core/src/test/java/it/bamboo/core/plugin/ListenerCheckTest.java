package it.bamboo.core.plugin;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Public handlers in a public listener keep the plugin in memory after a /reload (Paper's executor cache). */
class ListenerCheckTest {

    public static class PublicHandler implements Listener {
        @EventHandler
        public void onJoin(PlayerJoinEvent e) {
        }
    }

    public static class PackagePrivateHandler implements Listener {
        @EventHandler
        void onJoin(PlayerJoinEvent e) {
        }

        public void notAHandler() {
        }
    }

    static class HiddenClass implements Listener {
        @EventHandler
        public void onJoin(PlayerJoinEvent e) {
        }
    }

    @Test
    void onlyPublicHandlersInPublicClassesLeak() {
        assertEquals(List.of(PublicHandler.class.getName() + "#onJoin"), ListenerCheck.leakingHandlers(PublicHandler.class));
        assertEquals(List.of(), ListenerCheck.leakingHandlers(PackagePrivateHandler.class));
        assertEquals(List.of(), ListenerCheck.leakingHandlers(HiddenClass.class), "Paper only caches public classes");
        assertEquals(List.of(), ListenerCheck.leakingHandlers(String.class), "not a listener");
    }

    @Test
    void bbCoreStaysOutOfMemoryAfterAReload() throws Exception {
        assertEquals(List.of(), ListenerCheck.leakingHandlers(Path.of("target", "classes")));
    }
}
