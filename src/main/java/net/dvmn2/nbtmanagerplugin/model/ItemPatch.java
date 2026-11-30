package net.dvmn2.nbtmanagerplugin.model;

/**
 * A save request from the client.
 *
 * @param slot        player inventory slot (Bukkit index)
 * @param fingerprint fingerprint of the item the editor was opened on
 * @param sectionMask {@link Tab} bits of the sections present in {@code data}
 * @param data        the sections to apply
 */
public record ItemPatch(int slot, long fingerprint, int sectionMask, ItemData data) {
}
