package net.dvmn2.nbtmanagerplugin.editor;

import io.papermc.paper.datacomponent.DataComponentType;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Consumable;
import io.papermc.paper.datacomponent.item.Equippable;
import io.papermc.paper.datacomponent.item.FoodProperties;
import io.papermc.paper.datacomponent.item.KineticWeapon;
import io.papermc.paper.datacomponent.item.PiercingWeapon;
import io.papermc.paper.datacomponent.item.UseRemainder;
import io.papermc.paper.datacomponent.item.consumable.ConsumeEffect;
import io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.TypedKey;
import io.papermc.paper.registry.set.RegistryKeySet;
import io.papermc.paper.registry.set.RegistrySet;
import net.dvmn2.nbtmanagerplugin.model.ComponentMode;
import net.dvmn2.nbtmanagerplugin.model.EditProblem;
import net.dvmn2.nbtmanagerplugin.model.EquipmentData;
import net.dvmn2.nbtmanagerplugin.model.FoodData;
import net.dvmn2.nbtmanagerplugin.model.Problem;
import net.dvmn2.nbtmanagerplugin.model.WeaponData;
import net.dvmn2.nbtmanagerplugin.network.Channels;
import net.dvmn2.nbtmanagerplugin.util.ItemFingerprint;
import net.dvmn2.nbtmanagerplugin.util.KeyParser;
import net.dvmn2.nbtmanagerplugin.util.WireNames;
import net.kyori.adventure.key.Key;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Validates the Equipment, Food and Weapon sections of a patch and turns them into changes of an item's data
 * components. Main thread only.
 *
 * <p>Nothing is changed while validating: each method adds the change to a list of actions that the caller runs
 * once the whole patch is known to be valid.
 */
final class ComponentWriter {

    private static final int MAX_NUTRITION = 1000;
    private static final float MAX_SATURATION = 1000f;
    private static final float MAX_CONSUME_SECONDS = 3600f;
    private static final float MAX_TELEPORT_DIAMETER = 1000f;
    private static final int MAX_TICKS = 1_000_000;
    private static final float MAX_WEAPON_NUMBER = 1000f;

    private ComponentWriter() {
    }

    /** Adds the action that puts a component into the state {@code mode} asks for, unless that needs a value. */
    private static boolean addModeAction(ComponentMode mode, DataComponentType type,
            List<Consumer<ItemStack>> actions) {
        switch (mode) {
            case DEFAULT -> actions.add(item -> item.resetData(type));
            case REMOVED -> actions.add(item -> item.unsetData(type));
            case CUSTOM -> {
                return false;
            }
        }
        return true;
    }

    // ---------- Equipment ----------

    static @Nullable Problem equipment(EquipmentData data, List<Consumer<ItemStack>> actions) {
        if (addModeAction(data.mode(), DataComponentTypes.EQUIPPABLE, actions)) {
            return null;
        }
        EquipmentSlot slot = WireNames.fromWire(EquipmentSlot.class, data.slot());
        if (slot == null) {
            return Problem.of(EditProblem.EQUIP_SLOT_UNKNOWN, data.slot());
        }
        Equippable.Builder builder = Equippable.equippable(slot)
                .dispensable(data.dispensable())
                .swappable(data.swappable())
                .damageOnHurt(data.damageOnHurt())
                .equipOnInteract(data.equipOnInteract())
                .canBeSheared(data.canBeSheared());
        Problem error = equipmentKeys(data, builder);
        if (error != null) {
            return error;
        }
        if (data.allowedEntities() != null) {
            RegistryKeySet<EntityType> entities = entityKeys(data.allowedEntities());
            if (entities == null) {
                return Problem.of(EditProblem.ENTITY_TYPE_UNKNOWN, firstUnknownEntity(data.allowedEntities()));
            }
            builder.allowedEntities(entities);
        }
        Equippable value = builder.build();
        actions.add(item -> item.setData(DataComponentTypes.EQUIPPABLE, value));
        return null;
    }

