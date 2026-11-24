package it.bamboo.core.input;

import it.bamboo.core.BambooCore;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Asks a player to type something in chat (successor of Trophies' {@code ChatInputListener}).
 * <ul>
 *     <li>The typed message is hidden from public chat and handed to the callback on the main thread.</li>
 *     <li>Prompts expire after {@code chat-input.timeout-seconds}, and a cancel word ({@code cancel} by default)
 *     aborts. Without this, an admin who walked away had their next chat line silently used as input.</li>
 *     <li>Prompts are dropped when the player quits or the owning plugin disables.</li>
 * </ul>
 * Uses {@code AsyncPlayerChatEvent}, which both Spigot and Paper fire (Paper bridges it from its own chat event).
 */
public final class ChatInput implements Listener {

    private record Pending(Plugin owner, Consumer<String> onInput, Runnable onCancel, BukkitTask timeout) {
    }

    private final BambooCore core;
    private final Map<UUID, Pending> pending = new ConcurrentHashMap<>();
    // Cached because chat events arrive on async threads, where reading the live config is not safe during a reload.
    private volatile List<String> cancelWords = List.of("cancel");
    private volatile long timeoutSeconds = 60;

    public ChatInput(BambooCore core) {
        this.core = core;
        reload();
    }

    public void reload() {
        List<String> words = core.getConfig().getStringList("chat-input.cancel-words");
        cancelWords = words.isEmpty() ? List.of("cancel") : List.copyOf(words);
        timeoutSeconds = Math.max(5, core.getConfig().getLong("chat-input.timeout-seconds", 60));
    }

    /**
     * Starts a prompt. A previous prompt for the same player is cancelled first.
     *
     * @param prompt   message shown to the player (colour codes allowed); null to send nothing
     * @param onInput  receives the trimmed text, on the main thread
     * @param onCancel runs on cancel word or timeout (may be null), on the main thread
     */
    public void prompt(Plugin owner, Player player, String prompt, Consumer<String> onInput, Runnable onCancel) {
        cancel(player, false);
        if (prompt != null && !prompt.isEmpty()) core.messages().sendRaw(player, prompt);
        core.messages().send(player, "chat-input.footer");
        long seconds = timeoutSeconds;
        UUID id = player.getUniqueId();
        BukkitTask task = Bukkit.getScheduler().runTaskLater(core, () -> {
            Pending p = pending.remove(id);
            if (p == null) return;
            Player online = Bukkit.getPlayer(id);
            if (online != null) core.messages().send(online, "chat-input.timeout");
            runSafely(p.owner, p.onCancel);
        }, seconds * 20L);
        pending.put(id, new Pending(owner, onInput, onCancel, task));
    }

    /** Short form without a prompt message or cancel callback (drop-in for Trophies' {@code awaitInput}). */
    public void await(Plugin owner, Player player, Consumer<String> onInput) {
        prompt(owner, player, null, onInput, null);
    }

    public boolean hasPending(Player player) {
        return pending.containsKey(player.getUniqueId());
    }

    /** Cancels a prompt; {@code notify} runs its cancel callback. */
    public void cancel(Player player, boolean notify) {
        Pending p = pending.remove(player.getUniqueId());
        if (p == null) return;
        if (p.timeout != null) p.timeout.cancel();
        if (notify) runSafely(p.owner, p.onCancel);
    }

    /** Drops all prompts (BambooCore shutdown). */
    public void clear() {
        for (Pending p : pending.values()) if (p.timeout != null) p.timeout.cancel();
        pending.clear();
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncPlayerChatEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        Pending p = pending.remove(id);
        if (p == null) return;
        event.setCancelled(true);
        String text = event.getMessage().trim();
        boolean cancelled = false;
        for (String w : cancelWords) {
            if (w.equalsIgnoreCase(text)) {
                cancelled = true;
                break;
            }
        }
        final boolean isCancel = cancelled;
        Bukkit.getScheduler().runTask(core, () -> {
            if (p.timeout != null) p.timeout.cancel();
            if (!p.owner.isEnabled()) return;
            Player player = Bukkit.getPlayer(id);
            if (player == null) return;
            if (isCancel) {
                core.messages().send(player, "chat-input.cancelled");
                runSafely(p.owner, p.onCancel);
            } else {
                try {
                    p.onInput.accept(text);
                } catch (RuntimeException ex) {
                    p.owner.getLogger().log(java.util.logging.Level.SEVERE, "Chat input handler failed", ex);
                }
            }
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Pending p = pending.remove(event.getPlayer().getUniqueId());
        if (p != null && p.timeout != null) p.timeout.cancel();
    }

    @EventHandler
    public void onPluginDisable(PluginDisableEvent event) {
        pending.entrySet().removeIf(e -> {
            if (e.getValue().owner.equals(event.getPlugin())) {
                if (e.getValue().timeout != null) e.getValue().timeout.cancel();
                return true;
            }
            return false;
        });
    }

    private static void runSafely(Plugin owner, Runnable r) {
        if (r == null || !owner.isEnabled()) return;
        try {
            r.run();
        } catch (RuntimeException ex) {
            owner.getLogger().log(java.util.logging.Level.SEVERE, "Chat input cancel handler failed", ex);
        }
    }

    /** Lower-case helper for comparing typed text. */
    public static String normalize(String text) {
        return text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
    }

    /** True for the words that clear an optional value: {@code none}, {@code clear}, {@code default} or {@code -}. */
    public static boolean isClear(String text) {
        String s = normalize(text);
        return s.equals("none") || s.equals("clear") || s.equals("-") || s.equals("default");
    }
}
