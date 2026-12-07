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
