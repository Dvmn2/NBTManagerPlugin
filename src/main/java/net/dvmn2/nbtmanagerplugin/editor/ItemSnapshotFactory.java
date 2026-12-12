package net.dvmn2.nbtmanagerplugin.editor;

import com.google.common.collect.Multimap;
import net.dvmn2.nbtmanagerplugin.NBTManagerSettings;
import net.dvmn2.nbtmanagerplugin.model.AttributeOperation;
import net.dvmn2.nbtmanagerplugin.model.AttributeSlot;
import net.dvmn2.nbtmanagerplugin.model.DataType;
import net.dvmn2.nbtmanagerplugin.model.GlintMode;
import net.dvmn2.nbtmanagerplugin.model.ItemData;
import net.dvmn2.nbtmanagerplugin.network.Channels;
import net.kyori.adventure.text.Component;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ArmorMeta;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.inventory.meta.Repairable;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Reads the editable state of an item into an {@link ItemData} snapshot. Main thread only.
 */
public final class ItemSnapshotFactory {

    private static final List<String> ALL_FLAG_NAMES = Arrays.stream(ItemFlag.values())
            .map(Enum::name)
            .toList();

    private ItemSnapshotFactory() {
    }

    /** Returns the names of every item flag the server knows; the client builds its toggles from them. */
    public static List<String> allFlagNames() {
        return ALL_FLAG_NAMES;
    }

    /** Builds the snapshot of a non-air item. */
    public static ItemData create(ItemStack item, NBTManagerSettings settings) {
        ItemMeta meta = item.getItemMeta();
        boolean strip = settings.stripDefaultItalic();
        return new ItemData(
                general(item, meta, strip),
                lore(meta, strip),
                enchants(meta),
                attributes(meta),
                new ItemData.Tooltip(meta.isHideTooltip(), flags(meta),
                        meta.hasTooltipStyle() ? meta.getTooltipStyle().asString() : ""),
                data(meta),
                List.of(),
                SpecialReader.read(item, meta),
                ComponentReader.equipment(item),
                ComponentReader.food(item),
                ComponentReader.weapon(item));
    }

    private static ItemData.General general(ItemStack item, ItemMeta meta, boolean strip) {
        String itemNameText = meta.hasItemName()
                ? RichText.serialize(meta.itemName(), RichText.Kind.ITEM_NAME, strip) : null;
        Integer maxStackSize = meta.hasMaxStackSize() ? meta.getMaxStackSize() : null;

        boolean damageable = item.getType().getMaxDurability() > 0
                || (meta instanceof Damageable probe && probe.hasMaxDamage());
        int damage = 0;
        Integer maxDamage = null;
        if (damageable && meta instanceof Damageable durability) {
            damage = durability.getDamage();
            maxDamage = durability.hasMaxDamage() ? durability.getMaxDamage() : null;
        }

        return new ItemData.General(itemNameText, item.getAmount(), maxStackSize,
                damageable, damage, maxDamage, meta.isUnbreakable(), glint(meta).getId(),
                meta.hasRarity() ? meta.getRarity().name().toLowerCase(Locale.ROOT) : "",
                meta.hasItemModel() ? meta.getItemModel().asString() : "",
                modelData(meta),
                meta instanceof Repairable repairable ? repairable.getRepairCost() : 0,
                color(meta),
                trim(meta));
    }

    /** Returns the dye color of leather armor or a potion, or null for an item that cannot have one. */
    private static ItemData.@Nullable ColorEntry color(ItemMeta meta) {
        if (meta instanceof LeatherArmorMeta leather) {
            return leather.isDyed() ? new ItemData.ColorEntry(true, leather.getColor().asRGB())
                    : new ItemData.ColorEntry(false, 0);
        }
        if (meta instanceof PotionMeta potion) {
            return potion.hasColor() ? new ItemData.ColorEntry(true, potion.getColor().asRGB())
                    : new ItemData.ColorEntry(false, 0);
        }
        return null;
    }

    private static ItemData.@Nullable TrimEntry trim(ItemMeta meta) {
        if (!(meta instanceof ArmorMeta armor)) {
            return null;
        }
        ArmorTrim trim = armor.hasTrim() ? armor.getTrim() : null;
        if (trim == null) {
            return new ItemData.TrimEntry(false, "", "");
        }
        return new ItemData.TrimEntry(true, trim.getMaterial().getKey().asString(),
                trim.getPattern().getKey().asString());
    }

