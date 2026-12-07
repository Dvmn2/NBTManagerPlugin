package net.dvmn2.nbtmanagerplugin.model;

import org.jetbrains.annotations.Nullable;

/**
 * Why an edit was rejected with {@link EditResult#INVALID_DATA}. The numeric ids are part of the protocol; never
 * renumber, and never reuse the id of a removed problem. Id 0 on the wire means "no problem".
 */
public enum EditProblem {
    NO_CHANGES(1),
    TOO_LARGE(2),
    ITEM_NAME_TOO_LONG(3),
    CUSTOM_NAME_TOO_LONG(4),
    LORE_LINE_TOO_LONG(5),
    LORE_TOO_MANY_LINES(6),
    LORE_TOO_MANY_LINES_AFTER_BREAKS(7),
    STACK_SIZE_RANGE(8),
    DAMAGE_RANGE(9),
    MAX_DAMAGE_RANGE(10),
    DAMAGE_ABOVE_MAX(11),
    GLINT_UNKNOWN(12),
    RARITY_UNKNOWN(13),
    ITEM_MODEL_INVALID(14),
    MODEL_FLOATS_NOT_FINITE(15),
    AMOUNT_RANGE(16),
    AMOUNT_ABOVE_STACK(17),
    ENCHANT_UNKNOWN(18),
    ENCHANT_LEVEL_RANGE(19),
    ENCHANT_DUPLICATE(20),
    ENCHANT_LEVEL_TOO_HIGH(21),
    ENCHANT_NOT_APPLICABLE(22),
    ENCHANT_CONFLICT(23),
    ATTRIBUTE_UNKNOWN(24),
    MODIFIER_ID_INVALID(25),
    OPERATION_UNKNOWN(26),
    SLOT_UNKNOWN(27),
    ATTRIBUTE_AMOUNT_RANGE(28),
    MODIFIER_DUPLICATE(29),
    FLAG_UNKNOWN(30),
    DATA_KEY_INVALID(31),
    DATA_TYPE_UNKNOWN(32),
    DATA_VALUE_INVALID(33),
    TEXT_REJECTED(34),
    ITEM_UNREADABLE(35);

    private final int id;

    EditProblem(int id) {
        this.id = id;
    }

    public int getId() {
        return id;
    }

    /** Returns the problem with the given wire id, or null if unknown. */
    public static @Nullable EditProblem fromId(int id) {
        for (EditProblem problem : values()) {
            if (problem.id == id) {
                return problem;
            }
        }
        return null;
    }
}
