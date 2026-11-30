package net.dvmn2.nbtmanagerplugin.model;

import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.Nullable;

/** Persistent data value types the editor supports. The ids are part of the protocol. */
public enum DataType {
    STRING(0, PersistentDataType.STRING),
    INTEGER(1, PersistentDataType.INTEGER),
    LONG(2, PersistentDataType.LONG),
    DOUBLE(3, PersistentDataType.DOUBLE),
    FLOAT(4, PersistentDataType.FLOAT),
    SHORT(5, PersistentDataType.SHORT),
    BYTE(6, PersistentDataType.BYTE);

    private final int id;
    private final PersistentDataType<?, ?> persistentType;

    DataType(int id, PersistentDataType<?, ?> persistentType) {
        this.id = id;
        this.persistentType = persistentType;
    }

    public int getId() {
        return id;
    }

    public PersistentDataType<?, ?> getPersistentType() {
        return persistentType;
    }

    /** Returns the type with the given wire id, or null if unknown. */
    public static @Nullable DataType fromId(int id) {
        for (DataType type : values()) {
            if (type.id == id) {
                return type;
            }
        }
        return null;
    }
}
