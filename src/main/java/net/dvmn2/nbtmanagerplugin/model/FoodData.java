package net.dvmn2.nbtmanagerplugin.model;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Content of the Food tab: the {@code food}, {@code consumable} and {@code use_remainder} components, each with its
 * own {@link ComponentMode}. See {@link EquipmentData} for how the values of a snapshot and a patch are used.
 *
 * @param food       nutrition values
 * @param consumable eating or drinking behaviour
 * @param remainder  the item left after use
 */
public record FoodData(Food food, Consumable consumable, Remainder remainder) {

    /**
     * Nutrition.
     *
     * @param mode        state of the component
     * @param nutrition   hunger points restored
     * @param saturation   saturation restored
     * @param canAlwaysEat whether it can be eaten with a full hunger bar
     */
    public record Food(ComponentMode mode, int nutrition, float saturation, boolean canAlwaysEat) {
    }

    /**
     * Consumption.
     *
     * @param mode           state of the component
     * @param consumeSeconds time to consume, seconds
     * @param animation      lowercase {@code ItemUseAnimation} name
     * @param sound          consume sound key
     * @param particles      whether eating particles are shown
     * @param effects        effects applied when it is consumed
     */
    public record Consumable(ComponentMode mode, float consumeSeconds, String animation, String sound,
            boolean particles, List<ConsumeEffect> effects) {
    }

    /**
     * One effect of consuming. {@code kind} selects the part that is meaningful; the others hold empty defaults.
     *
     * @param kind        one of the kind constants of this record
     * @param probability chance to apply the effects, 0 to 1 (apply)
     * @param effects     effects to apply (apply)
     * @param removed     effect keys to remove (remove)
     * @param diameter    teleport range (teleport)
     * @param sound       sound key (play sound)
     */
    public record ConsumeEffect(int kind, float probability, List<EffectEntry> effects, List<String> removed,
            float diameter, String sound) {

        /** Kind: apply status effects. The kind ids are part of the protocol. */
        public static final int APPLY_EFFECTS = 0;
        /** Kind: remove the listed status effects. */
        public static final int REMOVE_EFFECTS = 1;
        /** Kind: remove every status effect. */
        public static final int CLEAR_EFFECTS = 2;
        /** Kind: teleport randomly. */
        public static final int TELEPORT = 3;
        /** Kind: play a sound. */
        public static final int PLAY_SOUND = 4;
    }

    /**
     * The use remainder.
     *
     * <p>A snapshot describes the current remainder in {@code current} and has {@code slot} -1. In a patch with
     * {@link ComponentMode#CUSTOM}, a {@code slot} of -1 keeps the current remainder and any other value replaces it
     * with a copy of the item in that inventory slot, which must still match {@code fingerprint}.
     *
     * @param mode        state of the component
     * @param current     the remainder item of a snapshot, or null for none
     * @param slot        inventory slot to take the remainder from, or -1
     * @param fingerprint fingerprint of the item in {@code slot}, from the item message
     */
    public record Remainder(ComponentMode mode, @Nullable Held current, int slot, long fingerprint) {
    }

    /** Short description of an item: type key and stack size. */
    public record Held(String type, int amount) {
    }
}
