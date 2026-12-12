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
import io.papermc.paper.registry.set.RegistryKeySet;
import net.dvmn2.nbtmanagerplugin.model.ComponentMode;
import net.dvmn2.nbtmanagerplugin.model.EquipmentData;
import net.dvmn2.nbtmanagerplugin.model.FoodData;
import net.dvmn2.nbtmanagerplugin.model.WeaponData;
import net.dvmn2.nbtmanagerplugin.util.WireNames;
import net.kyori.adventure.key.Key;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads the data components that the Equipment, Food and Weapon tabs edit. Main thread only.
 *
 * <p>When an item has no value for a component, the values of a freshly built component are reported, so the client
 * has something to start from when the player switches the component to the custom state.
 */
final class ComponentReader {

    private static final int NO_SLOT = -1;

    private ComponentReader() {
    }

    /**
     * Returns how the item stands towards a component: following its type, overridden, or removed.
     */
    static ComponentMode mode(ItemStack item, DataComponentType type) {
        if (!item.isDataOverridden(type)) {
            return ComponentMode.DEFAULT;
        }
        return item.hasData(type) ? ComponentMode.CUSTOM : ComponentMode.REMOVED;
    }

    // ---------- Equipment ----------

    static EquipmentData equipment(ItemStack item) {
        Equippable value = item.getData(DataComponentTypes.EQUIPPABLE);
        if (value == null) {
            value = Equippable.equippable(EquipmentSlot.HEAD).build();
        }
        RegistryKeySet<EntityType> allowed = value.allowedEntities();
        List<String> entities = allowed == null ? null : allowed.values().stream()
                .map(typed -> typed.key().asString())
                .sorted()
                .toList();
        return new EquipmentData(
                mode(item, DataComponentTypes.EQUIPPABLE),
                WireNames.toWire(value.slot()),
                value.equipSound().asString(),
                text(value.assetId()),
                text(value.cameraOverlay()),
                entities,
                value.dispensable(),
                value.swappable(),
                value.damageOnHurt(),
                value.equipOnInteract(),
                value.canBeSheared(),
                value.shearSound().asString());
    }

    // ---------- Food ----------

    static FoodData food(ItemStack item) {
        FoodProperties food = item.getData(DataComponentTypes.FOOD);
        if (food == null) {
            food = FoodProperties.food().build();
        }
        Consumable consumable = item.getData(DataComponentTypes.CONSUMABLE);
        if (consumable == null) {
            consumable = Consumable.consumable().build();
        }
        return new FoodData(
                new FoodData.Food(mode(item, DataComponentTypes.FOOD), food.nutrition(), food.saturation(),
                        food.canAlwaysEat()),
                new FoodData.Consumable(mode(item, DataComponentTypes.CONSUMABLE), consumable.consumeSeconds(),
                        WireNames.toWire(consumable.animation()), consumable.sound().asString(),
                        consumable.hasConsumeParticles(), consumeEffects(consumable.consumeEffects())),
                remainder(item));
    }

    private static List<FoodData.ConsumeEffect> consumeEffects(List<ConsumeEffect> effects) {
        List<FoodData.ConsumeEffect> result = new ArrayList<>();
        for (ConsumeEffect effect : effects) {
            FoodData.ConsumeEffect converted = consumeEffect(effect);
            if (converted != null) {
                result.add(converted);
            }
        }
        return List.copyOf(result);
    }

    /** Converts one effect; a kind of effect this plugin does not know is left out. */
    private static FoodData.@Nullable ConsumeEffect consumeEffect(ConsumeEffect effect) {
        if (effect instanceof ConsumeEffect.ApplyStatusEffects apply) {
            return new FoodData.ConsumeEffect(FoodData.ConsumeEffect.APPLY_EFFECTS, apply.probability(),
                    apply.effects().stream().map(EffectConverter::fromBukkit).toList(), List.of(), 0f, "");
        }
        if (effect instanceof ConsumeEffect.RemoveStatusEffects remove) {
            List<String> keys = remove.removeEffects().values().stream()
                    .map(typed -> typed.key().asString())
                    .sorted()
                    .toList();
            return new FoodData.ConsumeEffect(FoodData.ConsumeEffect.REMOVE_EFFECTS, 0f, List.of(), keys, 0f, "");
        }
        if (effect instanceof ConsumeEffect.ClearAllStatusEffects) {
            return new FoodData.ConsumeEffect(FoodData.ConsumeEffect.CLEAR_EFFECTS, 0f, List.of(), List.of(), 0f, "");
        }
        if (effect instanceof ConsumeEffect.TeleportRandomly teleport) {
            return new FoodData.ConsumeEffect(FoodData.ConsumeEffect.TELEPORT, 0f, List.of(), List.of(),
                    teleport.diameter(), "");
        }
        if (effect instanceof ConsumeEffect.PlaySound sound) {
            return new FoodData.ConsumeEffect(FoodData.ConsumeEffect.PLAY_SOUND, 0f, List.of(), List.of(), 0f,
                    sound.sound().asString());
        }
        return null;
    }

    private static FoodData.Remainder remainder(ItemStack item) {
        UseRemainder value = item.getData(DataComponentTypes.USE_REMAINDER);
        FoodData.Held held = null;
        if (value != null) {
            ItemStack stack = value.transformInto();
            held = new FoodData.Held(stack.getType().getKey().asString(), stack.getAmount());
        }
        return new FoodData.Remainder(mode(item, DataComponentTypes.USE_REMAINDER), held, NO_SLOT, 0L);
    }

    // ---------- Weapon ----------

    static WeaponData weapon(ItemStack item) {
        KineticWeapon kinetic = item.getData(DataComponentTypes.KINETIC_WEAPON);
        if (kinetic == null) {
            kinetic = KineticWeapon.kineticWeapon().build();
        }
        PiercingWeapon piercing = item.getData(DataComponentTypes.PIERCING_WEAPON);
        if (piercing == null) {
            piercing = PiercingWeapon.piercingWeapon().build();
        }
        return new WeaponData(
                new WeaponData.Kinetic(mode(item, DataComponentTypes.KINETIC_WEAPON), kinetic.delayTicks(),
                        kinetic.contactCooldownTicks(), kinetic.damageMultiplier(), kinetic.forwardMovement(),
                        text(kinetic.sound()), text(kinetic.hitSound()), condition(kinetic.dismountConditions()),
                        condition(kinetic.knockbackConditions()), condition(kinetic.damageConditions())),
                new WeaponData.Piercing(mode(item, DataComponentTypes.PIERCING_WEAPON), piercing.dealsKnockback(),
                        piercing.dismounts(), text(piercing.sound()), text(piercing.hitSound())));
    }

    private static WeaponData.@Nullable Condition condition(KineticWeapon.@Nullable Condition condition) {
        return condition == null ? null : new WeaponData.Condition(condition.maxDurationTicks(),
                condition.minSpeed(), condition.minRelativeSpeed());
    }

    private static String text(@Nullable Key key) {
        return key == null ? "" : key.asString();
    }
}
