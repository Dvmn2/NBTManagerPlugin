package net.dvmn2.nbtmanagerplugin.model;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Content of the Equipment tab: the {@code equippable} component.
 *
 * <p>In a snapshot the values are those of the component, or the component defaults when the item has none, so the
 * client can start from them when the player switches to {@link ComponentMode#CUSTOM}. A patch uses them only in
 * that mode.
 *
 * @param mode            state of the component
 * @param slot            lowercase {@code EquipmentSlot} name
 * @param equipSound      equip sound key
 * @param assetId         equipment model key, empty for none
 * @param cameraOverlay   camera overlay key, empty for none
 * @param allowedEntities entity type keys that may wear it, or null for every entity
 * @param dispensable     whether a dispenser may equip it
 * @param swappable       whether using it swaps it with the worn item
 * @param damageOnHurt    whether it loses durability when the wearer is hurt
 * @param equipOnInteract whether it can be put on a mob by using it on the mob
 * @param canBeSheared    whether shears can take it off a mob
 * @param shearSound      sound of shearing it off, key
 */
public record EquipmentData(
        ComponentMode mode,
        String slot,
        String equipSound,
        String assetId,
        String cameraOverlay,
        @Nullable List<String> allowedEntities,
        boolean dispensable,
        boolean swappable,
        boolean damageOnHurt,
        boolean equipOnInteract,
        boolean canBeSheared,
        String shearSound) {
}
