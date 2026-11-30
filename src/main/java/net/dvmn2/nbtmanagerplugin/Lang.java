package net.dvmn2.nbtmanagerplugin;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.EnumMap;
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

    private static void put(Key key, String ru, String en) {
        RU.put(key, ru);
        EN.put(key, en);
    }

    private static void verify() {
        for (Key key : Key.values()) {
            if (!RU.containsKey(key) || !EN.containsKey(key)) {
                throw new IllegalStateException("Missing translation for " + key);
            }
        }
    }

    private static Map<Key, String> table(CommandSender sender) {
        return switch (language) {
            case "ru" -> RU;
            case "en" -> EN;
            default -> sender instanceof Player player
                    && "ru".equalsIgnoreCase(player.locale().getLanguage()) ? RU : EN;
        };
    }
}
