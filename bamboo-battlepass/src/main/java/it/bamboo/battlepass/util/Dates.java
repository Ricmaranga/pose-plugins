package it.bamboo.battlepass.util;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/**
 * Pass start/end dates as admins write them: {@code 2026-12-01} (midnight) or {@code 2026-12-01 18:00}
 * ({@code T} instead of the space works too), in the zone set by {@code timezone} in config.yml.
 */
public final class Dates {

    private static final DateTimeFormatter WITH_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private Dates() {
    }

    /** @return the instant, or null for blank or unreadable text */
    public static Instant parse(String text, ZoneId zone) {
        if (text == null || text.isBlank()) return null;
        String t = text.trim().replace('T', ' ');
        try {
            if (t.length() <= 10) return LocalDate.parse(t).atStartOfDay(zone).toInstant();
            if (t.length() > 16) t = t.substring(0, 16); // ignore seconds
            return LocalDateTime.parse(t, WITH_TIME).atZone(zone).toInstant();
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /** {@code yyyy-MM-dd HH:mm} in {@code zone}, or null. */
    public static String format(Instant instant, ZoneId zone) {
        return instant == null ? null : WITH_TIME.format(instant.atZone(zone));
    }

    /** Zone id from config; blank or invalid means the server's zone. */
    public static ZoneId zone(String id) {
        if (id == null || id.isBlank()) return ZoneId.systemDefault();
        try {
            return ZoneId.of(id.trim());
        } catch (RuntimeException e) {
            return ZoneId.systemDefault();
        }
    }
}
