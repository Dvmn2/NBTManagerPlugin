package net.dvmn2.nbtmanagerplugin.editor;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;

import java.util.ArrayList;
import java.util.List;

/**
 * Serialises stored lore into editor lines, writing a tag only where the style actually changes.
 *
 * <p>{@link RichText#parseLore} joins the editor lines with {@code <br>} and parses them once, so a style left open
 * at the end of a line stays active on the next one. This class is the inverse. It flattens every line into runs of
 * text with their resolved style, keeps the style that is open across lines and, before each run, writes only the
 * tags that move the open style to the style of the run. A style that has to stop is written as {@code <reset>}
 * followed by the tags of the new style; {@code <!italic>} is used for the default italic. Parsing the result
 * gives back the stored lines.
 *
 * <p>Stateless; safe from any thread.
 */
public final class LoreSerializer {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final String RESET_TAG = "<reset>";
    /** A character that cannot occur in a tag; text is serialised after it so that only the tags are kept. */
    private static final String MARKER = "\u0000";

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
        Style open = Style.empty();
        for (Component line : lore) {
            StringBuilder text = new StringBuilder();
            open = appendRuns(line, Style.empty(), open, stripDefaultItalic, text);
            lines.add(text.toString());
        }
        return lines;
    }

    /** Appends the runs of a component and its children; returns the style that is open afterwards. */
    private static Style appendRuns(Component component, Style parent, Style open, boolean strip, StringBuilder out) {
        Style resolved = component.style().merge(parent, Style.Merge.Strategy.IF_ABSENT_ON_TARGET);
        Style current = open;
        if (hasContent(component)) {
            current = appendTransition(current, resolved, strip, out);
            out.append(MM.serialize(component.children(List.of()).style(Style.empty())));
        }
        for (Component child : component.children()) {
            current = appendRuns(child, resolved, current, strip, out);
        }
        return current;
    }

    /** Appends the tags that turn the open style into {@code target}; returns {@code target}. */
    private static Style appendTransition(Style open, Style target, boolean strip, StringBuilder out) {
        Style from = open;
        if (needsReset(from, target, strip)) {
            out.append(RESET_TAG);
            from = Style.empty();
        }
        Style change = changes(from, target, strip);
        if (!change.isEmpty()) {
            String marked = MM.serialize(Component.text(MARKER).style(change));
            out.append(marked, 0, marked.indexOf(MARKER));
        }
        return target;
    }

    /** Whether the open style has something the target does not, which only {@code <reset>} can remove. */
    private static boolean needsReset(Style open, Style target, boolean strip) {
        if (target.color() == null && open.color() != null) {
            return true;
        }
        for (TextDecoration decoration : TextDecoration.values()) {
            boolean unsettable = !(strip && decoration == TextDecoration.ITALIC);
            if (unsettable && target.decoration(decoration) == TextDecoration.State.NOT_SET
                    && open.decoration(decoration) != TextDecoration.State.NOT_SET) {
                return true;
            }
        }
        Style openOthers = others(open);
        return !openOthers.isEmpty() && !openOthers.equals(others(target));
    }

    /** The parts of {@code target} that differ from the open style. */
    private static Style changes(Style open, Style target, boolean strip) {
        Style targetOthers = others(target);
        Style.Builder builder = targetOthers.equals(others(open)) ? Style.style() : targetOthers.toBuilder();
        if (target.color() != null && !target.color().equals(open.color())) {
            builder.color(target.color());
        }
        for (TextDecoration decoration : TextDecoration.values()) {
            TextDecoration.State wanted = effective(target.decoration(decoration), decoration, strip);
            if (wanted != effective(open.decoration(decoration), decoration, strip)) {
                builder.decoration(decoration, wanted);
            }
        }
        return builder.build();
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

    private static boolean hasContent(Component component) {
        return !(component instanceof TextComponent text && text.content().isEmpty());
    }
}
