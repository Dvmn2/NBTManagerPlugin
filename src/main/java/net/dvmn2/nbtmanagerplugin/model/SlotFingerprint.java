package net.dvmn2.nbtmanagerplugin.model;

/**
 * Fingerprint of the item in one inventory slot, sent with an item snapshot so that the editor can later name an
 * inventory item (the use remainder) without the server having to trust what the client believes is in the slot.
 *
 * @param slot        Bukkit inventory slot
 * @param fingerprint {@code ItemFingerprint} of the item in it
 */
public record SlotFingerprint(int slot, long fingerprint) {
}
