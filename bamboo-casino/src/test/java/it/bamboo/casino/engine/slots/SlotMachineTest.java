package it.bamboo.casino.engine.slots;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.SplittableRandom;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SlotMachineTest {

    private static SlotSymbol sym(String id, int weight, Map<Integer, Double> pays, boolean wild, boolean scatter, int reels) {
        int[] w = new int[reels];
        java.util.Arrays.fill(w, weight);
        return new SlotSymbol(id, "STONE", id, w, new TreeMap<>(pays), wild, scatter, 0);
    }

    /** a=0, b=1, wild=2, scatter=3 on 5 reels with one middle line. */
    private static SlotMachine fiveReel() {
        return new SlotMachine("t", 5, List.of(new int[]{1, 1, 1, 1, 1}), List.of(
                sym("a", 10, Map.of(3, 1.0, 5, 10.0), false, false, 5),
                sym("b", 10, Map.of(3, 2.0), false, false, 5),
                sym("w", 10, Map.of(3, 5.0), true, false, 5),
                sym("s", 10, Map.of(3, 4.0), false, true, 5)), null);
    }

    @Test
    void countsMatchingSymbolsFromTheLeftOnly() {
        SlotMachine m = fiveReel();
        assertEquals(1.0, m.evaluateLine(0, new int[]{0, 0, 0, 1, 1}).multiplier());
        assertNull(m.evaluateLine(0, new int[]{1, 0, 0, 0, 0}), "a run must start on the first reel");
        // count 4 has no entry: the closest lower one (3) is used
        assertEquals(1.0, m.evaluateLine(0, new int[]{0, 0, 0, 0, 1}).multiplier());
        assertEquals(10.0, m.evaluateLine(0, new int[]{0, 0, 0, 0, 0}).multiplier());
    }

    @Test
    void wildSubstitutesAndPaysOnItsOwnWhenWorthMore() {
        SlotMachine m = fiveReel();
        SlotMachine.LineWin w = m.evaluateLine(0, new int[]{2, 0, 2, 0, 0});
        assertEquals(0, w.symbol());
        assertEquals(5, w.count());
        assertEquals(10.0, w.multiplier());
        // three wilds then b: wilds alone pay 5, "b x4" pays 2 -> wilds win
        SlotMachine.LineWin x = m.evaluateLine(0, new int[]{2, 2, 2, 1, 0});
        assertEquals(2, x.symbol());
        assertEquals(5.0, x.multiplier());
    }

    @Test
    void wildNeverStandsInForTheScatter() {
        SlotMachine m = fiveReel();
        assertNull(m.evaluateLine(0, new int[]{3, 3, 2, 3, 3}));
    }

    @Test
    void scatterPaysAnywhere() {
        SlotMachine m = fiveReel();
        int[][] grid = {{3, 1, 0}, {0, 1, 3}, {1, 0, 1}, {0, 3, 1}, {1, 0, 0}};
        SlotMachine.Evaluation e = m.evaluate(grid);
        assertNotNull(e.scatter());
        assertEquals(3, e.scatter().count());
        assertEquals(4.0, e.scatter().multiplier());
    }

    @Test
    void rejectsBrokenDefinitions() {
        assertThrows(IllegalArgumentException.class, () -> new SlotMachine("x", 4, List.of(new int[]{1, 1, 1, 1}),
                List.of(sym("a", 1, Map.of(), false, false, 4), sym("b", 1, Map.of(), false, false, 4)), null));
        assertThrows(IllegalArgumentException.class, () -> new SlotMachine("x", 3, List.of(new int[]{1, 1, 3}),
                List.of(sym("a", 1, Map.of(), false, false, 3), sym("b", 1, Map.of(), false, false, 3)), null));
        assertThrows(IllegalArgumentException.class, () -> new SlotMachine("x", 3, List.of(new int[]{1, 1, 1}),
                List.of(sym("a", 1, Map.of(), true, false, 3), sym("b", 1, Map.of(), true, false, 3)), null));
    }

    @Test
    void exactRtpMatchesASimulation() {
        SlotMachine m = fiveReel();
        double exact = SlotMath.analyse(m).rtp();
        SplittableRandom rng = new SplittableRandom(42);
        double paid = 0;
        int spins = 400_000;
        for (int i = 0; i < spins; i++) paid += m.evaluate(m.spin(rng)).multiplier();
        assertEquals(exact, paid / spins, exact * 0.03);
    }

    @Test
    void shippedMachinesLoadAndKeepAHouseEdge() throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        try (var in = new InputStreamReader(Objects.requireNonNull(getClass().getResourceAsStream("/slots.yml")), StandardCharsets.UTF_8)) {
            y.load(in);
        }
        ConfigurationSection machines = y.getConfigurationSection("machines");
        assertNotNull(machines);
        assertEquals(3, machines.getKeys(false).size());
        for (String id : machines.getKeys(false)) {
            SlotMachine m = SlotCodec.parse(id, Objects.requireNonNull(machines.getConfigurationSection(id)));
            SlotMath.Report r = SlotMath.analyse(m);
            double withJackpot = r.rtp() + (m.jackpot() == null ? 0 : m.jackpot().contribution());
            System.out.printf("%s: rtp %.4f (lines %.4f, scatter %.4f), jackpot 1 in %.0f%n",
                    id, withJackpot, r.lineRtp(), r.scatterRtp(), r.spinsPerJackpot());
            assertTrue(withJackpot > 0.90 && withJackpot < 0.99, id + " RTP " + withJackpot);
        }
    }

    @Test
    void jackpotLineIsFlagged() {
        SlotMachine m = new SlotMachine("j", 3, List.of(new int[]{1, 1, 1}), List.of(
                sym("blank", 10, Map.of(), false, false, 3),
                sym("seven", 1, Map.of(3, 100.0), false, false, 3)), new SlotMachine.Jackpot(1, 3, 1000, 0.01));
        assertTrue(m.evaluate(new int[][]{{0, 1, 0}, {0, 1, 0}, {0, 1, 0}}).jackpot());
        assertFalse(m.evaluate(new int[][]{{1, 0, 0}, {0, 1, 0}, {0, 1, 0}}).jackpot());
        assertTrue(SlotMath.analyse(m).jackpotChance() > 0);
    }
}
