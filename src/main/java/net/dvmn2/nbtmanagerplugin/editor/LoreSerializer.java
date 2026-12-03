package net.dvmn2.nbtmanagerplugin.editor;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
 * <p>A gradient is stored as one colored character per run. Runs of three or more single characters that share
 * everything but the color and whose colors lie on a gradient (see {@link GradientFolder}) are written as one
 * {@code <gradient:...>} tag instead of one color tag per character. The colors then match the stored ones to
 * within one step of a channel.
 *
 * <p>Stateless; safe from any thread.
 */
public final class LoreSerializer {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final String RESET_TAG = "<reset>";
    private static final String GRADIENT_OPEN = "<gradient";
    private static final String GRADIENT_CLOSE = "</gradient>";
    /** A character that cannot occur in a tag; text is serialised after it so that only the tags are kept. */
    private static final String MARKER = "\u0000";

    /** A piece of text with the style it is shown in; the component has neither children nor style of its own. */
    private record Run(Component text, Style style) {
    }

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
            List<Run> runs = new ArrayList<>();
            collectRuns(line, Style.empty(), runs);
            StringBuilder text = new StringBuilder();
            open = appendRuns(runs, open, stripDefaultItalic, text);
            lines.add(text.toString());
        }
        return lines;
    }

    /** Flattens a component and its children into runs, in reading order. */
    private static void collectRuns(Component component, Style parent, List<Run> out) {
        Style resolved = component.style().merge(parent, Style.Merge.Strategy.IF_ABSENT_ON_TARGET);
        if (hasContent(component)) {
            out.add(new Run(component.children(List.of()).style(Style.empty()), resolved));
        }
        for (Component child : component.children()) {
            collectRuns(child, resolved, out);
        }
    }

    /** Appends the runs of one line; returns the style that is open afterwards. */
    private static Style appendRuns(List<Run> runs, Style open, boolean strip, StringBuilder out) {
        Map<Integer, GradientFolder.Fit> folds = findFolds(runs);
        Style current = open;
        int i = 0;
        while (i < runs.size()) {
            GradientFolder.Fit fit = folds.get(i);
            if (fit == null) {
                current = appendTransition(current, runs.get(i).style(), strip, out);
                out.append(MM.serialize(runs.get(i).text()));
                i++;
            } else {
                current = appendGradient(runs, fit, current, strip, out);
                i = fit.end();
            }
        }
        return current;
    }

    /** Writes a gradient stretch as one tag; the color is closed again, so the style afterwards has none. */
    private static Style appendGradient(List<Run> runs, GradientFolder.Fit fit, Style open, boolean strip,
                                        StringBuilder out) {
        Style base = runs.get(fit.start()).style().color(null);
        appendTransition(open, base, strip, out);
        out.append(GRADIENT_OPEN);
        for (int stop : fit.stops()) {
            out.append(':').append(TextColor.color(stop).asHexString());
        }
        out.append('>');
        for (int i = fit.start(); i < fit.end(); i++) {
            out.append(MM.serialize(runs.get(i).text()));
        }
        out.append(GRADIENT_CLOSE);
        return base;
    }

    /** Finds the gradient stretches of a line, keyed by the index of their first run. */
    private static Map<Integer, GradientFolder.Fit> findFolds(List<Run> runs) {
        Map<Integer, GradientFolder.Fit> folds = new HashMap<>();
        int i = 0;
        while (i < runs.size()) {
            int end = i;
            while (end < runs.size() && isCharacter(runs.get(end), runs.get(i))) {
                end++;
            }
            if (end - i >= GradientFolder.MIN_LENGTH) {
                int[] colors = new int[end - i];
                for (int k = 0; k < colors.length; k++) {
                    TextColor color = runs.get(i + k).style().color();
                    colors[k] = color == null ? GradientFolder.ANY : color.value();
                }
                for (GradientFolder.Fit fit : GradientFolder.fold(colors)) {
                    int first = i + fit.start();
                    folds.put(first, new GradientFolder.Fit(first, i + fit.end(), fit.stops()));
                }
            }
            i = Math.max(end, i + 1);
        }
        return folds;
    }

    /**
     * Whether a run can belong to a gradient that starts with {@code first}: one character that is styled like
     * {@code first} apart from its color. A character without a color only counts when it is white space.
     */
    private static boolean isCharacter(Run run, Run first) {
        if (!(run.text() instanceof TextComponent text)
                || text.content().codePointCount(0, text.content().length()) != 1
                || !run.style().color(null).equals(first.style().color(null))) {
            return false;
        }
        return run.style().color() != null || Character.isWhitespace(text.content().codePointAt(0));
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
