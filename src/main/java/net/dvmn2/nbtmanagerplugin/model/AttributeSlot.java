package net.dvmn2.nbtmanagerplugin.model;

import org.bukkit.inventory.EquipmentSlotGroup;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/** Equipment slot group an attribute modifier applies to. The lowercase names are part of the protocol. */
public enum AttributeSlot {
    ANY(EquipmentSlotGroup.ANY),
    MAINHAND(EquipmentSlotGroup.MAINHAND),
    OFFHAND(EquipmentSlotGroup.OFFHAND),
    HAND(EquipmentSlotGroup.HAND),
    FEET(EquipmentSlotGroup.FEET),
    LEGS(EquipmentSlotGroup.LEGS),
    CHEST(EquipmentSlotGroup.CHEST),
    HEAD(EquipmentSlotGroup.HEAD),
    ARMOR(EquipmentSlotGroup.ARMOR);

    private final EquipmentSlotGroup bukkit;

    AttributeSlot(EquipmentSlotGroup bukkit) {
        this.bukkit = bukkit;
    }

    public String getWireName() {
        return name().toLowerCase(Locale.ROOT);
    }

    public EquipmentSlotGroup toBukkit() {
        return bukkit;
    }

    /** Returns the slot with the given wire name, or null if unknown. */
    public static @Nullable AttributeSlot fromWireName(String name) {
        for (AttributeSlot slot : values()) {
            if (slot.getWireName().equals(name)) {
                return slot;
            }
        }
        return null;
    }

    /** Maps a Bukkit slot group to the wire slot; unknown groups map to {@link #ANY}. */
    public static AttributeSlot fromBukkit(EquipmentSlotGroup group) {
        for (AttributeSlot slot : values()) {
            if (slot.bukkit.equals(group)) {
                return slot;
            }
        }
        return ANY;
    }
}
