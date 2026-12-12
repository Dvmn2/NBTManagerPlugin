package net.dvmn2.nbtmanagerplugin.editor;

import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.Multimap;
import net.dvmn2.nbtmanagerplugin.NBTManagerSettings;
import net.dvmn2.nbtmanagerplugin.model.AttributeOperation;
import net.dvmn2.nbtmanagerplugin.model.AttributeSlot;
import net.dvmn2.nbtmanagerplugin.model.DataType;
import net.dvmn2.nbtmanagerplugin.model.EditProblem;
import net.dvmn2.nbtmanagerplugin.model.EditResult;
import net.dvmn2.nbtmanagerplugin.model.GlintMode;
import net.dvmn2.nbtmanagerplugin.model.ItemData;
import net.dvmn2.nbtmanagerplugin.model.ItemPatch;
import net.dvmn2.nbtmanagerplugin.model.Problem;
import net.dvmn2.nbtmanagerplugin.model.Tab;
import net.dvmn2.nbtmanagerplugin.util.KeyParser;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemRarity;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ArmorMeta;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.inventory.meta.Repairable;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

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
    private static final int MAX_REPAIR_COST = 1_000_000;
    private static final int MAX_RGB = 0xFFFFFF;

    /**
     * Result of applying a patch.
     *
     * @param result  outcome
     * @param problem the first problem found, null on success
     */
    public record Outcome(EditResult result, @Nullable Problem problem) {

        static Outcome success() {
            return new Outcome(EditResult.SUCCESS, null);
        }

        static Outcome invalid(Problem problem) {
            return new Outcome(EditResult.INVALID_DATA, problem);
        }
    }

    private ItemPatchApplier() {
    }

    /**
     * Applies the patch to {@code target}, which MUST be a copy of the player's item taken from slot
     * {@code patch.slot()} of {@code inventory}; the inventory is read to find the item a use remainder is copied from.
     *
     * @return {@link EditResult#SUCCESS}, or {@link EditResult#INVALID_DATA} with the problem
     */
    public static Outcome apply(ItemStack target, ItemPatch patch, NBTManagerSettings settings,
            PlayerInventory inventory) {
        ItemMeta meta = target.getItemMeta();
        ItemData data = patch.data();
        int mask = patch.sectionMask();

        Problem error = null;
        if (Tab.GENERAL.isIn(mask) && data.general() != null) {
            error = applyGeneral(target, meta, data.general(), settings);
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
        if (error == null && Tab.SPECIAL.isIn(mask) && data.special() != null) {
            error = SpecialWriter.apply(target, meta, data.special());
        }
        List<Consumer<ItemStack>> components = new ArrayList<>();
        if (error == null) {
            error = prepareComponents(target, patch, inventory, components);
        }
        if (error != null) {
            return Outcome.invalid(error);
        }

        target.setItemMeta(meta);
        // Components are changed after the meta is stored, because storing a meta rewrites the components it covers.
        components.forEach(change -> change.accept(target));
        if (Tab.GENERAL.isIn(mask) && data.general() != null) {
            error = applyAmount(target, data.general().amount());
        }
        return error == null ? Outcome.success() : Outcome.invalid(error);
    }

    /** Validates the sections that edit data components and collects their changes. */
    private static @Nullable Problem prepareComponents(ItemStack target, ItemPatch patch, PlayerInventory inventory,
            List<Consumer<ItemStack>> changes) {
        ItemData data = patch.data();
        int mask = patch.sectionMask();
        Problem error = null;
        if (Tab.EQUIPMENT.isIn(mask) && data.equipment() != null) {
            error = ComponentWriter.equipment(data.equipment(), changes);
        }
        if (error == null && Tab.FOOD.isIn(mask) && data.food() != null) {
            error = ComponentWriter.food(data.food(), target, inventory, patch.slot(), changes);
        }
        if (error == null && Tab.WEAPON.isIn(mask) && data.weapon() != null) {
            error = ComponentWriter.weapon(data.weapon(), changes);
        }
        return error;
    }

    // ---------- General ----------

    private static @Nullable Problem applyGeneral(ItemStack target, ItemMeta meta, ItemData.General general,
            NBTManagerSettings settings) {
        // A name that the editor showed and the player did not touch stays exactly as stored: the text is only an
        // approximation of components such as a translation key, and writing it back would lose them.
        if (!isItemNameUnchanged(meta, general.itemName(), settings)) {
            Problem error = checkText(general.itemName(), EditProblem.ITEM_NAME_TOO_LONG, settings);
            if (error != null) {
                return error;
            }
            applyItemName(meta, general, settings);
        }
        Problem error = applyStackAndDurability(target, meta, general);
        if (error == null) {
            error = applyAppearance(meta, general);
        }
        if (error == null) {
            error = applyRepairCost(meta, general.repairCost());
        }
        if (error == null) {
            error = applyColor(meta, general.color());
        }
        if (error == null) {
            error = applyTrim(meta, general.trim());
        }
        return error;
    }

    /** Sets the repair cost; a cost that equals the stored one is not written, so no component appears. */
    private static @Nullable Problem applyRepairCost(ItemMeta meta, int cost) {
        if (!(meta instanceof Repairable repairable) || cost == repairable.getRepairCost()) {
            return null;
        }
        if (cost < 0 || cost > MAX_REPAIR_COST) {
            return Problem.of(EditProblem.REPAIR_COST_RANGE, MAX_REPAIR_COST);
        }
        repairable.setRepairCost(cost);
        return null;
    }

    /** Dyes leather armor or a potion; a color that is not present removes the dye. */
    private static @Nullable Problem applyColor(ItemMeta meta, ItemData.@Nullable ColorEntry color) {
        if (color == null || !(meta instanceof LeatherArmorMeta || meta instanceof PotionMeta)) {
            return null;
        }
        if (color.present() && (color.rgb() < 0 || color.rgb() > MAX_RGB)) {
            return Problem.of(EditProblem.COLOR_RANGE);
        }
        Color value = color.present() ? Color.fromRGB(color.rgb()) : null;
        if (meta instanceof LeatherArmorMeta leather) {
            leather.setColor(value);
        } else {
            ((PotionMeta) meta).setColor(value);
        }
        return null;
    }

    private static @Nullable Problem applyTrim(ItemMeta meta, ItemData.@Nullable TrimEntry trim) {
        if (trim == null || !(meta instanceof ArmorMeta armor)) {
            return null;
        }
        if (!trim.present()) {
            armor.setTrim(null);
            return null;
        }
        NamespacedKey materialKey = KeyParser.parse(trim.material());
        TrimMaterial material = materialKey == null ? null : Registry.TRIM_MATERIAL.get(materialKey);
        if (material == null) {
            return Problem.of(EditProblem.TRIM_MATERIAL_UNKNOWN, trim.material());
        }
        NamespacedKey patternKey = KeyParser.parse(trim.pattern());
        TrimPattern pattern = patternKey == null ? null : Registry.TRIM_PATTERN.get(patternKey);
        if (pattern == null) {
            return Problem.of(EditProblem.TRIM_PATTERN_UNKNOWN, trim.pattern());
        }
        armor.setTrim(new ArmorTrim(material, pattern));
        return null;
    }

    private static boolean isItemNameUnchanged(ItemMeta meta, @Nullable String edited, NBTManagerSettings settings) {
        String stored = meta.hasItemName()
                ? RichText.serialize(meta.itemName(), RichText.Kind.ITEM_NAME, settings.stripDefaultItalic()) : null;
        return Objects.equals(stored, edited);
    }

    private static void applyItemName(ItemMeta meta, ItemData.General general, NBTManagerSettings settings) {
        String itemName = general.itemName();
        meta.itemName(itemName == null
                ? null : RichText.parse(itemName, RichText.Kind.ITEM_NAME, settings.stripDefaultItalic()));
    }

    /**
     * Applies the stack size and the durability. The durability is applied only to an item that really has one:
     * the {@code damageable} flag of the patch is the client's claim and is checked against the item.
     *
     * <p>A stack of damageable items shares one durability value in the game; the combination is allowed.
     */
    private static @Nullable Problem applyStackAndDurability(ItemStack target, ItemMeta meta,
            ItemData.General general) {
        Integer maxStackSize = general.maxStackSize();
        if (maxStackSize != null && (maxStackSize < MIN_STACK_SIZE || maxStackSize > MAX_STACK_SIZE)) {
            return Problem.of(EditProblem.STACK_SIZE_RANGE, MIN_STACK_SIZE, MAX_STACK_SIZE);
        }
        meta.setMaxStackSize(maxStackSize);

        if (general.damageable() && meta instanceof Damageable durability && hasDurability(target, durability)) {
            Integer maxDamage = general.maxDamage();
            if (general.damage() < 0 || general.damage() > MAX_DURABILITY) {
                return Problem.of(EditProblem.DAMAGE_RANGE, MAX_DURABILITY);
            }
            if (maxDamage != null && (maxDamage < 1 || maxDamage > MAX_DURABILITY)) {
                return Problem.of(EditProblem.MAX_DAMAGE_RANGE, MAX_DURABILITY);
            }
            int effectiveMax = maxDamage != null ? maxDamage : target.getType().getMaxDurability();
            if (effectiveMax > 0 && general.damage() > effectiveMax) {
                return Problem.of(EditProblem.DAMAGE_ABOVE_MAX, effectiveMax);
            }
            durability.setMaxDamage(maxDamage);
            durability.setDamage(general.damage());
        }
        return null;
    }

    /** Returns true if the item has a durability: by its type or by an explicit max damage. */
    private static boolean hasDurability(ItemStack target, Damageable meta) {
        return target.getType().getMaxDurability() > 0 || meta.hasMaxDamage();
    }

    private static @Nullable Problem applyAppearance(ItemMeta meta, ItemData.General general) {
        meta.setUnbreakable(general.unbreakable());

        GlintMode glint = GlintMode.fromId(general.glint());
        if (glint == null) {
            return Problem.of(EditProblem.GLINT_UNKNOWN, general.glint());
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
                return Problem.of(EditProblem.RARITY_UNKNOWN, general.rarity());
            }
        }

        if (general.itemModel().isEmpty()) {
            meta.setItemModel(null);
        } else {
            NamespacedKey model = KeyParser.parse(general.itemModel());
            if (model == null) {
                return Problem.of(EditProblem.ITEM_MODEL_INVALID, general.itemModel());
            }
            meta.setItemModel(model);
        }
        return applyModelData(meta, general.modelData());
    }

    private static @Nullable Problem applyModelData(ItemMeta meta, ItemData.@Nullable ModelData model) {
        if (model == null || (model.floats().isEmpty() && model.flags().isEmpty() && model.strings().isEmpty())) {
            meta.setCustomModelDataComponent(null);
            return null;
        }
        for (float value : model.floats()) {
            if (!Float.isFinite(value)) {
                return Problem.of(EditProblem.MODEL_FLOATS_NOT_FINITE);
            }
        }
        CustomModelDataComponent component = meta.getCustomModelDataComponent();
        component.setFloats(model.floats());
        component.setFlags(model.flags());
        component.setStrings(model.strings());
        meta.setCustomModelDataComponent(component);
        return null;
    }

    private static @Nullable Problem applyAmount(ItemStack target, int amount) {
        if (amount == target.getAmount()) {
            return null;
        }
        if (amount < MIN_STACK_SIZE || amount > MAX_STACK_SIZE) {
            return Problem.of(EditProblem.AMOUNT_RANGE, MIN_STACK_SIZE, MAX_STACK_SIZE);
        }
        if (amount > target.getMaxStackSize()) {
            return Problem.of(EditProblem.AMOUNT_ABOVE_STACK, target.getMaxStackSize());
        }
        target.setAmount(amount);
        return null;
    }

    // ---------- Lore ----------

    private static @Nullable Problem applyLore(ItemMeta meta, ItemData.Lore section, NBTManagerSettings settings) {
        Problem error = applyCustomName(meta, section.customName(), settings);
        return error != null ? error : applyLoreLines(meta, section.lines(), settings);
    }

    /** Sets the custom name unless the text is the one the editor showed, see {@link #applyGeneral}. */
    private static @Nullable Problem applyCustomName(ItemMeta meta, @Nullable String customName,
            NBTManagerSettings settings) {
        boolean strip = settings.stripDefaultItalic();
        Component stored = meta.displayName();
        String storedText = stored == null ? null : RichText.serialize(stored, RichText.Kind.CUSTOM_NAME, strip);
        if (Objects.equals(storedText, customName)) {
            return null;
        }
        Problem error = checkText(customName, EditProblem.CUSTOM_NAME_TOO_LONG, settings);
        if (error == null) {
            meta.displayName(customName == null
                    ? null : RichText.parse(customName, RichText.Kind.CUSTOM_NAME, strip));
        }
        return error;
    }

    /** Sets the lore unless the lines are the ones the editor showed, see {@link #applyGeneral}. */
    private static @Nullable Problem applyLoreLines(ItemMeta meta, List<String> lines, NBTManagerSettings settings) {
        List<Component> stored = meta.lore();
        if (lines.equals(stored == null ? List.of() : LoreSerializer.serialize(stored, settings.stripDefaultItalic()))) {
            return null;
        }
        if (lines.size() > settings.maxLoreLines()) {
            return Problem.of(EditProblem.LORE_TOO_MANY_LINES, settings.maxLoreLines());
        }
        for (String line : lines) {
            Problem error = checkText(line, EditProblem.LORE_LINE_TOO_LONG, settings);
            if (error != null) {
                return error;
            }
        }
        List<Component> lore = RichText.parseLore(lines, settings.stripDefaultItalic());
        if (lore.size() > settings.maxLoreLines()) {
            return Problem.of(EditProblem.LORE_TOO_MANY_LINES_AFTER_BREAKS, settings.maxLoreLines());
        }
        meta.lore(lore.isEmpty() ? null : lore);
        return null;
    }

    // ---------- Enchantments ----------

    private static @Nullable Problem applyEnchants(ItemStack target, ItemMeta meta, ItemData.Enchants enchants,
            NBTManagerSettings settings) {
        Map<Enchantment, Integer> regular = new LinkedHashMap<>();
        Problem error = collectEnchants(enchants.enchantments(), regular, settings);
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
            if (error == null && !settings.allowUnsafeEnchantments()) {
                // A book holds its enchantments for later: only the level and the conflicts are checked.
                error = checkSafe(null, stored);
            }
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

    private static @Nullable Problem collectEnchants(List<ItemData.EnchantEntry> entries,
            Map<Enchantment, Integer> into, NBTManagerSettings settings) {
        for (ItemData.EnchantEntry entry : entries) {
            NamespacedKey key = KeyParser.parse(entry.key());
            Enchantment enchantment = key == null ? null : Registry.ENCHANTMENT.get(key);
            if (enchantment == null) {
                return Problem.of(EditProblem.ENCHANT_UNKNOWN, entry.key());
            }
            if (entry.level() < 1 || entry.level() > settings.maxEnchantmentLevel()) {
                return Problem.of(EditProblem.ENCHANT_LEVEL_RANGE, settings.maxEnchantmentLevel());
            }
            if (into.put(enchantment, entry.level()) != null) {
                return Problem.of(EditProblem.ENCHANT_DUPLICATE, entry.key());
            }
        }
        return null;
    }

    /**
     * Checks vanilla limits: level, conflicts and, when {@code target} is given, whether the item can receive the
     * enchantment.
     */
    private static @Nullable Problem checkSafe(@Nullable ItemStack target, Map<Enchantment, Integer> enchants) {
        List<Enchantment> chosen = new ArrayList<>(enchants.keySet());
        for (int i = 0; i < chosen.size(); i++) {
            Enchantment enchantment = chosen.get(i);
            String name = enchantment.getKey().asString();
            if (enchants.get(enchantment) > enchantment.getMaxLevel()) {
                return Problem.of(EditProblem.ENCHANT_LEVEL_TOO_HIGH, name);
            }
            if (target != null && !enchantment.canEnchantItem(target)) {
                return Problem.of(EditProblem.ENCHANT_NOT_APPLICABLE, name);
            }
            for (int j = i + 1; j < chosen.size(); j++) {
                if (enchantment.conflictsWith(chosen.get(j))) {
                    return Problem.of(EditProblem.ENCHANT_CONFLICT, name, chosen.get(j).getKey().asString());
                }
            }
        }
        return null;
    }

    // ---------- Attributes ----------

    private static @Nullable Problem applyAttributes(ItemMeta meta, List<ItemData.AttributeEntry> entries) {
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
            Problem error = checkAttribute(entry, attribute, id, operation, slot);
            if (error != null) {
                return error;
            }
            // Both keys are normalised, so "attack_damage" and "minecraft:attack_damage" count as one.
            if (!seen.add(attributeKey.asString() + "|" + id.asString())) {
                return Problem.of(EditProblem.MODIFIER_DUPLICATE, id.asString(), attributeKey.asString());
            }
            modifiers.put(attribute, new AttributeModifier(id, entry.amount(), operation.toBukkit(),
                    slot.toBukkit()));
        }
        meta.setAttributeModifiers(modifiers);
        return null;
    }

    private static @Nullable Problem checkAttribute(ItemData.AttributeEntry entry, @Nullable Attribute attribute,
            @Nullable NamespacedKey id, @Nullable AttributeOperation operation, @Nullable AttributeSlot slot) {
        if (attribute == null) {
            return Problem.of(EditProblem.ATTRIBUTE_UNKNOWN, entry.attribute());
        }
        if (id == null) {
            return Problem.of(EditProblem.MODIFIER_ID_INVALID, entry.id());
        }
        if (operation == null) {
            return Problem.of(EditProblem.OPERATION_UNKNOWN, entry.operation());
        }
        if (slot == null) {
            return Problem.of(EditProblem.SLOT_UNKNOWN, entry.slot());
        }
        if (!Double.isFinite(entry.amount()) || Math.abs(entry.amount()) > MAX_ATTRIBUTE_AMOUNT) {
            return Problem.of(EditProblem.ATTRIBUTE_AMOUNT_RANGE, (long) MAX_ATTRIBUTE_AMOUNT);
        }
        return null;
    }

    // ---------- Tooltip ----------

    private static @Nullable Problem applyTooltip(ItemMeta meta, ItemData.Tooltip tooltip) {
        List<ItemFlag> flags = new ArrayList<>();
        for (String name : tooltip.flags()) {
            try {
                flags.add(ItemFlag.valueOf(name));
            } catch (IllegalArgumentException ex) {
                return Problem.of(EditProblem.FLAG_UNKNOWN, name);
            }
        }
        for (ItemFlag flag : ItemFlag.values()) {
            meta.removeItemFlags(flag);
        }
        for (ItemFlag flag : flags) {
            meta.addItemFlags(flag);
        }
        meta.setHideTooltip(tooltip.hideTooltip());
        if (tooltip.style().isEmpty()) {
            meta.setTooltipStyle(null);
            return null;
        }
        NamespacedKey style = KeyParser.parse(tooltip.style());
        if (style == null) {
            return Problem.of(EditProblem.KEY_INVALID, tooltip.style());
        }
        meta.setTooltipStyle(style);
        return null;
    }

    // ---------- Persistent data ----------

    private static @Nullable Problem applyData(ItemMeta meta, List<ItemData.DataEntry> entries,
            List<String> removed) {
        PersistentDataContainer container = meta.getPersistentDataContainer();
        for (String raw : removed) {
            NamespacedKey key = KeyParser.parse(raw);
            if (key == null) {
                return Problem.of(EditProblem.DATA_KEY_INVALID, raw);
            }
            container.remove(key);
        }
        for (ItemData.DataEntry entry : entries) {
            NamespacedKey key = KeyParser.parse(entry.key());
            DataType type = DataType.fromId(entry.type());
            if (key == null) {
                return Problem.of(EditProblem.DATA_KEY_INVALID, entry.key());
            }
            if (type == null) {
                return Problem.of(EditProblem.DATA_TYPE_UNKNOWN, entry.type());
            }
            Problem error = setData(container, key, type, entry.value());
            if (error != null) {
                return error;
            }
        }
        return null;
    }

    private static @Nullable Problem setData(PersistentDataContainer container, NamespacedKey key, DataType type,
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
            return Problem.of(EditProblem.DATA_VALUE_INVALID, value, type.name().toLowerCase(Locale.ROOT),
                    key.asString());
        }
        return null;
    }

    // ---------- Shared ----------

    private static @Nullable Problem checkText(@Nullable String text, EditProblem tooLong,
            NBTManagerSettings settings) {
        if (text != null && text.length() > settings.maxTextLength()) {
            return Problem.of(tooLong, settings.maxTextLength());
        }
        return null;
    }
}
