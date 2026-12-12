package net.dvmn2.nbtmanagerplugin.network;

import net.dvmn2.nbtmanagerplugin.model.ComponentMode;
import net.dvmn2.nbtmanagerplugin.model.EquipmentData;
import net.dvmn2.nbtmanagerplugin.model.FoodData;
import net.dvmn2.nbtmanagerplugin.model.WeaponData;
import org.jetbrains.annotations.Nullable;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Wire format of the sections that edit data components: Equipment, Food and Weapon. Each component starts with its
 * {@code VarInt mode} ({@link ComponentMode} id); the values follow in every mode, so a snapshot always offers
 * starting values for the custom mode.
 *
 * <pre>
 * Equipment = VarInt mode, String slot, String equipSound, String assetId, String cameraOverlay,
 *             Boolean hasAllowedEntities, [VarInt n, String[n]],
 *             Boolean dispensable, Boolean swappable, Boolean damageOnHurt, Boolean equipOnInteract,
 *             Boolean canBeSheared, String shearSound
 *
 * Food      = FoodComponent, ConsumableComponent, RemainderComponent
 *   FoodComponent       = VarInt mode, VarInt nutrition, Float saturation, Boolean canAlwaysEat
 *   ConsumableComponent = VarInt mode, Float consumeSeconds, String animation, String sound, Boolean particles,
 *                         VarInt n, ConsumeEffect[n]
 *   RemainderComponent  = VarInt mode, Boolean hasCurrent, [String type, VarInt amount],
 *                         VarInt slot (-1 for none), VarLong fingerprint
 *   ConsumeEffect       = VarInt kind, then by kind:
 *                           0 apply:    Float probability, VarInt n, Effect[n]
 *                           1 remove:   VarInt n, String[n] effectKeys
 *                           2 clear:    (nothing)
 *                           3 teleport: Float diameter
 *                           4 sound:    String sound
 *
 * Weapon    = KineticComponent, PiercingComponent
 *   KineticComponent  = VarInt mode, VarInt delayTicks, VarInt contactCooldownTicks, Float damageMultiplier,
 *                       Float forwardMovement, String sound, String hitSound,
 *                       Condition dismount, Condition knockback, Condition damage
 *   Condition         = Boolean present, [VarInt maxDurationTicks, Float minSpeed, Float minRelativeSpeed]
 *   PiercingComponent = VarInt mode, Boolean dealsKnockback, Boolean dismounts, String sound, String hitSound
 * </pre>
 *
 * <p>Effect is described at {@link WireIo}. An empty sound or key string means none.
 */
final class ComponentCodec {

    private ComponentCodec() {
    }

    // ---------- Equipment ----------

    static void writeEquipment(DataOutputStream out, EquipmentData data) throws IOException {
        WireIo.writeMode(out, data.mode());
        WireIo.writeId(out, data.slot());
        WireIo.writeId(out, data.equipSound());
        WireIo.writeId(out, data.assetId());
        WireIo.writeId(out, data.cameraOverlay());
        List<String> allowed = data.allowedEntities();
        out.writeBoolean(allowed != null);
        if (allowed != null) {
            WireIo.writeStrings(out, allowed, Channels.MAX_ENTRIES, Channels.MAX_ID_BYTES);
        }
        out.writeBoolean(data.dispensable());
        out.writeBoolean(data.swappable());
        out.writeBoolean(data.damageOnHurt());
        out.writeBoolean(data.equipOnInteract());
        out.writeBoolean(data.canBeSheared());
        WireIo.writeId(out, data.shearSound());
    }

    static EquipmentData readEquipment(DataInputStream in) throws IOException {
        ComponentMode mode = WireIo.readMode(in);
        String slot = WireIo.readId(in);
        String equipSound = WireIo.readId(in);
        String assetId = WireIo.readId(in);
        String cameraOverlay = WireIo.readId(in);
        List<String> allowed = in.readBoolean()
                ? WireIo.readStrings(in, Channels.MAX_ENTRIES, Channels.MAX_ID_BYTES) : null;
        boolean dispensable = in.readBoolean();
        boolean swappable = in.readBoolean();
        boolean damageOnHurt = in.readBoolean();
        boolean equipOnInteract = in.readBoolean();
        boolean canBeSheared = in.readBoolean();
        return new EquipmentData(mode, slot, equipSound, assetId, cameraOverlay, allowed, dispensable, swappable,
                damageOnHurt, equipOnInteract, canBeSheared, WireIo.readId(in));
    }

