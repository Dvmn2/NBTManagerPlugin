package net.dvmn2.nbtmanagerplugin.editor;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.jetbrains.annotations.Nullable;

/**
 * Converts between editor text (MiniMessage) and components stored on items.
 *
 * <p>Stateless; safe from any thread. The editor text is the administrator's own markup, so it is
 * deserialised as a whole and is never spliced into another template.
 */
public final class RichText {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    /** The place a text is used; decides whether the default italic applies. */
    public enum Kind {
        CUSTOM_NAME(0),
        ITEM_NAME(1),
        LORE(2);

        private final int id;

        Kind(int id) {
            this.id = id;
        }

        public int getId() {
            return id;
        }

        /** Returns the kind with the given wire id, or null if unknown. */
        public static @Nullable Kind fromId(int id) {
            for (Kind kind : values()) {
                if (kind.id == id) {
                    return kind;
                }
            }
            return null;
        }

        private boolean hasDefaultItalic() {
            return this != ITEM_NAME;
        }
    }

    private RichText() {
    }

    /** Parses editor text into the component that will be stored on the item. */
    public static Component parse(String text, Kind kind, boolean stripDefaultItalic) {
        Component component = MM.deserialize(text);
        if (stripDefaultItalic && kind.hasDefaultItalic()) {
            return component.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
        }
        return component;
    }

    /** Serialises a stored component into editor text; the italic that {@link #parse} adds is hidden. */
    public static String serialize(Component component, Kind kind, boolean stripDefaultItalic) {
        Component shown = component;
        if (stripDefaultItalic && kind.hasDefaultItalic()
                && component.decoration(TextDecoration.ITALIC) == TextDecoration.State.FALSE) {
            shown = component.decoration(TextDecoration.ITALIC, TextDecoration.State.NOT_SET);
        }
        return MM.serialize(shown);
    }
}
