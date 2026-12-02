package ru.dmitry.mediaportal.integration.support;

import org.skyscreamer.jsonassert.Customization;
import org.skyscreamer.jsonassert.JSONCompareMode;
import org.skyscreamer.jsonassert.comparator.CustomComparator;

import java.time.Instant;
import java.time.format.DateTimeParseException;

public final class JsonComparators {

    public static final CustomComparator ERROR_COMPARATOR = new CustomComparator(JSONCompareMode.STRICT,
            new Customization("timestamp", (actual, expected) -> isInstant(actual)));

    private JsonComparators() {
    }

    private static boolean isInstant(Object value) {
        if (!(value instanceof String timestamp)) {
            return false;
        }

        try {
            Instant.parse(timestamp);
            return true;
        } catch (DateTimeParseException exception) {
            return false;
        }
    }
}