    private static @Nullable Problem equipmentKeys(EquipmentData data, Equippable.Builder builder) {
        if (!data.equipSound().isEmpty()) {
            Key equipSound = parseKey(data.equipSound());
            if (equipSound == null) {
                return Problem.of(EditProblem.KEY_INVALID, data.equipSound());
            }
            builder.equipSound(equipSound);
        }
        if (!data.shearSound().isEmpty()) {
            Key shearSound = parseKey(data.shearSound());
            if (shearSound == null) {
                return Problem.of(EditProblem.KEY_INVALID, data.shearSound());
            }
            builder.shearSound(shearSound);
        }
        if (!data.assetId().isEmpty()) {
            Key assetId = parseKey(data.assetId());
            if (assetId == null) {
                return Problem.of(EditProblem.KEY_INVALID, data.assetId());
            }
            builder.assetId(assetId);
        }
        if (!data.cameraOverlay().isEmpty()) {
            Key overlay = parseKey(data.cameraOverlay());
            if (overlay == null) {
                return Problem.of(EditProblem.KEY_INVALID, data.cameraOverlay());
            }
            builder.cameraOverlay(overlay);
        }
        return null;
    }

    private static @Nullable RegistryKeySet<EntityType> entityKeys(List<String> raw) {
        List<TypedKey<EntityType>> keys = new ArrayList<>(raw.size());
        for (String value : raw) {
            NamespacedKey key = KeyParser.parse(value);
            EntityType type = key == null ? null : Registry.ENTITY_TYPE.get(key);
            if (type == null) {
                return null;
            }
            keys.add(TypedKey.create(RegistryKey.ENTITY_TYPE, key));
        }
        return RegistrySet.keySet(RegistryKey.ENTITY_TYPE, keys);
    }

    private static String firstUnknownEntity(List<String> raw) {
        for (String value : raw) {
            NamespacedKey key = KeyParser.parse(value);
            if (key == null || Registry.ENTITY_TYPE.get(key) == null) {
                return value;
            }
        }
        return "";
    }

    // ---------- Food ----------

    static @Nullable Problem food(FoodData data, ItemStack target, PlayerInventory inventory, int editedSlot,
            List<Consumer<ItemStack>> actions) {
        Problem error = foodComponent(data.food(), actions);
        if (error == null) {
            error = consumable(data.consumable(), actions);
        }
        if (error == null) {
            error = remainder(data.remainder(), target, inventory, editedSlot, actions);
        }
        return error;
    }

    private static @Nullable Problem foodComponent(FoodData.Food food, List<Consumer<ItemStack>> actions) {
        if (addModeAction(food.mode(), DataComponentTypes.FOOD, actions)) {
            return null;
        }
        if (food.nutrition() < 0 || food.nutrition() > MAX_NUTRITION) {
            return Problem.of(EditProblem.NUTRITION_RANGE, MAX_NUTRITION);
        }
        if (!isWithin(food.saturation(), -MAX_SATURATION, MAX_SATURATION)) {
            return Problem.of(EditProblem.SATURATION_RANGE, (int) MAX_SATURATION);
        }
        FoodProperties value = FoodProperties.food().nutrition(food.nutrition()).saturation(food.saturation())
                .canAlwaysEat(food.canAlwaysEat()).build();
        actions.add(item -> item.setData(DataComponentTypes.FOOD, value));
        return null;
    }

    private static @Nullable Problem consumable(FoodData.Consumable data, List<Consumer<ItemStack>> actions) {
        if (addModeAction(data.mode(), DataComponentTypes.CONSUMABLE, actions)) {
            return null;
        }
        if (!isWithin(data.consumeSeconds(), 0f, MAX_CONSUME_SECONDS)) {
            return Problem.of(EditProblem.CONSUME_SECONDS_RANGE, (int) MAX_CONSUME_SECONDS);
        }
        ItemUseAnimation animation = WireNames.fromWire(ItemUseAnimation.class, data.animation());
        if (animation == null) {
            return Problem.of(EditProblem.ANIMATION_UNKNOWN, data.animation());
        }
        Consumable.Builder builder = Consumable.consumable().consumeSeconds(data.consumeSeconds())
                .animation(animation).hasConsumeParticles(data.particles());
        if (!data.sound().isEmpty()) {
            Key sound = parseKey(data.sound());
            if (sound == null) {
                return Problem.of(EditProblem.KEY_INVALID, data.sound());
            }
            builder.sound(sound);
        }
        List<ConsumeEffect> effects = new ArrayList<>();
        for (FoodData.ConsumeEffect effect : data.effects()) {
            Problem error = consumeEffect(effect, effects);
            if (error != null) {
                return error;
            }
        }
        Consumable value = builder.effects(effects).build();
        actions.add(item -> item.setData(DataComponentTypes.CONSUMABLE, value));
        return null;
    }

