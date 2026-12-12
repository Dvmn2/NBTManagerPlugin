package net.dvmn2.nbtmanagerplugin;

import net.dvmn2.nbtmanagerplugin.model.EditProblem;
import net.dvmn2.nbtmanagerplugin.model.Problem;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Localised player-visible messages (MiniMessage, RU and EN).
 *
 * <p>Holds the only static mutable state of the plugin: the current language.
 */
public final class Lang {

    /** Message keys; every key has both a Russian and an English text. */
    public enum Key {
        RELOADED,
        EDIT_SUCCESS,
        EDIT_NO_PERMISSION,
        EDIT_STALE,
        EDIT_INVALID_SLOT,
        EDIT_EMPTY_ITEM,
        EDIT_INVALID_DATA,
        EDIT_CANCELLED,
        EDIT_NOT_CREATIVE
    }

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final Map<Key, String> RU = new EnumMap<>(Key.class);
    private static final Map<Key, String> EN = new EnumMap<>(Key.class);
    private static final Map<EditProblem, String> PROBLEM_RU = new EnumMap<>(EditProblem.class);
    private static final Map<EditProblem, String> PROBLEM_EN = new EnumMap<>(EditProblem.class);
    private static final String ARG_PREFIX = "a";

    private static volatile String language = "auto";

