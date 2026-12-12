package net.dvmn2.nbtmanagerplugin.model;

import org.jetbrains.annotations.Nullable;

/**
 * Content of the Weapon tab: the {@code kinetic_weapon} and {@code piercing_weapon} components (spears). See
 * {@link EquipmentData} for how the values of a snapshot and a patch are used.
 *
 * @param kinetic  charge attack
 * @param piercing jab attack
 */
public record WeaponData(Kinetic kinetic, Piercing piercing) {

    /**
     * Charge attack.
     *
     * @param mode                state of the component
     * @param delayTicks          ticks after the start of use before it hurts
     * @param contactCooldownTicks ticks before the same target can be hit again
     * @param damageMultiplier    damage multiplier
     * @param forwardMovement     how far it reaches forward
     * @param sound               use sound key, empty for none
     * @param hitSound            hit sound key, empty for none
     * @param dismount            conditions to dismount a rider, or null for never
     * @param knockback           conditions to knock a target back, or null for never
     * @param damage              conditions to hurt a target, or null for never
     */
    public record Kinetic(ComponentMode mode, int delayTicks, int contactCooldownTicks, float damageMultiplier,
            float forwardMovement, String sound, String hitSound, @Nullable Condition dismount,
            @Nullable Condition knockback, @Nullable Condition damage) {
    }

    /**
     * When an effect of a charge attack applies.
     *
     * @param maxDurationTicks longest time since the start of use, ticks
     * @param minSpeed         lowest speed of the user
     * @param minRelativeSpeed lowest speed relative to the target
     */
    public record Condition(int maxDurationTicks, float minSpeed, float minRelativeSpeed) {
    }

    /**
     * Jab attack.
     *
     * @param mode          state of the component
     * @param dealsKnockback whether it knocks the target back
     * @param dismounts     whether it dismounts a rider
     * @param sound         use sound key, empty for none
     * @param hitSound      hit sound key, empty for none
     */
    public record Piercing(ComponentMode mode, boolean dealsKnockback, boolean dismounts, String sound,
            String hitSound) {
    }
}
