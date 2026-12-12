package net.dvmn2.nbtmanagerplugin.network;

import net.dvmn2.nbtmanagerplugin.model.EditResult;
import net.dvmn2.nbtmanagerplugin.model.EquipmentData;
import net.dvmn2.nbtmanagerplugin.model.FoodData;
import net.dvmn2.nbtmanagerplugin.model.ItemData;
import net.dvmn2.nbtmanagerplugin.model.ItemPatch;
import net.dvmn2.nbtmanagerplugin.model.PreviewRequest;
import net.dvmn2.nbtmanagerplugin.model.Problem;
import net.dvmn2.nbtmanagerplugin.model.SlotFingerprint;
import net.dvmn2.nbtmanagerplugin.model.SpecialData;
import net.dvmn2.nbtmanagerplugin.model.Tab;
import net.dvmn2.nbtmanagerplugin.model.WeaponData;
import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Encoders and decoders of every plugin-mod message. Used from any thread; stateless.
 *
 * <p>All messages start with {@code VarInt protocol}. Strings are {@code VarInt} byte length plus UTF-8.
 * Floats and doubles are big-endian IEEE 754.
 *
 * <pre>
 * S2C hello  (dvmn2:nbtm_hello)
 *   VarInt protocol, VarInt tabMask, VarInt maxTextLength, VarInt maxLoreLines, VarInt maxEnchantLevel
 *
 * C2S open   (dvmn2:nbtm_open)
 *   VarInt protocol, VarInt slot
 *
 * S2C item   (dvmn2:nbtm_item)
 *   VarInt protocol, VarInt slot, VarLong fingerprint, VarInt tabMask, String itemType,
 *   VarInt flagCount, String[] allFlags,
 *   VarInt slotCount, { VarInt slot, VarLong fingerprint }[slotCount]   (inventory slots other than the opened one;
 *   empty when the player may not edit the Food tab), then the sections General, Lore, Enchants, Attributes,
 *   Tooltip, Data, Special, Equipment, Food, Weapon (see below)
 *
 * C2S save   (dvmn2:nbtm_save)
 *   VarInt protocol, VarInt slot, VarLong fingerprint, VarInt sectionMask, then only the
 *   sections whose tab bit is set, in the same order; the Data section is
 *   VarInt setCount, DataEntry[] sets, VarInt removeCount, String[] removedKeys
 *   (the Special, Equipment, Food and Weapon sections are the same in both directions)
 *
 * S2C result (dvmn2:nbtm_result)
 *   VarInt protocol, VarInt resultId, VarInt problemId (0 = none), VarInt argCount, String[argCount] args
 *   (problemId is an EditProblem id; the args fill the placeholders of its message)
 *
 * C2S preview (dvmn2:nbtm_preview_req)
 *   VarInt protocol, VarInt requestId, VarInt count, { VarInt kind, String text }[]
 *   kind: 0 custom name, 1 item name, 2 one lore line, 3 whole lore (lines separated by '\n')
 *
 * S2C preview (dvmn2:nbtm_preview_res)
 *   VarInt protocol, VarInt requestId, VarInt count, String[] componentJson
 *   (kind 3 is answered with a JSON array holding one component per stored lore line)
 *
 * Sections
 *   General:    Boolean hasItemName, [String]; VarInt amount;
 *               Boolean hasMaxStackSize, [VarInt]; Boolean damageable,
 *               [VarInt damage, Boolean hasMaxDamage, [VarInt]]; Boolean unbreakable; VarInt glint;
 *               String rarity; String itemModel; Boolean hasModelData,
 *               [VarInt n, Float[n]; VarInt n, Boolean[n]; VarInt n, String[n]];
 *               VarInt repairCost; Boolean colorSupported, [Boolean hasColor, [VarInt rgb]];
 *               Boolean trimSupported, [Boolean hasTrim, [String material, String pattern]]
 *   Lore:       Boolean hasCustomName, [String]; VarInt n, String[n] lines
 *   Enchants:   VarInt n, { String key, VarInt level }[n]; Boolean storedSupported,
 *               [VarInt n, { String key, VarInt level }[n]]
 *   Attributes: VarInt n, { String attribute, String id, Double amount, VarInt operation, String slot }[n]
 *   Tooltip:    Boolean hideTooltip; VarInt n, String[n] flags; String style
 *   Data:       VarInt n, { String key, VarInt type, String value }[n]
 *   Special:    see {@link SpecialCodec}
 *   Equipment, Food, Weapon: see {@link ComponentCodec}
 * </pre>
 */
public final class Packets {

