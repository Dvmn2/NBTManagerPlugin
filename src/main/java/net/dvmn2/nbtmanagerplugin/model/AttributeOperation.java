package net.dvmn2.nbtmanagerplugin.model;

import org.bukkit.attribute.AttributeModifier;
import org.jetbrains.annotations.Nullable;

/** Attribute modifier operation. The ids are part of the protocol. */
public enum AttributeOperation {
    ADD_NUMBER(0, AttributeModifier.Operation.ADD_NUMBER),
    ADD_SCALAR(1, AttributeModifier.Operation.ADD_SCALAR),
    MULTIPLY_SCALAR_1(2, AttributeModifier.Operation.MULTIPLY_SCALAR_1);

    private final int id;
    private final AttributeModifier.Operation bukkit;

    AttributeOperation(int id, AttributeModifier.Operation bukkit) {
        this.id = id;
        this.bukkit = bukkit;
    }

    public int getId() {
        return id;
    }

    public AttributeModifier.Operation toBukkit() {
        return bukkit;
    }

    /** Returns the operation with the given wire id, or null if unknown. */
    public static @Nullable AttributeOperation fromId(int id) {
        for (AttributeOperation operation : values()) {
            if (operation.id == id) {
                return operation;
            }
        }
        return null;
    }

    /** Maps a Bukkit operation to the wire operation. */
    public static AttributeOperation fromBukkit(AttributeModifier.Operation operation) {
        for (AttributeOperation value : values()) {
            if (value.bukkit == operation) {
                return value;
            }
        }
        return ADD_NUMBER;
    }
}
