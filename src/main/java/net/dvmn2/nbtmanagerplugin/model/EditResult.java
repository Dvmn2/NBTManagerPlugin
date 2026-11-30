package net.dvmn2.nbtmanagerplugin.model;

/** Outcome of an open or save request. The numeric ids are part of the protocol; never renumber. */
public enum EditResult {
    SUCCESS(0),
    NO_PERMISSION(1),
    STALE(2),
    INVALID_SLOT(3),
    EMPTY_ITEM(4),
    INVALID_DATA(5),
    CANCELLED(6),
    NOT_CREATIVE(7);

    private final int id;

    EditResult(int id) {
        this.id = id;
    }

    public int getId() {
        return id;
    }
}
