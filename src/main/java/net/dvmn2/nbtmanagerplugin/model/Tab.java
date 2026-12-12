package net.dvmn2.nbtmanagerplugin.model;

import net.dvmn2.nbtmanagerplugin.Permissions;

/** Editor tabs. The bit position is part of the plugin-mod protocol; never reorder. */
public enum Tab {
    GENERAL(0, Permissions.EDIT_GENERAL),
    LORE(1, Permissions.EDIT_LORE),
    ENCHANTMENTS(2, Permissions.EDIT_ENCHANTMENTS),
    ATTRIBUTES(3, Permissions.EDIT_ATTRIBUTES),
    TOOLTIP(4, Permissions.EDIT_TOOLTIP),
    DATA(5, Permissions.EDIT_DATA),
    SPECIAL(6, Permissions.EDIT_SPECIAL),
    EQUIPMENT(7, Permissions.EDIT_EQUIPMENT),
    FOOD(8, Permissions.EDIT_FOOD),
    WEAPON(9, Permissions.EDIT_WEAPON);

    private static final int ALL_MASK = (1 << values().length) - 1;

    private final int bit;
    private final String permission;

    Tab(int bit, String permission) {
        this.bit = bit;
        this.permission = permission;
    }

    /** Returns the bit mask with every tab set. */
    public static int getAllMask() {
        return ALL_MASK;
    }

    public int getMask() {
        return 1 << bit;
    }

    public String getPermission() {
        return permission;
    }

    /** Returns true if this tab's bit is set in the mask. */
    public boolean isIn(int mask) {
        return (mask & getMask()) != 0;
    }
}