    static {
        put(Key.RELOADED,
                "<green>Конфигурация перезагружена.",
                "<green>Configuration reloaded.");
        put(Key.EDIT_SUCCESS,
                "<green>Предмет обновлён (слот <slot>).",
                "<green>Item updated (slot <slot>).");
        put(Key.EDIT_NO_PERMISSION,
                "<red>У вас нет прав на такое редактирование предметов.",
                "<red>You do not have permission to edit items this way.");
        put(Key.EDIT_STALE,
                "<red>Предмет изменился во время редактирования. Откройте редактор заново.",
                "<red>The item changed while you were editing it. Open the editor again.");
        put(Key.EDIT_INVALID_SLOT,
                "<red>Этот слот инвентаря нельзя редактировать.",
                "<red>That inventory slot cannot be edited.");
        put(Key.EDIT_EMPTY_ITEM,
                "<red>В этом слоте нет предмета.",
                "<red>There is no item in that slot.");
        put(Key.EDIT_INVALID_DATA,
                "<red>Некорректные данные: <detail>",
                "<red>Invalid data: <detail>");
        put(Key.EDIT_CANCELLED,
                "<red>Правка отменена другим плагином.",
                "<red>The edit was cancelled by another plugin.");
        put(Key.EDIT_NOT_CREATIVE,
                "<red>Предметы можно редактировать только в творческом режиме.",
                "<red>Items can be edited only in creative mode.");
        putProblem(EditProblem.NO_CHANGES,
                "правка не содержит изменений",
                "the edit contains no changes");
        putProblem(EditProblem.TOO_LARGE,
                "данные предмета слишком велики для редактора",
                "the item data is too large for the editor");
        putProblem(EditProblem.ITEM_NAME_TOO_LONG,
                "название предмета длиннее <a0> символов",
                "the item name is longer than <a0> characters");
        putProblem(EditProblem.CUSTOM_NAME_TOO_LONG,
                "пользовательское имя длиннее <a0> символов",
                "the custom name is longer than <a0> characters");
        putProblem(EditProblem.LORE_LINE_TOO_LONG,
                "строка описания длиннее <a0> символов",
                "a lore line is longer than <a0> characters");
        putProblem(EditProblem.LORE_TOO_MANY_LINES,
                "слишком много строк описания (максимум <a0>)",
                "too many lore lines (max <a0>)");
        putProblem(EditProblem.LORE_TOO_MANY_LINES_AFTER_BREAKS,
                "слишком много строк описания после переносов (максимум <a0>)",
                "too many lore lines after line breaks (max <a0>)");
        putProblem(EditProblem.STACK_SIZE_RANGE,
                "максимальный размер стака должен быть от <a0> до <a1>",
                "the max stack size must be in <a0>..<a1>");
        putProblem(EditProblem.DAMAGE_RANGE,
                "урон должен быть от 0 до <a0>",
                "the damage must be in 0..<a0>");
        putProblem(EditProblem.MAX_DAMAGE_RANGE,
                "максимальная прочность должна быть от 1 до <a0>",
                "the max damage must be in 1..<a0>");
        putProblem(EditProblem.DAMAGE_ABOVE_MAX,
                "урон больше максимальной прочности (<a0>)",
                "the damage is above the max damage (<a0>)");
        putProblem(EditProblem.GLINT_UNKNOWN,
                "неизвестный режим свечения <a0>",
                "unknown glint mode <a0>");
        putProblem(EditProblem.RARITY_UNKNOWN,
                "неизвестная редкость «<a0>»",
                "unknown rarity '<a0>'");
        putProblem(EditProblem.ITEM_MODEL_INVALID,
                "некорректная модель предмета «<a0>»",
                "invalid item model '<a0>'");
        putProblem(EditProblem.MODEL_FLOATS_NOT_FINITE,
                "числа custom model data должны быть конечными",
                "custom model data floats must be finite");
        putProblem(EditProblem.AMOUNT_RANGE,
                "количество должно быть от <a0> до <a1>",
                "the amount must be in <a0>..<a1>");
        putProblem(EditProblem.AMOUNT_ABOVE_STACK,
                "количество больше максимального размера стака (<a0>)",
                "the amount exceeds the max stack size (<a0>)");
        putProblem(EditProblem.ENCHANT_UNKNOWN,
                "неизвестное зачарование «<a0>»",
                "unknown enchantment '<a0>'");
        putProblem(EditProblem.ENCHANT_LEVEL_RANGE,
                "уровень зачарования должен быть от 1 до <a0>",
                "the enchantment level must be in 1..<a0>");
        putProblem(EditProblem.ENCHANT_DUPLICATE,
                "зачарование «<a0>» указано дважды",
                "duplicate enchantment '<a0>'");
        putProblem(EditProblem.ENCHANT_LEVEL_TOO_HIGH,
                "слишком высокий уровень для <a0>",
                "the level is too high for <a0>");
        putProblem(EditProblem.ENCHANT_NOT_APPLICABLE,
                "<a0> нельзя наложить на этот предмет",
                "<a0> cannot be applied to this item");
        putProblem(EditProblem.ENCHANT_CONFLICT,
                "<a0> конфликтует с <a1>",
                "<a0> conflicts with <a1>");
        putProblem(EditProblem.ATTRIBUTE_UNKNOWN,
                "неизвестный атрибут «<a0>»",
                "unknown attribute '<a0>'");
        putProblem(EditProblem.MODIFIER_ID_INVALID,
                "некорректный id модификатора «<a0>»",
                "invalid modifier id '<a0>'");
        putProblem(EditProblem.OPERATION_UNKNOWN,
                "неизвестная операция атрибута <a0>",
                "unknown attribute operation <a0>");
        putProblem(EditProblem.SLOT_UNKNOWN,
                "неизвестный слот атрибута «<a0>»",
                "unknown attribute slot '<a0>'");
        putProblem(EditProblem.ATTRIBUTE_AMOUNT_RANGE,
                "значение атрибута должно быть в пределах ±<a0>",
                "the attribute amount must be within +-<a0>");
        putProblem(EditProblem.MODIFIER_DUPLICATE,
                "модификатор «<a0>» атрибута <a1> указан дважды",
                "duplicate modifier '<a0>' on <a1>");
        putProblem(EditProblem.FLAG_UNKNOWN,
                "неизвестный флаг подсказки «<a0>»",
                "unknown item flag '<a0>'");
        putProblem(EditProblem.DATA_KEY_INVALID,
                "некорректный ключ данных «<a0>»",
                "invalid data key '<a0>'");
        putProblem(EditProblem.DATA_TYPE_UNKNOWN,
                "неизвестный тип данных <a0>",
                "unknown data type <a0>");
        putProblem(EditProblem.DATA_VALUE_INVALID,
                "значение «<a0>» не подходит для типа <a1> (ключ <a2>)",
                "'<a0>' is not a valid <a1> for <a2>");
        putProblem(EditProblem.TEXT_REJECTED,
                "текст не удалось обработать: слишком сложная разметка",
                "the text could not be processed: the markup is too complex");
        putProblem(EditProblem.ITEM_UNREADABLE,
                "предмет не удалось прочитать, подробности в журнале сервера",
                "the item could not be read, see the server log");
        putProblem(EditProblem.REPAIR_COST_RANGE,
                "стоимость ремонта должна быть от 0 до <a0>",
                "the repair cost must be in 0..<a0>");
        putProblem(EditProblem.COLOR_RANGE,
                "цвет должен быть в пределах от 0 до 16777215",
                "the color must be in 0..16777215");
        putProblem(EditProblem.TRIM_MATERIAL_UNKNOWN,
                "неизвестный материал отделки «<a0>»",
                "unknown trim material '<a0>'");
        putProblem(EditProblem.TRIM_PATTERN_UNKNOWN,
                "неизвестный узор отделки «<a0>»",
                "unknown trim pattern '<a0>'");
        putProblem(EditProblem.KEY_INVALID,
                "некорректный идентификатор «<a0>»",
                "invalid identifier '<a0>'");
        putProblem(EditProblem.EFFECT_UNKNOWN,
                "неизвестный эффект «<a0>»",
                "unknown effect '<a0>'");
        putProblem(EditProblem.EFFECT_DURATION_RANGE,
                "длительность эффекта должна быть -1 (бесконечно) или от 1 до <a0> тиков",
                "the effect duration must be -1 (infinite) or 1..<a0> ticks");
        putProblem(EditProblem.EFFECT_AMPLIFIER_RANGE,
                "усиление эффекта должно быть от 0 до <a0>",
                "the effect amplifier must be in 0..<a0>");
        putProblem(EditProblem.POTION_TYPE_UNKNOWN,
                "неизвестный тип зелья «<a0>»",
                "unknown potion type '<a0>'");
        putProblem(EditProblem.BOOK_TITLE_TOO_LONG,
                "название книги длиннее <a0> символов",
                "the book title is longer than <a0> characters");
        putProblem(EditProblem.BOOK_AUTHOR_TOO_LONG,
                "имя автора книги длиннее <a0> символов",
                "the book author is longer than <a0> characters");
        putProblem(EditProblem.BOOK_GENERATION_UNKNOWN,
                "неизвестное поколение книги «<a0>»",
                "unknown book generation '<a0>'");
        putProblem(EditProblem.SKULL_OWNER_INVALID,
                "владелец головы должен быть ником (до 16 символов: буквы, цифры, _) или UUID, получено «<a0>»",
                "the head owner must be a player name (up to 16 letters, digits or _) or a UUID, got '<a0>'");
        putProblem(EditProblem.COMPASS_WORLD_UNKNOWN,
                "мир «<a0>» не найден на сервере",
                "the world '<a0>' does not exist on this server");
        putProblem(EditProblem.COMPASS_POSITION_RANGE,
                "координаты цели компаса должны быть в пределах ±<a0>",
                "the compass target coordinates must be within +-<a0>");
        putProblem(EditProblem.INSTRUMENT_UNKNOWN,
                "неизвестный инструмент «<a0>»",
                "unknown instrument '<a0>'");
        putProblem(EditProblem.AXOLOTL_VARIANT_UNKNOWN,
                "неизвестный вид аксолотля «<a0>»",
                "unknown axolotl variant '<a0>'");
        putProblem(EditProblem.FISH_PATTERN_UNKNOWN,
                "неизвестный узор рыбы «<a0>»",
                "unknown fish pattern '<a0>'");
        putProblem(EditProblem.DYE_COLOR_UNKNOWN,
                "неизвестный цвет красителя «<a0>»",
                "unknown dye color '<a0>'");
        putProblem(EditProblem.FIREWORK_POWER_RANGE,
                "сила фейерверка должна быть от 0 до <a0>",
                "the firework power must be in 0..<a0>");
        putProblem(EditProblem.FIREWORK_TYPE_UNKNOWN,
                "неизвестная форма взрыва «<a0>»",
                "unknown explosion shape '<a0>'");
        putProblem(EditProblem.BANNER_PATTERN_UNKNOWN,
                "неизвестный узор баннера «<a0>»",
                "unknown banner pattern '<a0>'");
        putProblem(EditProblem.EQUIP_SLOT_UNKNOWN,
                "неизвестный слот экипировки «<a0>»",
                "unknown equipment slot '<a0>'");
        putProblem(EditProblem.ENTITY_TYPE_UNKNOWN,
                "неизвестный тип существа «<a0>»",
                "unknown entity type '<a0>'");
        putProblem(EditProblem.NUTRITION_RANGE,
                "сытность должна быть от 0 до <a0>",
                "the nutrition must be in 0..<a0>");
        putProblem(EditProblem.SATURATION_RANGE,
                "насыщение должно быть в пределах ±<a0>",
                "the saturation must be within +-<a0>");
        putProblem(EditProblem.CONSUME_SECONDS_RANGE,
                "время употребления должно быть от 0 до <a0> секунд",
                "the consume time must be in 0..<a0> seconds");
        putProblem(EditProblem.ANIMATION_UNKNOWN,
                "неизвестная анимация употребления «<a0>»",
                "unknown use animation '<a0>'");
        putProblem(EditProblem.CONSUME_EFFECT_UNKNOWN,
                "неизвестный вид эффекта употребления <a0>",
                "unknown consume effect kind <a0>");
        putProblem(EditProblem.PROBABILITY_RANGE,
                "вероятность должна быть от 0 до 1",
                "the probability must be in 0..1");
        putProblem(EditProblem.TELEPORT_DIAMETER_RANGE,
                "дальность телепортации должна быть от 0 до <a0>",
                "the teleport range must be in 0..<a0>");
        putProblem(EditProblem.REMAINDER_MISSING,
                "остаток после использования не выбран",
                "no item is chosen as the use remainder");
        putProblem(EditProblem.REMAINDER_SLOT_INVALID,
                "из этого слота нельзя взять остаток: он пуст или это редактируемый предмет",
                "the use remainder cannot be taken from this slot: it is empty or it holds the edited item");
        putProblem(EditProblem.REMAINDER_CHANGED,
                "предмет, выбранный как остаток, изменился. Откройте редактор заново",
                "the item chosen as the use remainder has changed. Open the editor again");
        putProblem(EditProblem.KINETIC_TICKS_RANGE,
                "число тиков должно быть от 0 до <a0>",
                "the tick count must be in 0..<a0>");
        putProblem(EditProblem.KINETIC_NUMBER_RANGE,
                "число должно быть конечным и в пределах ±<a0>",
                "the number must be finite and within +-<a0>");
        putProblem(EditProblem.COMPONENT_MODE_UNKNOWN,
                "неизвестное состояние компонента <a0>",
                "unknown component state <a0>");
        verify();
    }

