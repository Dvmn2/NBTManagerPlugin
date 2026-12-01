package net.dvmn2.nbtmanagerplugin.editor;

import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.Multimap;
import net.dvmn2.nbtmanagerplugin.NBTManagerSettings;
import net.dvmn2.nbtmanagerplugin.model.AttributeOperation;
import net.dvmn2.nbtmanagerplugin.model.AttributeSlot;
import net.dvmn2.nbtmanagerplugin.model.DataType;
import net.dvmn2.nbtmanagerplugin.model.EditResult;
import net.dvmn2.nbtmanagerplugin.model.GlintMode;
import net.dvmn2.nbtmanagerplugin.model.ItemData;
import net.dvmn2.nbtmanagerplugin.model.ItemPatch;
import net.dvmn2.nbtmanagerplugin.model.Tab;
import net.dvmn2.nbtmanagerplugin.util.KeyParser;
import net.kyori.adventure.text.Component;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemRarity;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Validates an {@link ItemPatch} and applies it to a copy of an item. Main thread only.
 *
 * <p>Every client value is untrusted: keys are parsed against the registries, numbers are range
 * checked, texts are length checked. The target is modified only when the whole patch is valid.
 */
public final class ItemPatchApplier {

    private static final int MIN_STACK_SIZE = 1;
    private static final int MAX_STACK_SIZE = 99;
    private static final int MAX_DURABILITY = 10_000_000;
    private static final double MAX_ATTRIBUTE_AMOUNT = 1_000_000.0;

    /**
     * Result of applying a patch.
     *
     * @param result outcome
     * @param detail English description of the first problem, empty on success
     */
    public record Outcome(EditResult result, String detail) {

        static Outcome success() {
            return new Outcome(EditResult.SUCCESS, "");
        }

        static Outcome invalid(String detail) {
            return new Outcome(EditResult.INVALID_DATA, detail);
        }
    }

    private ItemPatchApplier() {
    }

    /**
     * Applies the patch to {@code target}, which MUST be a copy of the player's item.
     *
     * @return {@link EditResult#SUCCESS}, or {@link EditResult#INVALID_DATA} with the reason
     */
    public static Outcome apply(ItemStack target, ItemPatch patch, NBTManagerSettings settings) {
        ItemMeta meta = target.getItemMeta();
        ItemData data = patch.data();
        int mask = patch.sectionMask();

        String error = null;
        if (Tab.GENERAL.isIn(mask) && data.general() != null) {
            error = applyGeneral(meta, data.general(), settings);
        }
        if (error == null && Tab.LORE.isIn(mask) && data.lore() != null) {
            error = applyLore(meta, data.lore(), settings);
        }
        if (error == null && Tab.ENCHANTMENTS.isIn(mask) && data.enchants() != null) {
            error = applyEnchants(target, meta, data.enchants(), settings);
        }
        if (error == null && Tab.ATTRIBUTES.isIn(mask)) {
            error = applyAttributes(meta, data.attributes());
        }
        if (error == null && Tab.TOOLTIP.isIn(mask) && data.tooltip() != null) {
            error = applyTooltip(meta, data.tooltip());
        }
        if (error == null && Tab.DATA.isIn(mask)) {
            error = applyData(meta, data.data(), data.dataRemoved());
        }
        if (error != null) {
            return Outcome.invalid(error);
        }

        target.setItemMeta(meta);
        if (Tab.GENERAL.isIn(mask) && data.general() != null) {
            error = applyAmount(target, data.general().amount());
        }
        return error == null ? Outcome.success() : Outcome.invalid(error);
    }

    // ---------- General ----------

    private static @Nullable String applyGeneral(ItemMeta meta, ItemData.General general,
            NBTManagerSettings settings) {
        String error = checkText(general.itemName(), "item name", settings);
        if (error != null) {
            return error;
        }
        applyItemName(meta, general, settings);
        error = applyStackAndDurability(meta, general);
        if (error == null) {
            error = applyAppearance(meta, general);
        }
        return error;
    }

