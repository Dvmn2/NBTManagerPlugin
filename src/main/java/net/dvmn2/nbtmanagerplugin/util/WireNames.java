package net.dvmn2.nbtmanagerplugin.util;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/** Converts enum constants to the lowercase names used on the wire and back. */
public final class WireNames {

    private WireNames() {
    }

    /** Returns the lowercase wire name of a constant. */
    public static String toWire(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    /**
     * Returns the constant with the given wire name.
     *
     * @return the constant, or null if the name is unknown
     */
    public static <E extends Enum<E>> @Nullable E fromWire(Class<E> type, String name) {
        try {
            return Enum.valueOf(type, name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
