package it.bamboo.polls.poll;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** A poll as YAML: {@code data/polls/<id>.yml}. Reading is lenient: a damaged vote is skipped, not the whole poll. */
public final class PollCodec {

    private PollCodec() {
    }

    public static String write(Poll p) {
        YamlConfiguration y = new YamlConfiguration();
        y.options().setHeader(List.of("bbPolls poll #" + p.id() + ". Written by the plugin: edit it only with the server stopped."));
        y.set("id", p.id());
        y.set("question", p.question());
        y.set("author", p.author());
        y.set("status", p.status().name());
        y.set("created", p.created());
        y.set("started", p.started());
        y.set("ends", p.ends());
        y.set("ended", p.ended());
        y.set("duration", p.duration());
        y.set("choices", p.choices());
        y.set("change-vote", p.changeVote());
        y.set("results", p.results().name());
        y.set("show-voters", p.showVoters());
        y.set("permission", p.permission());
        y.set("rewards", p.rewards());
        List<Map<String, Object>> options = new ArrayList<>();
        for (Poll.Option o : p.options()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("text", o.text());
            m.put("icon", o.icon());
            options.add(m);
        }
        y.set("options", options);
        for (Map.Entry<UUID, Poll.Vote> e : p.votes().entrySet()) {
            String path = "votes." + e.getKey();
            y.set(path + ".name", e.getValue().name());
            y.set(path + ".choices", e.getValue().choices());
            y.set(path + ".time", e.getValue().time());
        }
        List<String> rewarded = new ArrayList<>();
        for (UUID id : p.rewarded()) rewarded.add(id.toString());
        y.set("rewarded", rewarded);
        return y.saveToString();
    }

    /** @return the poll, or null when the file has no valid id */
    public static Poll read(ConfigurationSection y) {
        int id = y.getInt("id", -1);
        if (id <= 0) return null;
        Poll p = new Poll(id, y.getString("question", "?"), y.getLong("created"));
        p.author(y.getString("author", ""));
        for (Map<?, ?> m : y.getMapList("options")) {
            Object text = m.get("text"), icon = m.get("icon");
            if (text != null) p.loadOption(String.valueOf(text), icon == null ? "" : String.valueOf(icon));
        }
        Poll.Status status;
        try {
            status = Poll.Status.valueOf(y.getString("status", "DRAFT").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            status = Poll.Status.DRAFT;
        }
        p.duration(y.getLong("duration"));
        p.results(Poll.Results.parse(y.getString("results"), Poll.Results.AFTER_VOTE));
        p.permission(y.getString("permission", ""));
        p.rewards(y.getBoolean("rewards"));
        p.load(status, y.getLong("started"), y.getLong("ends"), y.getLong("ended"), y.getInt("choices", 1),
                y.getBoolean("change-vote", true), y.getBoolean("show-voters"));
        ConfigurationSection votes = y.getConfigurationSection("votes");
        if (votes != null) {
            for (String key : votes.getKeys(false)) {
                try {
                    UUID player = UUID.fromString(key);
                    ConfigurationSection v = votes.getConfigurationSection(key);
                    if (v == null) continue;
                    p.loadVote(player, new Poll.Vote(v.getString("name", ""), v.getIntegerList("choices"), v.getLong("time")));
                } catch (IllegalArgumentException ignored) {
                    // not a player id
                }
            }
        }
        for (String s : y.getStringList("rewarded")) {
            try {
                p.loadRewarded(UUID.fromString(s));
            } catch (IllegalArgumentException ignored) {
                // not a player id
            }
        }
        return p;
    }
}