    /** Returned by {@link #readOpen} for a malformed or foreign-version message. */
    public static final int NO_SLOT = -1;

    private Packets() {
    }

    private interface Body {
        void write(DataOutputStream out) throws IOException;
    }

    // ---------- S2C encoding ----------

    /** Encodes the hello message. */
    public static byte[] hello(int tabMask, int maxTextLength, int maxLoreLines, int maxEnchantLevel) {
        return Objects.requireNonNull(write(out -> {
            Wire.writeVarInt(out, Channels.PROTOCOL);
            Wire.writeVarInt(out, tabMask);
            Wire.writeVarInt(out, maxTextLength);
            Wire.writeVarInt(out, maxLoreLines);
            Wire.writeVarInt(out, maxEnchantLevel);
        }));
    }

    /**
     * Encodes an item snapshot.
     *
     * @return the message, or null if the item does not fit the protocol limits
     */
    public static @Nullable byte[] item(int slot, long fingerprint, int tabMask, String itemType,
            List<String> allFlags, List<SlotFingerprint> slotFingerprints, ItemData data) {
        return write(out -> {
            Wire.writeVarInt(out, Channels.PROTOCOL);
            Wire.writeVarInt(out, slot);
            Wire.writeVarLong(out, fingerprint);
            Wire.writeVarInt(out, tabMask);
            Wire.writeString(out, itemType, Channels.MAX_ID_BYTES);
            WireIo.writeStrings(out, allFlags, Channels.MAX_FLAGS, Channels.MAX_ID_BYTES);
            writeSlotFingerprints(out, slotFingerprints);
            writeGeneral(out, Objects.requireNonNull(data.general()));
            writeLore(out, Objects.requireNonNull(data.lore()));
            writeEnchants(out, Objects.requireNonNull(data.enchants()));
            writeAttributes(out, data.attributes());
            writeTooltip(out, Objects.requireNonNull(data.tooltip()));
            writeDataEntries(out, data.data());
            SpecialCodec.write(out, Objects.requireNonNull(data.special()));
            ComponentCodec.writeEquipment(out, Objects.requireNonNull(data.equipment()));
            ComponentCodec.writeFood(out, Objects.requireNonNull(data.food()));
            ComponentCodec.writeWeapon(out, Objects.requireNonNull(data.weapon()));
        });
    }

    /** Encodes an outcome with the reason of a rejection, if any. */
    public static byte[] result(EditResult result, @Nullable Problem problem) {
        return Objects.requireNonNull(write(out -> {
            Wire.writeVarInt(out, Channels.PROTOCOL);
            Wire.writeVarInt(out, result.getId());
            Wire.writeVarInt(out, problem == null ? 0 : problem.code().getId());
            List<String> args = problem == null ? List.of() : problem.args();
            Wire.writeVarInt(out, args.size());
            for (String arg : args) {
                Wire.writeString(out, arg, Channels.MAX_PROBLEM_ARG_BYTES);
            }
        }));
    }

    /**
     * Encodes rendered preview lines.
     *
     * @return the message, or null if a line does not fit the protocol limits
     */
    public static @Nullable byte[] previewReply(int requestId, List<String> componentJson) {
        return write(out -> {
            Wire.writeVarInt(out, Channels.PROTOCOL);
            Wire.writeVarInt(out, requestId);
            WireIo.writeStrings(out, componentJson, Channels.MAX_PREVIEW_ENTRIES, Channels.MAX_JSON_BYTES);
        });
    }

    // ---------- C2S decoding ----------