    private Lang() {
    }

    /** Sets the message language: {@code ru}, {@code en} or {@code auto}. */
    public static void setLanguage(String value) {
        language = value == null || value.isBlank() ? "auto" : value.toLowerCase(Locale.ROOT);
    }

    /** Renders a message for the sender; placeholders are substituted only through resolvers. */
    public static Component get(Key key, CommandSender sender, TagResolver... resolvers) {
        return MM.deserialize(table(sender).get(key), resolvers);
    }

    /**
     * Renders the reason of a rejected edit as plain text; the values of the problem are substituted only through
     * resolvers.
     */
    public static Component problem(Problem problem, CommandSender sender) {
        List<String> args = problem.args();
        TagResolver[] resolvers = new TagResolver[args.size()];
        for (int i = 0; i < resolvers.length; i++) {
            resolvers[i] = Placeholder.unparsed(ARG_PREFIX + i, args.get(i));
        }
        return MM.deserialize(problemTable(sender).get(problem.code()), resolvers);
    }

    private static void put(Key key, String ru, String en) {
        RU.put(key, ru);
        EN.put(key, en);
    }

    private static void putProblem(EditProblem problem, String ru, String en) {
        PROBLEM_RU.put(problem, ru);
        PROBLEM_EN.put(problem, en);
    }

    private static void verify() {
        for (Key key : Key.values()) {
            if (!RU.containsKey(key) || !EN.containsKey(key)) {
                throw new IllegalStateException("Missing translation for " + key);
            }
        }
        for (EditProblem problem : EditProblem.values()) {
            if (!PROBLEM_RU.containsKey(problem) || !PROBLEM_EN.containsKey(problem)) {
                throw new IllegalStateException("Missing translation for " + problem);
            }
        }
    }

    private static Map<Key, String> table(CommandSender sender) {
        return isRussian(sender) ? RU : EN;
    }

    private static Map<EditProblem, String> problemTable(CommandSender sender) {
        return isRussian(sender) ? PROBLEM_RU : PROBLEM_EN;
    }

    private static boolean isRussian(CommandSender sender) {
        return switch (language) {
            case "ru" -> true;
            case "en" -> false;
            default -> sender instanceof Player player && "ru".equalsIgnoreCase(player.locale().getLanguage());
        };
    }
}
