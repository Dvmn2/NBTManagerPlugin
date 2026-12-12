package net.dvmn2.nbtmanagerplugin.model;

import org.jetbrains.annotations.Nullable;

/**
 * State of an item data component that an item type may define by default. The ids are part of the protocol.
 *
 * <p>{@link #DEFAULT} follows the item type (no override), {@link #CUSTOM} holds the values of the section and
 * {@link #REMOVED} takes away what the item type defines.
 */
public enum ComponentMode {
    DEFAULT(0),
    CUSTOM(1),
    REMOVED(2);

    private final int id;

    ComponentMode(int id) {
        this.id = id;
    }

    public int getId() {
        return id;
    }

    /** Returns the mode with the given wire id, or null if unknown. */
    public static @Nullable ComponentMode fromId(int id) {
        for (ComponentMode mode : values()) {
            if (mode.id == id) {
                return mode;
            }
        }
        return null;
    }
}
