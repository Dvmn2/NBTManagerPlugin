package net.dvmn2.nbtmanagerplugin.editor;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Serialises stored lore into editor lines without repeating styles that the previous line already leaves open.
 *
 * <p>{@link RichText#parseLore} joins the editor lines with {@code <br>} and parses them once, so a style left open
 * at the end of a line stays active on the next one. This class is the inverse: a style that the next line has too is
 * not written again, a style that must stop is written as {@code <!bold>} and {@code <reset>} is used when a style
 * cannot be switched off any other way. Parsing the result gives back the stored lines.
 *
 * <p>Stateless; safe from any thread.
 */
public final class LoreSerializer {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final String RESET_TAG = "<reset>";

    private LoreSerializer() {
    }

    /**
     * Serialises a stored lore.
     *
     * @param lore               stored lore lines
     * @param stripDefaultItalic whether the implicit {@code italic=false} is hidden, as in {@link RichText}
     * @return one editor line per lore line, in the same order
     */
    public static List<String> serialize(List<Component> lore, boolean stripDefaultItalic) {
        List<String> lines = new ArrayList<>(lore.size());
        Style carried = Style.empty();
        for (Component line : lore) {
            Style end = lastStyle(line, Style.empty(), null);
            if (end == null) {
                lines.add("");
                continue;
            }
            Style root = line.style();
            if (stripDefaultItalic && root.decoration(TextDecoration.ITALIC) == TextDecoration.State.FALSE) {
                root = root.decoration(TextDecoration.ITALIC, TextDecoration.State.NOT_SET);
            }
            boolean reset = needsReset(root, carried, stripDefaultItalic);
            Style base = reset ? Style.empty() : carried;
            String text = MM.serialize(line.style(withoutRepeats(root, base, stripDefaultItalic)));
            lines.add(reset ? RESET_TAG + text : text);
            carried = end;
        }
        return lines;
    }

    /** Whether the carried style has something the line does not set and that cannot be written as a tag. */
    private static boolean needsReset(Style root, Style carried, boolean strip) {
        if (root.color() == null && carried.color() != null) {
            return true;
        }
        for (TextDecoration decoration : TextDecoration.values()) {
            boolean cannotUnset = !(strip && decoration == TextDecoration.ITALIC);
            if (cannotUnset && root.decoration(decoration) == TextDecoration.State.NOT_SET
                    && carried.decoration(decoration) != TextDecoration.State.NOT_SET) {
                return true;
            }
        }
        Style carriedOthers = others(carried);
        return !carriedOthers.isEmpty() && !carriedOthers.equals(others(root));
    }

    /** The root style of a line with everything the carried style already provides removed. */
    private static Style withoutRepeats(Style root, Style carried, boolean strip) {
        Style result = root;
        if (root.color() != null && Objects.equals(root.color(), carried.color())) {
            result = result.color(null);
        }
        for (TextDecoration decoration : TextDecoration.values()) {
            TextDecoration.State wanted = effective(root.decoration(decoration), decoration, strip);
            TextDecoration.State have = effective(carried.decoration(decoration), decoration, strip);
            if (wanted == have) {
                result = result.decoration(decoration, TextDecoration.State.NOT_SET);
            } else if (root.decoration(decoration) == TextDecoration.State.NOT_SET) {
                result = result.decoration(decoration, wanted);
            }
        }
        if (others(root).equals(others(carried))) {
            result = withoutOthers(result);
        }
        return result;
    }

    /** With the default italic hidden, an unset italic means {@code false}. */
    private static TextDecoration.State effective(TextDecoration.State state, TextDecoration decoration,
                                                  boolean strip) {
        return strip && decoration == TextDecoration.ITALIC && state == TextDecoration.State.NOT_SET
                ? TextDecoration.State.FALSE : state;
    }

    /** Font, events, insertion and shadow: the parts of a style that are neither color nor decoration. */
    private static Style others(Style style) {
        return Style.style()
                .font(style.font())
                .clickEvent(style.clickEvent())
                .hoverEvent(style.hoverEvent())
                .insertion(style.insertion())
                .shadowColor(style.shadowColor())
                .build();
    }

    private static Style withoutOthers(Style style) {
        Style.Builder builder = Style.style().color(style.color());
        for (TextDecoration decoration : TextDecoration.values()) {
            builder.decoration(decoration, style.decoration(decoration));
        }
        return builder.build();
    }

    /** The style that is open after the last component with content; {@code null} when there is none. */
    private static @Nullable Style lastStyle(Component component, Style parent, @Nullable Style last) {
        Style resolved = component.style().merge(parent, Style.Merge.Strategy.IF_ABSENT_ON_TARGET);
        Style result = hasContent(component) ? resolved : last;
        for (Component child : component.children()) {
            result = lastStyle(child, resolved, result);
        }
        return result;
    }

    private static boolean hasContent(Component component) {
        return !(component instanceof TextComponent text && text.content().isEmpty());
    }
}