    private static void applyItemName(ItemMeta meta, ItemData.General general, NBTManagerSettings settings) {
        String itemName = general.itemName();
        meta.itemName(itemName == null
                ? null : RichText.parse(itemName, RichText.Kind.ITEM_NAME, settings.stripDefaultItalic()));
    }

    private static @Nullable String applyStackAndDurability(ItemMeta meta, ItemData.General general) {
        Integer maxStackSize = general.maxStackSize();
        if (maxStackSize != null && (maxStackSize < MIN_STACK_SIZE || maxStackSize > MAX_STACK_SIZE)) {
            return "max stack size must be in " + MIN_STACK_SIZE + ".." + MAX_STACK_SIZE;
        }
        meta.setMaxStackSize(maxStackSize);

        if (general.damageable() && meta instanceof Damageable durability) {
            Integer maxDamage = general.maxDamage();
            if (general.damage() < 0 || general.damage() > MAX_DURABILITY) {
                return "damage must be in 0.." + MAX_DURABILITY;
            }
            if (maxDamage != null && (maxDamage < 1 || maxDamage > MAX_DURABILITY)) {
                return "max damage must be in 1.." + MAX_DURABILITY;
            }
            durability.setMaxDamage(maxDamage);
            durability.setDamage(general.damage());
        }
        return null;
    }

