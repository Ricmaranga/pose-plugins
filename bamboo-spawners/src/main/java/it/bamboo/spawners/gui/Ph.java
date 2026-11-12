package it.bamboo.spawners.gui;

import java.util.ArrayList;
import java.util.List;

/** Small builder for {@code "key", value} placeholder pairs. */
public final class Ph {

    private final List<Object> pairs = new ArrayList<>();

    public static Ph of() {
        return new Ph();
    }

    public Ph put(String key, Object value) {
        pairs.add(key);
        pairs.add(value == null ? "" : value);
        return this;
    }

    public Ph putAll(Ph other) {
        pairs.addAll(other.pairs);
        return this;
    }

    public Object[] array() {
        return pairs.toArray();
    }
}