    // ---------- Food ----------

    static void writeFood(DataOutputStream out, FoodData data) throws IOException {
        FoodData.Food food = data.food();
        WireIo.writeMode(out, food.mode());
        Wire.writeVarInt(out, food.nutrition());
        out.writeFloat(food.saturation());
        out.writeBoolean(food.canAlwaysEat());

        FoodData.Consumable consumable = data.consumable();
        WireIo.writeMode(out, consumable.mode());
        out.writeFloat(consumable.consumeSeconds());
        WireIo.writeId(out, consumable.animation());
        WireIo.writeId(out, consumable.sound());
        out.writeBoolean(consumable.particles());
        WireIo.writeCount(out, consumable.effects().size(), Channels.MAX_CONSUME_EFFECTS);
        for (FoodData.ConsumeEffect effect : consumable.effects()) {
            writeConsumeEffect(out, effect);
        }

        FoodData.Remainder remainder = data.remainder();
        WireIo.writeMode(out, remainder.mode());
        FoodData.Held current = remainder.current();
        out.writeBoolean(current != null);
        if (current != null) {
            WireIo.writeId(out, current.type());
            Wire.writeVarInt(out, current.amount());
        }
        Wire.writeVarInt(out, remainder.slot());
        Wire.writeVarLong(out, remainder.fingerprint());
    }

    static FoodData readFood(DataInputStream in) throws IOException {
        ComponentMode foodMode = WireIo.readMode(in);
        int nutrition = Wire.readVarInt(in);
        float saturation = in.readFloat();
        FoodData.Food food = new FoodData.Food(foodMode, nutrition, saturation, in.readBoolean());

        ComponentMode consumeMode = WireIo.readMode(in);
        float seconds = in.readFloat();
        String animation = WireIo.readId(in);
        String sound = WireIo.readId(in);
        boolean particles = in.readBoolean();
        int count = WireIo.readCount(in, Channels.MAX_CONSUME_EFFECTS);
        List<FoodData.ConsumeEffect> effects = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            effects.add(readConsumeEffect(in));
        }
        FoodData.Consumable consumable = new FoodData.Consumable(consumeMode, seconds, animation, sound, particles,
                List.copyOf(effects));