    private static GlintMode glint(ItemMeta meta) {
        if (!meta.hasEnchantmentGlintOverride()) {
            return GlintMode.DEFAULT;
        }
        return Boolean.TRUE.equals(meta.getEnchantmentGlintOverride()) ? GlintMode.ON : GlintMode.OFF;
    }

    private static ItemData.@Nullable ModelData modelData(ItemMeta meta) {
        if (!meta.hasCustomModelDataComponent()) {
            return null;
        }
        CustomModelDataComponent component = meta.getCustomModelDataComponent();
        return new ItemData.ModelData(
                List.copyOf(component.getFloats()),
                List.copyOf(component.getFlags()),
                List.copyOf(component.getStrings()));
    }

    private static ItemData.Lore lore(ItemMeta meta, boolean strip) {
        Component customName = meta.displayName();
        String customNameText = customName == null
                ? null : RichText.serialize(customName, RichText.Kind.CUSTOM_NAME, strip);
        List<Component> lore = meta.lore();
        if (lore == null) {
            return new ItemData.Lore(customNameText, List.of());
        }
        return new ItemData.Lore(customNameText, List.copyOf(LoreSerializer.serialize(lore, strip)));
    }

    private static ItemData.Enchants enchants(ItemMeta meta) {
        List<ItemData.EnchantEntry> regular = enchantEntries(meta.getEnchants());
        if (meta instanceof EnchantmentStorageMeta storage) {
            return new ItemData.Enchants(regular, true, enchantEntries(storage.getStoredEnchants()));
        }
        return new ItemData.Enchants(regular, false, List.of());
    }

    private static List<ItemData.EnchantEntry> enchantEntries(Map<Enchantment, Integer> map) {
        return map.entrySet().stream()
                .map(entry -> new ItemData.EnchantEntry(entry.getKey().getKey().asString(), entry.getValue()))
                .sorted(Comparator.comparing(ItemData.EnchantEntry::key))
                .toList();
    }

    private static List<ItemData.AttributeEntry> attributes(ItemMeta meta) {
        Multimap<Attribute, AttributeModifier> modifiers = meta.getAttributeModifiers();
        if (modifiers == null) {
            return List.of();
        }
        List<ItemData.AttributeEntry> entries = new ArrayList<>();
        for (Map.Entry<Attribute, AttributeModifier> entry : modifiers.entries()) {
            AttributeModifier modifier = entry.getValue();
            entries.add(new ItemData.AttributeEntry(
                    entry.getKey().getKey().asString(),
                    modifier.getKey().asString(),
                    modifier.getAmount(),
                    AttributeOperation.fromBukkit(modifier.getOperation()).getId(),
                    AttributeSlot.fromBukkit(modifier.getSlotGroup()).getWireName()));
        }
        return List.copyOf(entries);
    }

    private static List<String> flags(ItemMeta meta) {
        return meta.getItemFlags().stream().map(Enum::name).sorted().toList();
    }

    /**
     * Lists the persistent data entries of supported types, sorted by key. Entries of other types, entries with
     * oversized values and entries beyond the protocol limit are left out; the patch never removes a key it was not
     * told about, so they stay untouched. The keys are sorted before the limit applies, so the same entries are
     * listed every time the item is opened.
     */
    private static List<ItemData.DataEntry> data(ItemMeta meta) {
        PersistentDataContainer container = meta.getPersistentDataContainer();
        List<NamespacedKey> keys = new ArrayList<>(container.getKeys());
        keys.sort(Comparator.comparing(NamespacedKey::asString));
        List<ItemData.DataEntry> entries = new ArrayList<>();
        for (NamespacedKey key : keys) {
            if (entries.size() >= Channels.MAX_ENTRIES) {
                break;
            }
            ItemData.DataEntry entry = dataEntry(container, key);
            if (entry != null) {
                entries.add(entry);
            }
        }
        return List.copyOf(entries);
    }

    private static ItemData.@Nullable DataEntry dataEntry(PersistentDataContainer container, NamespacedKey key) {
        for (DataType type : DataType.values()) {
            PersistentDataType<?, ?> persistentType = type.getPersistentType();
            if (!container.has(key, persistentType)) {
                continue;
            }
            String value = String.valueOf(container.get(key, persistentType));
            if (value.getBytes(StandardCharsets.UTF_8).length > Channels.MAX_VALUE_BYTES) {
                return null;
            }
            return new ItemData.DataEntry(key.asString(), type.getId(), value);
        }
        return null;
    }
}
