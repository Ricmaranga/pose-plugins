package it.bamboo.trophies.service;

import it.bamboo.core.BambooCore;
import it.bamboo.core.compat.ClientVersion;
import it.bamboo.trophies.BambooTrophies;
import it.bamboo.trophies.config.TrophiesSettings;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The coloured dust sphere around a player who places a trophy. Clients below {@code particles.min-client-protocol}
 * are skipped when ViaVersion can tell their version (bbCore's {@link ClientVersion}).
 */
public final class ParticleEffects {

    private static final double VIEW_DISTANCE_SQ = 50 * 50;

    private final BambooTrophies plugin;
    /** DUST since 1.20.5, REDSTONE before: resolved by name so the plugin loads on both. */
    private final Particle dust;

    public ParticleEffects(BambooTrophies plugin) {
        this.plugin = plugin;
        Particle p;
        try {
            p = Particle.valueOf("DUST");
        } catch (IllegalArgumentException e) {
            p = Particle.valueOf("REDSTONE");
        }
        this.dust = p;
    }

    public void placementEffect(Player source, Color color) {
        TrophiesSettings s = plugin.settings();
        if (!s.particlesEnabled) return;
        ClientVersion clients = BambooCore.get().clientVersion();
        Particle.DustOptions options = new Particle.DustOptions(color, 1.2F);
        new BukkitRunnable() {
            int elapsed;

            @Override
            public void run() {
                if (elapsed >= s.particleTicks || !source.isOnline()) {
                    cancel();
                    return;
                }
                elapsed += 2;
                Location center = source.getLocation().add(0, 1, 0);
                World world = center.getWorld();
                if (world == null) return;
                List<Player> viewers = new ArrayList<>();
                for (Player p : world.getPlayers()) {
                    if (p.getLocation().distanceSquared(center) > VIEW_DISTANCE_SQ) continue;
                    if (clients.isViaAvailable() && clients.protocol(p) < s.minClientProtocol) continue;
                    viewers.add(p);
                }
                if (viewers.isEmpty()) return;
                ThreadLocalRandom rnd = ThreadLocalRandom.current();
                for (int i = 0; i < s.particlesPerTick; i++) {
                    double theta = rnd.nextDouble() * 2 * Math.PI;
                    double phi = Math.acos(2 * rnd.nextDouble() - 1);
                    Location at = center.clone().add(
                            s.sphereRadius * Math.sin(phi) * Math.cos(theta),
                            s.sphereRadius * Math.sin(phi) * Math.sin(theta),
                            s.sphereRadius * Math.cos(phi));
                    for (Player v : viewers) v.spawnParticle(dust, at, 1, 0, 0, 0, 0, options);
                }
            }
        }.runTaskTimer(plugin, 0L, 2L);
    }
}
