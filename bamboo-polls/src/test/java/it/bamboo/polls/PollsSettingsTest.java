package it.bamboo.polls;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PollsSettingsTest {

    private static YamlConfiguration resource(String name) throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        try (var in = new InputStreamReader(Objects.requireNonNull(PollsSettingsTest.class.getResourceAsStream(name)), StandardCharsets.UTF_8)) {
            y.load(in);
        }
        return y;
    }

    @Test
    void shippedConfigLoads() throws Exception {
        PollsSettings s = PollsSettings.load(resource("/config.yml"), Logger.getAnonymousLogger());
        assertEquals(86_400_000L, s.defaultDuration());
        assertEquals(10, s.maxOptions());
        assertTrue(s.announceStart());
        assertEquals(10, s.endingSoonMinutes());
        assertFalse(s.rewardsByDefault());
        assertEquals(0, s.rewardAmount());
        assertTrue(s.rewardCommands().isEmpty());
        assertTrue(s.remindOnJoin());
        assertEquals(3, s.joinDelaySeconds());
        assertTrue(s.joinTitle());
        assertEquals(5, s.joinList());
    }

    @Test
    void everyMessageTheCodeSendsExists() throws Exception {
        YamlConfiguration m = resource("/messages.yml");
        for (String key : List.of("poll.unknown", "poll.created", "poll.option-added", "poll.option-max", "poll.not-draft",
                "poll.need-options", "poll.started", "poll.not-open", "poll.ended-by-you", "poll.deleted",
                "vote.counted", "vote.changed", "vote.withdrawn", "vote.final", "vote.too-many", "vote.no-choice",
                "vote.unknown-option", "vote.not-open", "vote.ended", "vote.not-allowed", "reward.money", "reward.thanks",
                "announce.start", "announce.end", "announce.end-tie", "announce.end-no-votes", "announce.ending-soon",
                "announce.hover-vote", "announce.hover-results", "remind.one", "remind.many", "editor.enter-question",
                "editor.enter-option", "editor.enter-duration", "editor.enter-permission", "editor.invalid-duration",
                "editor.hold-icon", "results.header", "results.line", "results.line-top", "results.hidden", "list.header",
                "list.line", "list.empty", "voters.header", "voters.line", "voters.anonymous", "time.no-end",
                "join.top", "join.one", "join.many", "join.poll", "join.poll-no-end", "join.more", "join.hint",
                "join.bottom", "join.title", "join.subtitle-one", "join.subtitle-many")) {
            assertTrue(m.contains(key), "messages.yml is missing " + key);
        }
        assertEquals("LIME", resource("/gui.yml").getStringList("option-colors").get(0));
    }
}