    private static @Nullable String applyAppearance(ItemMeta meta, ItemData.General general) {
        meta.setUnbreakable(general.unbreakable());

        GlintMode glint = GlintMode.fromId(general.glint());
        if (glint == null) {
            return "unknown glint mode " + general.glint();
        }
        meta.setEnchantmentGlintOverride(switch (glint) {
            case DEFAULT -> null;
            case ON -> Boolean.TRUE;
            case OFF -> Boolean.FALSE;
        });

        if (general.rarity().isEmpty()) {
            meta.setRarity(null);
        } else {
            try {
                meta.setRarity(ItemRarity.valueOf(general.rarity().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException ex) {
                return "unknown rarity '" + general.rarity() + "'";
            }
        }

        if (general.itemModel().isEmpty()) {
            meta.setItemModel(null);
        } else {
            NamespacedKey model = KeyParser.parse(general.itemModel());
            if (model == null) {
                return "invalid item model '" + general.itemModel() + "'";
            }
            meta.setItemModel(model);
        }
        return applyModelData(meta, general.modelData());
    }

    private static @Nullable String applyModelData(ItemMeta meta, ItemData.@Nullable ModelData model) {
        if (model == null || (model.floats().isEmpty() && model.flags().isEmpty() && model.strings().isEmpty())) {
            meta.setCustomModelDataComponent(null);
            return null;
        }
        for (float value : model.floats()) {
            if (!Float.isFinite(value)) {
                return "custom model data floats must be finite";
            }
        }
        CustomModelDataComponent component = meta.getCustomModelDataComponent();
        component.setFloats(model.floats());
        component.setFlags(model.flags());
        component.setStrings(model.strings());
        meta.setCustomModelDataComponent(component);
        return null;
    }

    private static @Nullable String applyAmount(ItemStack target, int amount) {
        if (amount == target.getAmount()) {
            return null;
        }
        if (amount < MIN_STACK_SIZE || amount > MAX_STACK_SIZE) {
            return "amount must be in " + MIN_STACK_SIZE + ".." + MAX_STACK_SIZE;
        }
        if (amount > target.getMaxStackSize()) {
            return "amount exceeds the max stack size (" + target.getMaxStackSize() + ")";
        }
        target.setAmount(amount);
        return null;
    }

    // ---------- Lore ----------

    private static @Nullable String applyLore(ItemMeta meta, ItemData.Lore section, NBTManagerSettings settings) {
        List<String> lines = section.lines();
        if (lines.size() > settings.maxLoreLines()) {
            return "too many lore lines (max " + settings.maxLoreLines() + ")";
        }
        String customName = section.customName();
        String error = checkText(customName, "custom name", settings);
        if (error != null) {
            return error;
        }
        for (String line : lines) {
            error = checkText(line, "lore line", settings);
            if (error != null) {
                return error;
            }
        }
        List<Component> lore = RichText.parseLore(lines, settings.stripDefaultItalic());
        if (lore.size() > settings.maxLoreLines()) {
            return "too many lore lines after line breaks (max " + settings.maxLoreLines() + ")";
        }
        meta.displayName(customName == null
                ? null : RichText.parse(customName, RichText.Kind.CUSTOM_NAME, settings.stripDefaultItalic()));
        meta.lore(lore.isEmpty() ? null : lore);
        return null;
    }

    // ---------- Enchantments ----------

    private static @Nullable String applyEnchants(ItemStack target, ItemMeta meta, ItemData.Enchants enchants,
            NBTManagerSettings settings) {
        Map<Enchantment, Integer> regular = new LinkedHashMap<>();
        String error = collectEnchants(enchants.enchantments(), regular, settings);
        if (error == null && !settings.allowUnsafeEnchantments()) {
            error = checkSafe(target, regular);
        }
        if (error != null) {
            return error;
        }
        meta.removeEnchantments();
        regular.forEach((enchantment, level) -> meta.addEnchant(enchantment, level, true));

        if (enchants.storedSupported() && meta instanceof EnchantmentStorageMeta storage) {
            Map<Enchantment, Integer> stored = new LinkedHashMap<>();
            error = collectEnchants(enchants.stored(), stored, settings);
            if (error != null) {
                return error;
            }
            for (Enchantment existing : new ArrayList<>(storage.getStoredEnchants().keySet())) {
                storage.removeStoredEnchant(existing);
            }
            stored.forEach((enchantment, level) -> storage.addStoredEnchant(enchantment, level, true));
        }
        return null;
    }

    private static @Nullable String collectEnchants(List<ItemData.EnchantEntry> entries,
            Map<Enchantment, Integer> into, NBTManagerSettings settings) {
        for (ItemData.EnchantEntry entry : entries) {
            NamespacedKey key = KeyParser.parse(entry.key());
            Enchantment enchantment = key == null ? null : Registry.ENCHANTMENT.get(key);
            if (enchantment == null) {
                return "unknown enchantment '" + entry.key() + "'";
            }
            if (entry.level() < 1 || entry.level() > settings.maxEnchantmentLevel()) {
                return "enchantment level must be in 1.." + settings.maxEnchantmentLevel();
            }
            if (into.put(enchantment, entry.level()) != null) {
                return "duplicate enchantment '" + entry.key() + "'";
            }
        }
        return null;
    }

    private static @Nullable String checkSafe(ItemStack target, Map<Enchantment, Integer> enchants) {
        List<Enchantment> chosen = new ArrayList<>(enchants.keySet());
        for (int i = 0; i < chosen.size(); i++) {
            Enchantment enchantment = chosen.get(i);
            if (enchants.get(enchantment) > enchantment.getMaxLevel()) {
                return "level too high for " + enchantment.getKey().asString();
            }
            if (!enchantment.canEnchantItem(target)) {
                return enchantment.getKey().asString() + " cannot be applied to this item";
            }
            for (int j = i + 1; j < chosen.size(); j++) {
                if (enchantment.conflictsWith(chosen.get(j))) {
                    return enchantment.getKey().asString() + " conflicts with " + chosen.get(j).getKey().asString();
                }
            }
        }
        return null;
    }

    // ---------- Attributes ----------

    private static @Nullable String applyAttributes(ItemMeta meta, List<ItemData.AttributeEntry> entries) {
        if (entries.isEmpty()) {
            meta.setAttributeModifiers(null);
            return null;
        }
        Multimap<Attribute, AttributeModifier> modifiers = LinkedHashMultimap.create();
        Set<String> seen = new HashSet<>();
        for (ItemData.AttributeEntry entry : entries) {
            NamespacedKey attributeKey = KeyParser.parse(entry.attribute());
            Attribute attribute = attributeKey == null ? null : Registry.ATTRIBUTE.get(attributeKey);
            NamespacedKey id = KeyParser.parse(entry.id());
            AttributeOperation operation = AttributeOperation.fromId(entry.operation());
            AttributeSlot slot = AttributeSlot.fromWireName(entry.slot());
            String error = checkAttribute(entry, attribute, id, operation, slot);
            if (error != null) {
                return error;
            }
            if (!seen.add(entry.attribute() + "|" + id.asString())) {
                return "duplicate modifier '" + entry.id() + "' on " + entry.attribute();
            }
            modifiers.put(attribute, new AttributeModifier(id, entry.amount(), operation.toBukkit(),
                    slot.toBukkit()));
        }
        meta.setAttributeModifiers(modifiers);
        return null;
    }

    private static @Nullable String checkAttribute(ItemData.AttributeEntry entry, @Nullable Attribute attribute,
            @Nullable NamespacedKey id, @Nullable AttributeOperation operation, @Nullable AttributeSlot slot) {
        if (attribute == null) {
            return "unknown attribute '" + entry.attribute() + "'";
        }
        if (id == null) {
            return "invalid modifier id '" + entry.id() + "'";
        }
        if (operation == null) {
            return "unknown attribute operation " + entry.operation();
        }
        if (slot == null) {
            return "unknown attribute slot '" + entry.slot() + "'";
        }
        if (!Double.isFinite(entry.amount()) || Math.abs(entry.amount()) > MAX_ATTRIBUTE_AMOUNT) {
            return "attribute amount must be within +-" + (long) MAX_ATTRIBUTE_AMOUNT;
        }
        return null;
    }

    // ---------- Tooltip ----------

    private static @Nullable String applyTooltip(ItemMeta meta, ItemData.Tooltip tooltip) {
        List<ItemFlag> flags = new ArrayList<>();
        for (String name : tooltip.flags()) {
            try {
                flags.add(ItemFlag.valueOf(name));
            } catch (IllegalArgumentException ex) {
                return "unknown item flag '" + name + "'";
            }
        }
        for (ItemFlag flag : ItemFlag.values()) {
            meta.removeItemFlags(flag);
        }
        for (ItemFlag flag : flags) {
            meta.addItemFlags(flag);
        }
        meta.setHideTooltip(tooltip.hideTooltip());
        return null;
    }

    // ---------- Persistent data ----------

    private static @Nullable String applyData(ItemMeta meta, List<ItemData.DataEntry> entries,
            List<String> removed) {
        PersistentDataContainer container = meta.getPersistentDataContainer();
        for (String raw : removed) {
            NamespacedKey key = KeyParser.parse(raw);
            if (key == null) {
                return "invalid data key '" + raw + "'";
            }
            container.remove(key);
        }
        for (ItemData.DataEntry entry : entries) {
            NamespacedKey key = KeyParser.parse(entry.key());
            DataType type = DataType.fromId(entry.type());
            if (key == null) {
                return "invalid data key '" + entry.key() + "'";
            }
            if (type == null) {
                return "unknown data type " + entry.type();
            }
            String error = setData(container, key, type, entry.value());
            if (error != null) {
                return error;
            }
        }
        return null;
    }

    private static @Nullable String setData(PersistentDataContainer container, NamespacedKey key, DataType type,
            String value) {
        String text = value.trim();
        try {
            switch (type) {
                case STRING -> container.set(key, PersistentDataType.STRING, value);
                case INTEGER -> container.set(key, PersistentDataType.INTEGER, Integer.parseInt(text));
                case LONG -> container.set(key, PersistentDataType.LONG, Long.parseLong(text));
                case DOUBLE -> container.set(key, PersistentDataType.DOUBLE, Double.parseDouble(text));
                case FLOAT -> container.set(key, PersistentDataType.FLOAT, Float.parseFloat(text));
                case SHORT -> container.set(key, PersistentDataType.SHORT, Short.parseShort(text));
                case BYTE -> container.set(key, PersistentDataType.BYTE, Byte.parseByte(text));
            }
        } catch (NumberFormatException ex) {
            return "'" + value + "' is not a valid " + type.name().toLowerCase(Locale.ROOT)
                    + " for " + key.asString();
        }
        return null;
    }

    // ---------- Shared ----------

    private static @Nullable String checkText(@Nullable String text, String what, NBTManagerSettings settings) {
        if (text != null && text.length() > settings.maxTextLength()) {
            return what + " is longer than " + settings.maxTextLength() + " characters";
        }
        return null;
    }
}