    private static @Nullable Problem consumeEffect(FoodData.ConsumeEffect effect, List<ConsumeEffect> into) {
        switch (effect.kind()) {
            case FoodData.ConsumeEffect.APPLY_EFFECTS -> {
                if (!isWithin(effect.probability(), 0f, 1f)) {
                    return Problem.of(EditProblem.PROBABILITY_RANGE);
                }
                List<PotionEffect> potions = new ArrayList<>();
                Problem error = EffectConverter.toBukkit(effect.effects(), true, potions);
                if (error != null) {
                    return error;
                }
                into.add(ConsumeEffect.applyStatusEffects(potions, effect.probability()));
            }
            case FoodData.ConsumeEffect.REMOVE_EFFECTS -> {
                List<TypedKey<PotionEffectType>> keys = new ArrayList<>();
                for (String raw : effect.removed()) {
                    PotionEffectType type = EffectConverter.effectType(raw);
                    if (type == null) {
                        return Problem.of(EditProblem.EFFECT_UNKNOWN, raw);
                    }
                    keys.add(TypedKey.create(RegistryKey.MOB_EFFECT, type.getKey()));
                }
                into.add(ConsumeEffect.removeEffects(RegistrySet.keySet(RegistryKey.MOB_EFFECT, keys)));
            }
            case FoodData.ConsumeEffect.CLEAR_EFFECTS -> into.add(ConsumeEffect.clearAllStatusEffects());
            case FoodData.ConsumeEffect.TELEPORT -> {
                if (!isWithin(effect.diameter(), 0f, MAX_TELEPORT_DIAMETER)) {
                    return Problem.of(EditProblem.TELEPORT_DIAMETER_RANGE, (int) MAX_TELEPORT_DIAMETER);
                }
                into.add(ConsumeEffect.teleportRandomlyEffect(effect.diameter()));
            }
            case FoodData.ConsumeEffect.PLAY_SOUND -> {
                Key sound = parseKey(effect.sound());
                if (sound == null) {
                    return Problem.of(EditProblem.KEY_INVALID, effect.sound());
                }
                into.add(ConsumeEffect.playSoundConsumeEffect(sound));
            }
            default -> {
                return Problem.of(EditProblem.CONSUME_EFFECT_UNKNOWN, effect.kind());
            }
        }
        return null;
    }

    /**
     * Handles the use remainder. The new remainder is copied from the inventory slot that the client named, after
     * checking that the slot still holds the item the client saw.
     */
    private static @Nullable Problem remainder(FoodData.Remainder data, ItemStack target, PlayerInventory inventory,
            int editedSlot, List<Consumer<ItemStack>> actions) {
        if (addModeAction(data.mode(), DataComponentTypes.USE_REMAINDER, actions)) {
            return null;
        }
        if (data.slot() < 0) {
            // Keep what is there; without a remainder there is nothing to keep.
            return target.hasData(DataComponentTypes.USE_REMAINDER)
                    ? null : Problem.of(EditProblem.REMAINDER_MISSING);
        }
        if (data.slot() > Channels.MAX_SLOT || data.slot() == editedSlot) {
            return Problem.of(EditProblem.REMAINDER_SLOT_INVALID);
        }
        ItemStack source = inventory.getItem(data.slot());
        if (source == null || source.getType().isAir()) {
            return Problem.of(EditProblem.REMAINDER_SLOT_INVALID);
        }
        if (ItemFingerprint.of(source) != data.fingerprint()) {
            return Problem.of(EditProblem.REMAINDER_CHANGED);
        }
        UseRemainder value = UseRemainder.useRemainder(source.clone());
        actions.add(item -> item.setData(DataComponentTypes.USE_REMAINDER, value));
        return null;
    }

    // ---------- Weapon ----------

    static @Nullable Problem weapon(WeaponData data, List<Consumer<ItemStack>> actions) {
        Problem error = kinetic(data.kinetic(), actions);
        return error != null ? error : piercing(data.piercing(), actions);
    }