    /** Decodes an open request; returns {@link #NO_SLOT} when it is malformed or of another version. */
    public static int readOpen(byte[] message) {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(message))) {
            if (Wire.readVarInt(in) != Channels.PROTOCOL) {
                return NO_SLOT;
            }
            return Wire.readVarInt(in);
        } catch (IOException ex) {
            return NO_SLOT;
        }
    }

    /** Decodes a save request; returns null when it is malformed or of another version. */
    public static @Nullable ItemPatch readSave(byte[] message) {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(message))) {
            if (Wire.readVarInt(in) != Channels.PROTOCOL) {
                return null;
            }
            int slot = Wire.readVarInt(in);
            long fingerprint = Wire.readVarLong(in);
            int mask = Wire.readVarInt(in);
            if ((mask & ~Tab.getAllMask()) != 0) {
                return null;
            }
            ItemData.General general = Tab.GENERAL.isIn(mask) ? readGeneral(in) : null;
            ItemData.Lore lore = Tab.LORE.isIn(mask) ? readLore(in) : null;
            ItemData.Enchants enchants = Tab.ENCHANTMENTS.isIn(mask) ? readEnchants(in) : null;
            List<ItemData.AttributeEntry> attributes = Tab.ATTRIBUTES.isIn(mask) ? readAttributes(in) : List.of();
            ItemData.Tooltip tooltip = Tab.TOOLTIP.isIn(mask) ? readTooltip(in) : null;
            List<ItemData.DataEntry> data = List.of();
            List<String> removed = List.of();
            if (Tab.DATA.isIn(mask)) {
                data = readDataEntries(in);
                removed = WireIo.readStrings(in, Channels.MAX_ENTRIES, Channels.MAX_ID_BYTES);
            }
            SpecialData special = Tab.SPECIAL.isIn(mask) ? SpecialCodec.read(in) : null;
            EquipmentData equipment = Tab.EQUIPMENT.isIn(mask) ? ComponentCodec.readEquipment(in) : null;
            FoodData food = Tab.FOOD.isIn(mask) ? ComponentCodec.readFood(in) : null;
            WeaponData weapon = Tab.WEAPON.isIn(mask) ? ComponentCodec.readWeapon(in) : null;
            ItemData sections = new ItemData(general, lore, enchants, attributes, tooltip, data, removed,
                    special, equipment, food, weapon);
            return new ItemPatch(slot, fingerprint, mask, sections);
        } catch (IOException ex) {
            return null;
        }
    }

    /** Decodes a preview request; returns null when it is malformed or of another version. */
    public static @Nullable PreviewRequest readPreview(byte[] message) {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(message))) {
            if (Wire.readVarInt(in) != Channels.PROTOCOL) {
                return null;
            }
            int requestId = Wire.readVarInt(in);
            int count = WireIo.readCount(in, Channels.MAX_PREVIEW_ENTRIES);
            List<PreviewRequest.Entry> entries = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                int kind = Wire.readVarInt(in);
                entries.add(new PreviewRequest.Entry(kind, Wire.readString(in, Channels.MAX_PREVIEW_TEXT_BYTES)));
            }
            return new PreviewRequest(requestId, List.copyOf(entries));
        } catch (IOException ex) {
            return null;
        }
    }

    // ---------- Section writers ----------

    private static void writeGeneral(DataOutputStream out, ItemData.General general) throws IOException {
        WireIo.writeOptionalString(out, general.itemName(), Channels.MAX_TEXT_BYTES);
        Wire.writeVarInt(out, general.amount());
        Integer maxStackSize = general.maxStackSize();
        out.writeBoolean(maxStackSize != null);
        if (maxStackSize != null) {
            Wire.writeVarInt(out, maxStackSize);
        }
        out.writeBoolean(general.damageable());
        if (general.damageable()) {
            Wire.writeVarInt(out, general.damage());
            Integer maxDamage = general.maxDamage();
            out.writeBoolean(maxDamage != null);
            if (maxDamage != null) {
                Wire.writeVarInt(out, maxDamage);
            }
        }
        out.writeBoolean(general.unbreakable());
        Wire.writeVarInt(out, general.glint());
        Wire.writeString(out, general.rarity(), Channels.MAX_ID_BYTES);
        Wire.writeString(out, general.itemModel(), Channels.MAX_ID_BYTES);
        writeModelData(out, general.modelData());
        Wire.writeVarInt(out, general.repairCost());
        writeColor(out, general.color());
        writeTrim(out, general.trim());
    }

    private static void writeColor(DataOutputStream out, ItemData.@Nullable ColorEntry color) throws IOException {
        out.writeBoolean(color != null);
        if (color != null) {
            out.writeBoolean(color.present());
            if (color.present()) {
                Wire.writeVarInt(out, color.rgb());
            }
        }
    }

    private static void writeTrim(DataOutputStream out, ItemData.@Nullable TrimEntry trim) throws IOException {
        out.writeBoolean(trim != null);
        if (trim != null) {
            out.writeBoolean(trim.present());
            if (trim.present()) {
                Wire.writeString(out, trim.material(), Channels.MAX_ID_BYTES);
                Wire.writeString(out, trim.pattern(), Channels.MAX_ID_BYTES);
            }
        }
    }

    private static void writeSlotFingerprints(DataOutputStream out, List<SlotFingerprint> entries)
            throws IOException {
        WireIo.writeCount(out, entries.size(), Channels.MAX_SLOT_FINGERPRINTS);
        for (SlotFingerprint entry : entries) {
            Wire.writeVarInt(out, entry.slot());
            Wire.writeVarLong(out, entry.fingerprint());
        }
    }

    private static void writeLore(DataOutputStream out, ItemData.Lore lore) throws IOException {
        WireIo.writeOptionalString(out, lore.customName(), Channels.MAX_TEXT_BYTES);
        WireIo.writeStrings(out, lore.lines(), Channels.MAX_LORE_LINES, Channels.MAX_TEXT_BYTES);
    }

    private static void writeModelData(DataOutputStream out, @Nullable ItemData.ModelData model) throws IOException {
        out.writeBoolean(model != null);
        if (model == null) {
            return;
        }
        WireIo.writeCount(out, model.floats().size(), Channels.MAX_MODEL_VALUES);
        for (float value : model.floats()) {
            out.writeFloat(value);
        }
        WireIo.writeCount(out, model.flags().size(), Channels.MAX_MODEL_VALUES);
        for (boolean value : model.flags()) {
            out.writeBoolean(value);
        }
        WireIo.writeStrings(out, model.strings(), Channels.MAX_MODEL_VALUES, Channels.MAX_ID_BYTES);
    }

    private static void writeEnchants(DataOutputStream out, ItemData.Enchants enchants) throws IOException {
        writeEnchantList(out, enchants.enchantments());
        out.writeBoolean(enchants.storedSupported());
        if (enchants.storedSupported()) {
            writeEnchantList(out, enchants.stored());
        }
    }

    private static void writeEnchantList(DataOutputStream out, List<ItemData.EnchantEntry> entries)
            throws IOException {
        WireIo.writeCount(out, entries.size(), Channels.MAX_ENTRIES);
        for (ItemData.EnchantEntry entry : entries) {
            Wire.writeString(out, entry.key(), Channels.MAX_ID_BYTES);
            Wire.writeVarInt(out, entry.level());
        }
    }

    private static void writeAttributes(DataOutputStream out, List<ItemData.AttributeEntry> entries)
            throws IOException {
        WireIo.writeCount(out, entries.size(), Channels.MAX_ENTRIES);
        for (ItemData.AttributeEntry entry : entries) {
            Wire.writeString(out, entry.attribute(), Channels.MAX_ID_BYTES);
            Wire.writeString(out, entry.id(), Channels.MAX_ID_BYTES);
            out.writeDouble(entry.amount());
            Wire.writeVarInt(out, entry.operation());
            Wire.writeString(out, entry.slot(), Channels.MAX_ID_BYTES);
        }
    }

    private static void writeTooltip(DataOutputStream out, ItemData.Tooltip tooltip) throws IOException {
        out.writeBoolean(tooltip.hideTooltip());
        WireIo.writeStrings(out, tooltip.flags(), Channels.MAX_FLAGS, Channels.MAX_ID_BYTES);
        Wire.writeString(out, tooltip.style(), Channels.MAX_ID_BYTES);
    }

    private static void writeDataEntries(DataOutputStream out, List<ItemData.DataEntry> entries)
            throws IOException {
        WireIo.writeCount(out, entries.size(), Channels.MAX_ENTRIES);
        for (ItemData.DataEntry entry : entries) {
            Wire.writeString(out, entry.key(), Channels.MAX_ID_BYTES);
            Wire.writeVarInt(out, entry.type());
            Wire.writeString(out, entry.value(), Channels.MAX_VALUE_BYTES);
        }
    }

    // ---------- Section readers ----------

    private static ItemData.General readGeneral(DataInputStream in) throws IOException {
        String itemName = in.readBoolean() ? Wire.readString(in, Channels.MAX_TEXT_BYTES) : null;
        int amount = Wire.readVarInt(in);
        Integer maxStackSize = in.readBoolean() ? Wire.readVarInt(in) : null;
        boolean damageable = in.readBoolean();
        int damage = 0;
        Integer maxDamage = null;
        if (damageable) {
            damage = Wire.readVarInt(in);
            maxDamage = in.readBoolean() ? Wire.readVarInt(in) : null;
        }
        boolean unbreakable = in.readBoolean();
        int glint = Wire.readVarInt(in);
        String rarity = Wire.readString(in, Channels.MAX_ID_BYTES);
        String itemModel = Wire.readString(in, Channels.MAX_ID_BYTES);
        ItemData.ModelData modelData = in.readBoolean() ? readModelData(in) : null;
        int repairCost = Wire.readVarInt(in);
        ItemData.ColorEntry color = readColor(in);
        ItemData.TrimEntry trim = readTrim(in);
        return new ItemData.General(itemName, amount, maxStackSize, damageable, damage, maxDamage,
                unbreakable, glint, rarity, itemModel, modelData, repairCost, color, trim);
    }

    private static ItemData.@Nullable ColorEntry readColor(DataInputStream in) throws IOException {
        if (!in.readBoolean()) {
            return null;
        }
        return in.readBoolean() ? new ItemData.ColorEntry(true, Wire.readVarInt(in))
                : new ItemData.ColorEntry(false, 0);
    }

    private static ItemData.@Nullable TrimEntry readTrim(DataInputStream in) throws IOException {
        if (!in.readBoolean()) {
            return null;
        }
        if (!in.readBoolean()) {
            return new ItemData.TrimEntry(false, "", "");
        }
        String material = Wire.readString(in, Channels.MAX_ID_BYTES);
        return new ItemData.TrimEntry(true, material, Wire.readString(in, Channels.MAX_ID_BYTES));
    }

    private static ItemData.Lore readLore(DataInputStream in) throws IOException {
        String customName = in.readBoolean() ? Wire.readString(in, Channels.MAX_TEXT_BYTES) : null;
        return new ItemData.Lore(customName, WireIo.readStrings(in, Channels.MAX_LORE_LINES, Channels.MAX_TEXT_BYTES));
    }

    private static ItemData.ModelData readModelData(DataInputStream in) throws IOException {
        int floatCount = WireIo.readCount(in, Channels.MAX_MODEL_VALUES);
        List<Float> floats = new ArrayList<>(floatCount);
        for (int i = 0; i < floatCount; i++) {
            floats.add(in.readFloat());
        }
        int flagCount = WireIo.readCount(in, Channels.MAX_MODEL_VALUES);
        List<Boolean> flags = new ArrayList<>(flagCount);
        for (int i = 0; i < flagCount; i++) {
            flags.add(in.readBoolean());
        }
        List<String> strings = WireIo.readStrings(in, Channels.MAX_MODEL_VALUES, Channels.MAX_ID_BYTES);
        return new ItemData.ModelData(List.copyOf(floats), List.copyOf(flags), strings);
    }

    private static ItemData.Enchants readEnchants(DataInputStream in) throws IOException {
        List<ItemData.EnchantEntry> enchantments = readEnchantList(in);
        boolean storedSupported = in.readBoolean();
        List<ItemData.EnchantEntry> stored = storedSupported ? readEnchantList(in) : List.of();
        return new ItemData.Enchants(enchantments, storedSupported, stored);
    }

    private static List<ItemData.EnchantEntry> readEnchantList(DataInputStream in) throws IOException {
        int count = WireIo.readCount(in, Channels.MAX_ENTRIES);
        List<ItemData.EnchantEntry> entries = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String key = Wire.readString(in, Channels.MAX_ID_BYTES);
            entries.add(new ItemData.EnchantEntry(key, Wire.readVarInt(in)));
        }
        return List.copyOf(entries);
    }

    private static List<ItemData.AttributeEntry> readAttributes(DataInputStream in) throws IOException {
        int count = WireIo.readCount(in, Channels.MAX_ENTRIES);
        List<ItemData.AttributeEntry> entries = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String attribute = Wire.readString(in, Channels.MAX_ID_BYTES);
            String id = Wire.readString(in, Channels.MAX_ID_BYTES);
            double amount = in.readDouble();
            int operation = Wire.readVarInt(in);
            String slot = Wire.readString(in, Channels.MAX_ID_BYTES);
            entries.add(new ItemData.AttributeEntry(attribute, id, amount, operation, slot));
        }
        return List.copyOf(entries);
    }

    private static ItemData.Tooltip readTooltip(DataInputStream in) throws IOException {
        boolean hideTooltip = in.readBoolean();
        List<String> flags = WireIo.readStrings(in, Channels.MAX_FLAGS, Channels.MAX_ID_BYTES);
        return new ItemData.Tooltip(hideTooltip, flags, Wire.readString(in, Channels.MAX_ID_BYTES));
    }

    private static List<ItemData.DataEntry> readDataEntries(DataInputStream in) throws IOException {
        int count = WireIo.readCount(in, Channels.MAX_ENTRIES);
        List<ItemData.DataEntry> entries = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String key = Wire.readString(in, Channels.MAX_ID_BYTES);
            int type = Wire.readVarInt(in);
            entries.add(new ItemData.DataEntry(key, type, Wire.readString(in, Channels.MAX_VALUE_BYTES)));
        }
        return List.copyOf(entries);
    }

    // ---------- Helpers ----------

    private static @Nullable byte[] write(Body body) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            body.write(out);
        } catch (IOException ex) {
            // A limit was exceeded; the caller reports that the data does not fit the protocol.
            return null;
        }
        return bytes.toByteArray();
    }
}
