package net.dvmn2.nbtmanagerplugin.model;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Editable state of an item, one section per editor tab.
 *
 * <p>A snapshot sent to the client has every section filled and an empty {@code dataRemoved}.
 * A patch received from the client fills only the sections whose tab bit is set in its section mask;
 * the other sections hold empty defaults (null for the object sections) and MUST NOT be read.
 *
 * @param general      general properties
 * @param lore         custom name and lore lines
 * @param enchants     enchantments
 * @param attributes   explicit attribute modifiers
 * @param tooltip      tooltip visibility
 * @param data         persistent data entries to set (snapshot: all listed entries)
 * @param dataRemoved  persistent data keys to remove (patch only)
 * @param special      properties of special item types
 * @param equipment    the equippable component
 * @param food         the food, consumable and use remainder components
 * @param weapon       the kinetic and piercing weapon components
 */
public record ItemData(
        @Nullable General general,
        @Nullable Lore lore,
        @Nullable Enchants enchants,
        List<AttributeEntry> attributes,
        @Nullable Tooltip tooltip,
        List<DataEntry> data,
        List<String> dataRemoved,
        @Nullable SpecialData special,
        @Nullable EquipmentData equipment,
        @Nullable FoodData food,
        @Nullable WeaponData weapon) {

    /**
     * General item properties.
     *
     * @param itemName     item name in MiniMessage, or null when absent
     * @param amount       stack size
     * @param maxStackSize explicit maximum stack size, or null for the item default
     * @param damageable   whether the durability fields are meaningful
     * @param damage       current damage
     * @param maxDamage    explicit maximum damage, or null for the item default
     * @param unbreakable  whether the item is unbreakable
     * @param glint        {@link GlintMode} id
     * @param rarity       lowercase rarity name, empty for the item default
     * @param itemModel    item model key, empty for the item default
     * @param modelData    custom model data values, or null when absent
     * @param repairCost   anvil repair cost
     * @param color        dye color, or null when the item cannot be dyed
     * @param trim         armor trim, or null when the item cannot have one
     */
    public record General(
            @Nullable String itemName,
            int amount,
            @Nullable Integer maxStackSize,
            boolean damageable,
            int damage,
            @Nullable Integer maxDamage,
            boolean unbreakable,
            int glint,
            String rarity,
            String itemModel,
            @Nullable ModelData modelData,
            int repairCost,
            @Nullable ColorEntry color,
            @Nullable TrimEntry trim) {
    }

    /**
     * Dye color of leather armor or a potion.
     *
     * @param present whether the item has a color of its own
     * @param rgb     the color, meaningful only when present
     */
    public record ColorEntry(boolean present, int rgb) {
    }

    /**
     * Armor trim.
     *
     * @param present  whether the item is trimmed
     * @param material trim material key, empty when not present
     * @param pattern  trim pattern key, empty when not present
     */
    public record TrimEntry(boolean present, String material, String pattern) {
    }

    /**
     * Content of the Lore tab.
     *
     * @param customName custom name in MiniMessage, or null when absent
     * @param lines      lore lines in MiniMessage
     */
    public record Lore(@Nullable String customName, List<String> lines) {
    }

    /** Custom model data values. */
    public record ModelData(List<Float> floats, List<Boolean> flags, List<String> strings) {
    }

    /**
     * Enchantments of an item.
     *
     * @param enchantments    regular enchantments
     * @param storedSupported whether the item can hold stored enchantments (enchanted books)
     * @param stored          stored enchantments, empty when unsupported
     */
    public record Enchants(List<EnchantEntry> enchantments, boolean storedSupported, List<EnchantEntry> stored) {
    }

    /** One enchantment: namespaced key and level. */
    public record EnchantEntry(String key, int level) {
    }

    /**
     * One attribute modifier.
     *
     * @param attribute attribute key
     * @param id        modifier key
     * @param amount    modifier amount
     * @param operation {@link AttributeOperation} id
     * @param slot      {@link AttributeSlot} wire name
     */
    public record AttributeEntry(String attribute, String id, double amount, int operation, String slot) {
    }

    /**
     * Tooltip visibility.
     *
     * @param hideTooltip whether the whole tooltip is hidden
     * @param flags       enabled {@code ItemFlag} names
     * @param style       tooltip style key, empty for the default style
     */
    public record Tooltip(boolean hideTooltip, List<String> flags, String style) {
    }

    /**
     * One persistent data entry.
     *
     * @param key   namespaced key
     * @param type  {@link DataType} id
     * @param value value as text
     */
    public record DataEntry(String key, int type, String value) {
    }
}