    private static @Nullable Problem kinetic(WeaponData.Kinetic data, List<Consumer<ItemStack>> actions) {
        if (addModeAction(data.mode(), DataComponentTypes.KINETIC_WEAPON, actions)) {
            return null;
        }
        if (data.delayTicks() < 0 || data.delayTicks() > MAX_TICKS
                || data.contactCooldownTicks() < 0 || data.contactCooldownTicks() > MAX_TICKS) {
            return Problem.of(EditProblem.KINETIC_TICKS_RANGE, MAX_TICKS);
        }
        if (!isWithin(data.damageMultiplier(), -MAX_WEAPON_NUMBER, MAX_WEAPON_NUMBER)
                || !isWithin(data.forwardMovement(), -MAX_WEAPON_NUMBER, MAX_WEAPON_NUMBER)) {
            return Problem.of(EditProblem.KINETIC_NUMBER_RANGE, (int) MAX_WEAPON_NUMBER);
        }
        KineticWeapon.Builder builder = KineticWeapon.kineticWeapon().delayTicks(data.delayTicks())
                .contactCooldownTicks(data.contactCooldownTicks()).damageMultiplier(data.damageMultiplier())
                .forwardMovement(data.forwardMovement());
        Problem error = weaponSounds(data.sound(), data.hitSound(), builder::sound, builder::hitSound);
        if (error != null) {
            return error;
        }
        WeaponData.Condition[] conditions = {data.dismount(), data.knockback(), data.damage()};
        KineticWeapon.Condition[] built = new KineticWeapon.Condition[conditions.length];
        for (int i = 0; i < conditions.length; i++) {
            if (conditions[i] == null) {
                continue;
            }
            error = condition(conditions[i]);
            if (error != null) {
                return error;
            }
            built[i] = KineticWeapon.condition(conditions[i].maxDurationTicks(), conditions[i].minSpeed(),
                    conditions[i].minRelativeSpeed());
        }
        KineticWeapon value = builder.dismountConditions(built[0]).knockbackConditions(built[1])
                .damageConditions(built[2]).build();
        actions.add(item -> item.setData(DataComponentTypes.KINETIC_WEAPON, value));
        return null;
    }

    private static @Nullable Problem condition(WeaponData.Condition condition) {
        if (condition.maxDurationTicks() < 0 || condition.maxDurationTicks() > MAX_TICKS) {
            return Problem.of(EditProblem.KINETIC_TICKS_RANGE, MAX_TICKS);
        }
        if (!isWithin(condition.minSpeed(), -MAX_WEAPON_NUMBER, MAX_WEAPON_NUMBER)
                || !isWithin(condition.minRelativeSpeed(), -MAX_WEAPON_NUMBER, MAX_WEAPON_NUMBER)) {
            return Problem.of(EditProblem.KINETIC_NUMBER_RANGE, (int) MAX_WEAPON_NUMBER);
        }
        return null;
    }

    private static @Nullable Problem piercing(WeaponData.Piercing data, List<Consumer<ItemStack>> actions) {
        if (addModeAction(data.mode(), DataComponentTypes.PIERCING_WEAPON, actions)) {
            return null;
        }
        PiercingWeapon.Builder builder = PiercingWeapon.piercingWeapon().dealsKnockback(data.dealsKnockback())
                .dismounts(data.dismounts());
        Problem error = weaponSounds(data.sound(), data.hitSound(), builder::sound, builder::hitSound);
        if (error != null) {
            return error;
        }
        PiercingWeapon value = builder.build();
        actions.add(item -> item.setData(DataComponentTypes.PIERCING_WEAPON, value));
        return null;
    }

    /** Parses the two optional sound keys of a weapon and hands them to the builder; an empty key means none. */
    private static @Nullable Problem weaponSounds(String sound, String hitSound, Consumer<@Nullable Key> setSound,
            Consumer<@Nullable Key> setHitSound) {
        Key use = sound.isEmpty() ? null : parseKey(sound);
        if (use == null && !sound.isEmpty()) {
            return Problem.of(EditProblem.KEY_INVALID, sound);
        }
        Key hit = hitSound.isEmpty() ? null : parseKey(hitSound);
        if (hit == null && !hitSound.isEmpty()) {
            return Problem.of(EditProblem.KEY_INVALID, hitSound);
        }
        setSound.accept(use);
        setHitSound.accept(hit);
        return null;
    }

    // ---------- Shared ----------

    private static @Nullable Key parseKey(String raw) {
        return KeyParser.parse(raw);
    }

    private static boolean isWithin(float value, float min, float max) {
        return Float.isFinite(value) && value >= min && value <= max;
    }
}
