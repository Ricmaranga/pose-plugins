package it.bamboo.polls.poll;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PollCodecTest {

    private static Poll read(String yaml) throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString(yaml);
        return PollCodec.read(y);
    }

    @Test
    void aPollReadsBackAsItWasWritten() throws Exception {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        Poll p = new Poll(7, "&eWhich &lbiome&r&e next?", 123);
        p.author("Steve");
        p.addOption("Desert", "SAND", 10);
        p.addOption("Jungle", "", 10);
        p.addOption("Snow", "head-abc", 10);
        p.choices(2);
        p.changeVote(false);
        p.showVoters(true);
        p.results(Poll.Results.AFTER_END);
        p.permission("rank.vip");
        p.rewards(true);
        p.duration(86_400_000L);
        p.start(1000);
        p.vote(a, "Alex", List.of(0, 2), 1500);
        p.vote(b, "Bob", List.of(1), 1600);
        p.markRewarded(a);

        Poll back = read(PollCodec.write(p));
        assertEquals(7, back.id());
        assertEquals(p.question(), back.question());
        assertEquals("Steve", back.author());
        assertEquals(p.options(), back.options());
        assertEquals(2, back.choices());
        assertEquals(false, back.changeVote());
        assertEquals(true, back.showVoters());
        assertEquals(Poll.Results.AFTER_END, back.results());
        assertEquals("rank.vip", back.permission());
        assertTrue(back.rewards());
        assertEquals(Poll.Status.OPEN, back.status());
        assertEquals(1000 + 86_400_000L, back.ends());
        assertEquals(List.of(0, 2), back.vote(a).choices());
        assertEquals("Bob", back.vote(b).name());
        assertTrue(back.rewarded().contains(a));
        assertEquals(List.of(p.counts()[0], p.counts()[1], p.counts()[2]), List.of(back.counts()[0], back.counts()[1], back.counts()[2]));
    }

    @Test
    void damagedEntriesAreSkippedNotThePoll() throws Exception {
        Poll p = read("""
                id: 3
                question: "Q"
                status: NONSENSE
                options:
                  - {text: "One"}
                  - {text: "Two", icon: STONE}
                votes:
                  not-a-uuid: {name: x, choices: [0]}
                  %s: {name: ok, choices: [1, 9]}
                rewarded: [nope]
                """.formatted(UUID.randomUUID()));
        assertEquals(Poll.Status.DRAFT, p.status());
        assertEquals(2, p.options().size());
        assertEquals(1, p.voters(), "the vote for a missing option keeps its valid part");
        assertEquals(1, p.counts()[1]);
        assertNull(read("question: no id"));
    }
}
