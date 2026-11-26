package it.bamboo.polls;

import it.bamboo.core.BambooCore;
import it.bamboo.core.plugin.BambooPlugin;
import it.bamboo.polls.command.PollsCommand;
import it.bamboo.polls.gui.PollsMenu;
import it.bamboo.polls.poll.Poll;
import it.bamboo.polls.poll.PollService;
import it.bamboo.polls.poll.PollStore;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.util.logging.Level;

/**
 * bbPolls: server polls. Admins prepare them in an editor and start them; everyone is told and votes in a menu that
 * shows every option's share as a bar; results are announced when a poll ends. See {@link PollService}.
 */
public final class BambooPolls extends BambooPlugin implements Listener {

    public static final String USE_PERMISSION = "bbpolls.use";
    public static final String VOTE_PERMISSION = "bbpolls.vote";
    public static final String ADMIN_PERMISSION = "bbpolls.admin";

    private PollsSettings settings;
    private PollStore store;
    private PollService service;

    @Override
    protected int requiredCoreApi() {
        return 4; // gui(), ask(), reloadAll/setAutoReload, ChatInput.isClear, SoundEffect
    }

    @Override
    protected String startupSummary() {
        int open = 0, drafts = 0;
        for (Poll p : store.all()) {
            if (p.status() == Poll.Status.OPEN) open++;
            else if (p.status() == Poll.Status.DRAFT) drafts++;
        }
        String text = open == 0 ? "no open polls" : open + (open == 1 ? " open poll" : " open polls");
        return drafts == 0 ? text : text + ", " + drafts + (drafts == 1 ? " draft" : " drafts");
    }

    @Override
    protected String adminPermission() {
        return ADMIN_PERMISSION;
    }

    @Override
    protected void onBambooEnable() {
        settings = PollsSettings.load(getConfig(), getLogger());
        store = new PollStore(getDataFolder(), getLogger());
        store.load();
        service = new PollService(this);
        service.start();
        new PollsCommand(this).register();
        getServer().getPluginManager().registerEvents(this, this);
        setAutoReload(settings.autoReload());
    }

    @Override
    protected void onBambooDisable() {
        if (service != null) service.stop();
        if (store != null) store.close();
    }

    /** config.yml, gui.yml and messages.yml were reloaded; the polls themselves are data and stay in memory. */
    @Override
    protected void onReload() {
        settings = PollsSettings.load(getConfig(), getLogger());
        refreshMenus(null);
        setAutoReload(settings.autoReload());
    }

    /** Redraws the open poll menus: those showing {@code poll}, or all of them (null). */
    public void refreshMenus(Poll poll) {
        BambooCore core = BambooCore.getOrNull();
        if (core == null) return;
        for (PollsMenu m : core.guis().openOfType(PollsMenu.class)) {
            try {
                m.onChanged(poll);
            } catch (RuntimeException e) {
                getLogger().log(Level.WARNING, "Could not redraw a poll menu", e);
            }
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (!settings.remindOnJoin()) return;
        Player p = event.getPlayer();
        tasks().later(() -> {
            if (p.isOnline()) service.welcome(p);
        }, Math.max(1, settings.joinDelaySeconds() * 20L));
    }

    public PollsSettings settings() {
        return settings;
    }

    public PollStore store() {
        return store;
    }

    public PollService service() {
        return service;
    }
}
