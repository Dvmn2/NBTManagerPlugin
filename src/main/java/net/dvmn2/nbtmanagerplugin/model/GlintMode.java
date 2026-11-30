package net.dvmn2.nbtmanagerplugin.model;

import org.jetbrains.annotations.Nullable;

/** State of the enchantment glint override. The ids are part of the protocol. */
public enum GlintMode {
    DEFAULT(0),
    ON(1),
    OFF(2);

    private final int id;

    GlintMode(int id) {
        this.id = id;
    }

    public int getId() {
        return id;
    }

    /** Returns the mode with the given wire id, or null if unknown. */
    public static @Nullable GlintMode fromId(int id) {
        for (GlintMode mode : values()) {
            if (mode.id == id) {
                return mode;
            }
        }
        return null;
    }
}
