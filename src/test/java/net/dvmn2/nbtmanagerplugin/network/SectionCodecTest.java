package net.dvmn2.nbtmanagerplugin.network;

import net.dvmn2.nbtmanagerplugin.model.ComponentMode;
import net.dvmn2.nbtmanagerplugin.model.EffectEntry;
import net.dvmn2.nbtmanagerplugin.model.EquipmentData;
import net.dvmn2.nbtmanagerplugin.model.FoodData;
import net.dvmn2.nbtmanagerplugin.model.ItemData;
import net.dvmn2.nbtmanagerplugin.model.ItemPatch;
import net.dvmn2.nbtmanagerplugin.model.SlotFingerprint;
import net.dvmn2.nbtmanagerplugin.model.SpecialData;
import net.dvmn2.nbtmanagerplugin.model.Tab;
import net.dvmn2.nbtmanagerplugin.model.WeaponData;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SectionCodecTest {

    private interface Writer {
        void write(DataOutputStream out) throws IOException;
    }

    private static byte[] bytes(Writer writer) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            writer.write(out);
        }
        return bytes.toByteArray();
    }

    private static DataInputStream input(byte[] data) {
        return new DataInputStream(new ByteArrayInputStream(data));
    }

    private static SpecialData special(SpecialData.Potion potion, SpecialData.Stew stew, SpecialData.Book book,
            SpecialData.Skull skull, SpecialData.Compass compass, SpecialData.Horn horn,
            SpecialData.Axolotl axolotl, SpecialData.Fish fish, SpecialData.Rocket rocket,
            SpecialData.Star star, SpecialData.Banner banner) {
        return new SpecialData(potion, stew, book, skull, compass, horn, axolotl, fish, rocket, star, banner);
    }

    @Test
    void emptySpecialSectionIsElevenFlags() throws IOException {
        byte[] data = bytes(out -> SpecialCodec.write(out,
                special(null, null, null, null, null, null, null, null, null, null, null)));
        assertEquals(11, data.length);
        DataInputStream in = input(data);
        assertEquals(special(null, null, null, null, null, null, null, null, null, null, null),
                SpecialCodec.read(in));
        assertEquals(0, in.available());
    }

    @Test
    void fullSpecialSectionRoundTrips() throws IOException {
        SpecialData.Explosion explosion = new SpecialData.Explosion("star", List.of(0xFF0000, 0x00FF00),
                List.of(0x0000FF), true, false);
        SpecialData data = special(
                new SpecialData.Potion("minecraft:strong_healing",
                        List.of(new EffectEntry("minecraft:speed", -1, 2, true, false, true))),
                new SpecialData.Stew(List.of(EffectEntry.stew("minecraft:regeneration", 160))),
                new SpecialData.Book("Title", null, "tattered"),
                new SpecialData.Skull("Notch"),
                new SpecialData.Compass(new SpecialData.Lodestone("minecraft:the_nether", -100, 64, 30_000_000),
                        true),
                new SpecialData.Horn("minecraft:ponder_goat_horn"),
                new SpecialData.Axolotl("blue"),
                new SpecialData.Fish("kob", "red", "white"),
                new SpecialData.Rocket(3, List.of(explosion, explosion)),
                new SpecialData.Star(explosion),
                new SpecialData.Banner(true, "black",
                        List.of(new SpecialData.PatternEntry("minecraft:creeper", "lime"))));
        byte[] encoded = bytes(out -> SpecialCodec.write(out, data));
        DataInputStream in = input(encoded);
        assertEquals(data, SpecialCodec.read(in));
        assertEquals(0, in.available());
    }

    @Test
    void absentParts() throws IOException {
        SpecialData data = special(null, null, null, null,
                new SpecialData.Compass(null, false), null, null, null, null, new SpecialData.Star(null),
                new SpecialData.Banner(false, null, List.of()));
        DataInputStream in = input(bytes(out -> SpecialCodec.write(out, data)));
        assertEquals(data, SpecialCodec.read(in));
        assertEquals(0, in.available());
    }

    @Test
    void equipmentRoundTrips() throws IOException {
        EquipmentData data = new EquipmentData(ComponentMode.CUSTOM, "head", "minecraft:item.armor.equip_generic",
                "minecraft:custom_model", "", List.of("minecraft:zombie", "minecraft:skeleton"), true, false, true,
                false, true, "minecraft:item.shears.snip");
        DataInputStream in = input(bytes(out -> ComponentCodec.writeEquipment(out, data)));
        assertEquals(data, ComponentCodec.readEquipment(in));
        assertEquals(0, in.available());

        EquipmentData everyone = new EquipmentData(ComponentMode.REMOVED, "body", "a", "", "", null, false, false,
                false, false, false, "b");
        in = input(bytes(out -> ComponentCodec.writeEquipment(out, everyone)));
        assertNull(ComponentCodec.readEquipment(in).allowedEntities());
    }

    @Test
    void foodRoundTripsWithEveryEffectKind() throws IOException {
        List<FoodData.ConsumeEffect> effects = List.of(
                new FoodData.ConsumeEffect(FoodData.ConsumeEffect.APPLY_EFFECTS, 0.5f,
                        List.of(new EffectEntry("minecraft:poison", 100, 0, false, true, true)), List.of(), 0f, ""),
                new FoodData.ConsumeEffect(FoodData.ConsumeEffect.REMOVE_EFFECTS, 0f, List.of(),
                        List.of("minecraft:slowness"), 0f, ""),
                new FoodData.ConsumeEffect(FoodData.ConsumeEffect.CLEAR_EFFECTS, 0f, List.of(), List.of(), 0f, ""),
                new FoodData.ConsumeEffect(FoodData.ConsumeEffect.TELEPORT, 0f, List.of(), List.of(), 16f, ""),
                new FoodData.ConsumeEffect(FoodData.ConsumeEffect.PLAY_SOUND, 0f, List.of(), List.of(), 0f,
                        "minecraft:entity.generic.eat"));
        FoodData data = new FoodData(
                new FoodData.Food(ComponentMode.CUSTOM, 4, 2.4f, true),
                new FoodData.Consumable(ComponentMode.DEFAULT, 1.6f, "eat", "minecraft:entity.generic.eat", true,
                        effects),
                new FoodData.Remainder(ComponentMode.CUSTOM, new FoodData.Held("minecraft:bowl", 1), 7,
                        0x1234_5678_9ABCL));
        DataInputStream in = input(bytes(out -> ComponentCodec.writeFood(out, data)));
        assertEquals(data, ComponentCodec.readFood(in));
        assertEquals(0, in.available());
    }

    @Test
    void weaponRoundTrips() throws IOException {
        WeaponData data = new WeaponData(
                new WeaponData.Kinetic(ComponentMode.CUSTOM, 5, 10, 1.5f, -0.25f, "minecraft:a", "",
                        new WeaponData.Condition(100, 1f, 2f), null, new WeaponData.Condition(0, 0f, 0f)),
                new WeaponData.Piercing(ComponentMode.REMOVED, true, false, "", "minecraft:b"));
        DataInputStream in = input(bytes(out -> ComponentCodec.writeWeapon(out, data)));
        assertEquals(data, ComponentCodec.readWeapon(in));
        assertEquals(0, in.available());
    }

    @Test
    void unknownModeAndEffectKindAreMalformed() throws IOException {
        byte[] badMode = bytes(out -> Wire.writeVarInt(out, 9));
        assertThrows(IOException.class, () -> WireIo.readMode(input(badMode)));
        FoodData.ConsumeEffect unknown = new FoodData.ConsumeEffect(99, 0f, List.of(), List.of(), 0f, "");
        FoodData data = new FoodData(new FoodData.Food(ComponentMode.DEFAULT, 0, 0f, false),
                new FoodData.Consumable(ComponentMode.DEFAULT, 1f, "eat", "", true, List.of(unknown)),
                new FoodData.Remainder(ComponentMode.DEFAULT, null, -1, 0L));
        assertThrows(IOException.class, () -> bytes(out -> ComponentCodec.writeFood(out, data)));
    }

    @Test
    void collectionLimitsAreEnforcedBothWays() throws IOException {
        List<EffectEntry> tooMany = java.util.Collections.nCopies(Channels.MAX_EFFECTS + 1,
                new EffectEntry("minecraft:speed", 1, 0, false, true, true));
        assertThrows(IOException.class, () -> bytes(out -> WireIo.writeEffects(out, tooMany)));
        byte[] oversizedCount = bytes(out -> Wire.writeVarInt(out, Channels.MAX_EFFECTS + 1));
        assertThrows(IOException.class, () -> WireIo.readEffects(input(oversizedCount)));
    }

    @Test
    void saveReadsTheNewSectionsInOrder() throws IOException {
        SpecialData special = special(null, null, null, new SpecialData.Skull("Steve"), null, null, null, null,
                null, null, null);
        EquipmentData equipment = new EquipmentData(ComponentMode.DEFAULT, "head", "", "", "", null, true, true,
                true, false, false, "");
        FoodData food = new FoodData(new FoodData.Food(ComponentMode.REMOVED, 0, 0f, false),
                new FoodData.Consumable(ComponentMode.DEFAULT, 1.6f, "drink", "", true, List.of()),
                new FoodData.Remainder(ComponentMode.CUSTOM, null, 3, 42L));
        WeaponData weapon = new WeaponData(
                new WeaponData.Kinetic(ComponentMode.DEFAULT, 0, 10, 1f, 0f, "", "", null, null, null),
                new WeaponData.Piercing(ComponentMode.DEFAULT, true, true, "", ""));
        int mask = Tab.SPECIAL.getMask() | Tab.EQUIPMENT.getMask() | Tab.FOOD.getMask() | Tab.WEAPON.getMask();
        byte[] message = bytes(out -> {
            Wire.writeVarInt(out, Channels.PROTOCOL);
            Wire.writeVarInt(out, 5);
            Wire.writeVarLong(out, 99L);
            Wire.writeVarInt(out, mask);
            SpecialCodec.write(out, special);
            ComponentCodec.writeEquipment(out, equipment);
            ComponentCodec.writeFood(out, food);
            ComponentCodec.writeWeapon(out, weapon);
        });
        ItemPatch patch = Packets.readSave(message);
        assertNotNull(patch);
        assertEquals(5, patch.slot());
        assertEquals(special, patch.data().special());
        assertEquals(equipment, patch.data().equipment());
        assertEquals(food, patch.data().food());
        assertEquals(weapon, patch.data().weapon());
        assertNull(patch.data().general());
    }

    @Test
    void saveWithUnknownTabBitIsRejected() throws IOException {
        byte[] message = bytes(out -> {
            Wire.writeVarInt(out, Channels.PROTOCOL);
            Wire.writeVarInt(out, 0);
            Wire.writeVarLong(out, 0L);
            Wire.writeVarInt(out, 1 << 10);
        });
        assertNull(Packets.readSave(message));
    }

    private static ItemData sampleItem() {
        return new ItemData(
                new ItemData.General(null, 1, null, false, 0, null, false, 0, "", "", null, 0, null, null),
                new ItemData.Lore(null, List.of()),
                new ItemData.Enchants(List.of(), false, List.of()),
                List.of(),
                new ItemData.Tooltip(false, List.of(), ""),
                List.of(),
                List.of(),
                special(null, null, null, null, null, null, null, null, null, null, null),
                new EquipmentData(ComponentMode.DEFAULT, "head", "", "", "", null, true, true, true, false, false,
                        ""),
                new FoodData(new FoodData.Food(ComponentMode.DEFAULT, 0, 0f, false),
                        new FoodData.Consumable(ComponentMode.DEFAULT, 1.6f, "eat", "", true, List.of()),
                        new FoodData.Remainder(ComponentMode.DEFAULT, null, -1, 0L)),
                new WeaponData(
                        new WeaponData.Kinetic(ComponentMode.DEFAULT, 0, 10, 1f, 0f, "", "", null, null, null),
                        new WeaponData.Piercing(ComponentMode.DEFAULT, false, false, "", "")));
    }

    @Test
    void itemMessageCarriesSlotFingerprintsBeforeTheSections() throws IOException {
        byte[] message = Packets.item(4, 123L, Tab.getAllMask(), "minecraft:stick", List.of("HIDE_ENCHANTS"),
                List.of(new SlotFingerprint(0, 11L), new SlotFingerprint(40, 99L)), sampleItem());
        assertNotNull(message);
        DataInputStream in = input(message);
        assertEquals(Channels.PROTOCOL, Wire.readVarInt(in));
        assertEquals(4, Wire.readVarInt(in));
        assertEquals(123L, Wire.readVarLong(in));
        assertEquals(Tab.getAllMask(), Wire.readVarInt(in));
        assertEquals("minecraft:stick", Wire.readString(in, Channels.MAX_ID_BYTES));
        assertEquals(1, Wire.readVarInt(in));
        assertEquals("HIDE_ENCHANTS", Wire.readString(in, Channels.MAX_ID_BYTES));
        assertEquals(2, Wire.readVarInt(in));
        assertEquals(0, Wire.readVarInt(in));
        assertEquals(11L, Wire.readVarLong(in));
        assertEquals(40, Wire.readVarInt(in));
        assertEquals(99L, Wire.readVarLong(in));
    }

    @Test
    void itemMessageIsRefusedWhenTooManySlotFingerprints() {
        List<SlotFingerprint> tooMany = java.util.Collections.nCopies(Channels.MAX_SLOT_FINGERPRINTS + 1,
                new SlotFingerprint(0, 0L));
        assertNull(Packets.item(0, 0L, 0, "minecraft:stick", List.of(), tooMany, sampleItem()));
    }
}
