package it.bamboo.battlepass;

import it.bamboo.core.plugin.ListenerCheck;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** No event handler keeps this plugin in memory after a /reload (see {@link ListenerCheck}). */
class ReloadSafetyTest {

    @Test
    void noEventHandlerIsPublic() throws Exception {
        assertEquals(List.of(), ListenerCheck.leakingHandlers(Path.of("target", "classes")));
    }
}