        ComponentMode remainderMode = WireIo.readMode(in);
        FoodData.Held current = null;
        if (in.readBoolean()) {
            String type = WireIo.readId(in);
            current = new FoodData.Held(type, Wire.readVarInt(in));
        }
        int slot = Wire.readVarInt(in);
        FoodData.Remainder remainder = new FoodData.Remainder(remainderMode, current, slot, Wire.readVarLong(in));
        return new FoodData(food, consumable, remainder);
    }

    private static void writeConsumeEffect(DataOutputStream out, FoodData.ConsumeEffect effect) throws IOException {
        Wire.writeVarInt(out, effect.kind());
        switch (effect.kind()) {
            case FoodData.ConsumeEffect.APPLY_EFFECTS -> {
                out.writeFloat(effect.probability());
                WireIo.writeEffects(out, effect.effects());
            }
            case FoodData.ConsumeEffect.REMOVE_EFFECTS ->
                    WireIo.writeStrings(out, effect.removed(), Channels.MAX_EFFECTS, Channels.MAX_ID_BYTES);
            case FoodData.ConsumeEffect.CLEAR_EFFECTS -> {
            }
            case FoodData.ConsumeEffect.TELEPORT -> out.writeFloat(effect.diameter());
            case FoodData.ConsumeEffect.PLAY_SOUND -> WireIo.writeId(out, effect.sound());
            default -> throw new IOException("Unknown consume effect kind " + effect.kind());
        }
    }

    private static FoodData.ConsumeEffect readConsumeEffect(DataInputStream in) throws IOException {
        int kind = Wire.readVarInt(in);
        return switch (kind) {
            case FoodData.ConsumeEffect.APPLY_EFFECTS -> {
                float probability = in.readFloat();
                yield new FoodData.ConsumeEffect(kind, probability, WireIo.readEffects(in), List.of(), 0f, "");
            }
            case FoodData.ConsumeEffect.REMOVE_EFFECTS -> new FoodData.ConsumeEffect(kind, 0f, List.of(),
                    WireIo.readStrings(in, Channels.MAX_EFFECTS, Channels.MAX_ID_BYTES), 0f, "");
            case FoodData.ConsumeEffect.CLEAR_EFFECTS ->
                    new FoodData.ConsumeEffect(kind, 0f, List.of(), List.of(), 0f, "");
            case FoodData.ConsumeEffect.TELEPORT ->
                    new FoodData.ConsumeEffect(kind, 0f, List.of(), List.of(), in.readFloat(), "");
            case FoodData.ConsumeEffect.PLAY_SOUND ->
                    new FoodData.ConsumeEffect(kind, 0f, List.of(), List.of(), 0f, WireIo.readId(in));
            default -> throw new IOException("Unknown consume effect kind " + kind);
        };
    }

    // ---------- Weapon ----------

    static void writeWeapon(DataOutputStream out, WeaponData data) throws IOException {
        WeaponData.Kinetic kinetic = data.kinetic();
        WireIo.writeMode(out, kinetic.mode());
        Wire.writeVarInt(out, kinetic.delayTicks());
        Wire.writeVarInt(out, kinetic.contactCooldownTicks());
        out.writeFloat(kinetic.damageMultiplier());
        out.writeFloat(kinetic.forwardMovement());
        WireIo.writeId(out, kinetic.sound());
        WireIo.writeId(out, kinetic.hitSound());
        writeCondition(out, kinetic.dismount());
        writeCondition(out, kinetic.knockback());
        writeCondition(out, kinetic.damage());

        WeaponData.Piercing piercing = data.piercing();
        WireIo.writeMode(out, piercing.mode());
        out.writeBoolean(piercing.dealsKnockback());
        out.writeBoolean(piercing.dismounts());
        WireIo.writeId(out, piercing.sound());
        WireIo.writeId(out, piercing.hitSound());
    }

    static WeaponData readWeapon(DataInputStream in) throws IOException {
        ComponentMode mode = WireIo.readMode(in);
        int delay = Wire.readVarInt(in);
        int cooldown = Wire.readVarInt(in);
        float multiplier = in.readFloat();
        float forward = in.readFloat();
        String sound = WireIo.readId(in);
        String hitSound = WireIo.readId(in);
        WeaponData.Condition dismount = readCondition(in);
        WeaponData.Condition knockback = readCondition(in);
        WeaponData.Condition damage = readCondition(in);
        WeaponData.Kinetic kinetic = new WeaponData.Kinetic(mode, delay, cooldown, multiplier, forward, sound,
                hitSound, dismount, knockback, damage);

        ComponentMode piercingMode = WireIo.readMode(in);
        boolean dealsKnockback = in.readBoolean();
        boolean dismounts = in.readBoolean();
        String piercingSound = WireIo.readId(in);
        WeaponData.Piercing piercing = new WeaponData.Piercing(piercingMode, dealsKnockback, dismounts,
                piercingSound, WireIo.readId(in));
        return new WeaponData(kinetic, piercing);
    }

    private static void writeCondition(DataOutputStream out, @Nullable WeaponData.Condition condition)
            throws IOException {
        out.writeBoolean(condition != null);
        if (condition != null) {
            Wire.writeVarInt(out, condition.maxDurationTicks());
            out.writeFloat(condition.minSpeed());
            out.writeFloat(condition.minRelativeSpeed());
        }
    }

    private static WeaponData.@Nullable Condition readCondition(DataInputStream in) throws IOException {
        if (!in.readBoolean()) {
            return null;
        }
        int ticks = Wire.readVarInt(in);
        float minSpeed = in.readFloat();
        return new WeaponData.Condition(ticks, minSpeed, in.readFloat());
    }
}
