package net.dvmn2.nbtmanagerplugin.editor;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Serialises stored lore into editor lines, writing a tag only where the style actually changes.
 *
 * <p>{@link RichText#parseLore} joins the editor lines with {@code <br>} and parses them once, so a style left open
 * at the end of a line stays active on the next one. This class is the inverse. It flattens every line into runs of
 * text with their resolved style and keeps the stack of tags it has opened, across lines too. Before each run it
 * writes only what moves the open style to the style of the run: a new tag opens on top of the stack, and a style
 * that has to stop is ended with the closing tag of its own tag ({@code </obfuscated>}). A closing tag also ends
 * the tags above it, so those are opened again right after it. {@code <reset>} is only written where no closing tag
 * can do the job. {@code <!italic>} is used for the default italic. Parsing the result gives back the stored lines.
 *
 * <p>A gradient is stored as one colored character per run. Runs of three or more single characters that share
 * everything but the color and whose colors lie on a gradient (see {@link GradientFolder}) are written as one
 * {@code <gradient:...>} tag instead of one color tag per character. The tag is closed again at once, so the color
 * that was open before it stays open after it. The colors match the stored ones to within one step of a channel.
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

    private enum Kind { COLOR, DECORATION, OTHERS }

    /**
     * A tag that is open: what it sets and the text that opens it.
     *
     * @param kind       what the tag sets
     * @param decoration the decoration of a {@link Kind#DECORATION} tag
     * @param state      the state a {@link Kind#DECORATION} tag sets
     * @param color      the color of a {@link Kind#COLOR} tag
     * @param others     the font, events, insertion and shadow of an {@link Kind#OTHERS} tag
     * @param open       the opening tags as written, such as {@code <white>}
     */
    private record Entry(Kind kind, @Nullable TextDecoration decoration, TextDecoration.State state,
                         @Nullable TextColor color, Style others, String open) {

        /** Whether a closing tag of its own ends this tag; a negated decoration and event tags have none. */
        boolean isClosable() {
            return kind == Kind.COLOR || kind == Kind.DECORATION && state == TextDecoration.State.TRUE;
        }

        String close() {
            return "</" + open.substring(1, open.length() - 1) + ">";
        }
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
        List<Entry> stack = new ArrayList<>();
        for (Component line : lore) {
            List<Run> runs = new ArrayList<>();
            collectRuns(line, Style.empty(), runs);
            StringBuilder text = new StringBuilder();
            appendRuns(runs, stack, stripDefaultItalic, text);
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

    /** Appends the runs of one line; the stack holds the tags that are open before and after it. */
    private static void appendRuns(List<Run> runs, List<Entry> stack, boolean strip, StringBuilder out) {
        Map<Integer, GradientFolder.Fit> folds = findFolds(runs);
        int i = 0;
        while (i < runs.size()) {
            GradientFolder.Fit fit = folds.get(i);
            if (fit == null) {
                appendTransition(stack, runs.get(i).style(), strip, out);
                out.append(MM.serialize(runs.get(i).text()));
                i++;
            } else {
                appendGradient(runs, fit, stack, strip, out);
                i = fit.end();
            }
        }
    }

    /** Writes a gradient stretch as one tag. The tag is closed again, so the open color is the same afterwards. */
    private static void appendGradient(List<Run> runs, GradientFolder.Fit fit, List<Entry> stack, boolean strip,
                                       StringBuilder out) {
        Style base = runs.get(fit.start()).style().color(styleOf(stack).color());
        appendTransition(stack, base, strip, out);
        out.append(GRADIENT_OPEN);
        for (int stop : fit.stops()) {
            out.append(':').append(TextColor.color(stop).asHexString());
        }
        out.append('>');
        for (int i = fit.start(); i < fit.end(); i++) {
            out.append(MM.serialize(runs.get(i).text()));
        }
        out.append(GRADIENT_CLOSE);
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

    /** Appends the tags that turn the style of the open tags into {@code target}; updates the stack. */
    private static void appendTransition(List<Entry> stack, Style target, boolean strip, StringBuilder out) {
        Style open = styleOf(stack);
        Style targetOthers = others(target);
        if (!others(open).isEmpty() && !others(open).equals(targetOthers)) {
            // Events and fonts have no closing tag the editor could write.
            out.append(RESET_TAG);
            stack.clear();
            open = Style.empty();
        }
        boolean dropColor = target.color() == null && open.color() != null;
        Set<TextDecoration> dropped = EnumSet.noneOf(TextDecoration.class);
        for (TextDecoration decoration : TextDecoration.values()) {
            boolean unsettable = !(strip && decoration == TextDecoration.ITALIC);
            if (unsettable && target.decoration(decoration) == TextDecoration.State.NOT_SET
                    && open.decoration(decoration) != TextDecoration.State.NOT_SET) {
                dropped.add(decoration);
            }
        }
        if (dropColor || !dropped.isEmpty()) {
            close(stack, dropColor, dropped, out);
            open = styleOf(stack);
        }
        if (!targetOthers.isEmpty() && !targetOthers.equals(others(open))) {
            push(stack, new Entry(Kind.OTHERS, null, TextDecoration.State.NOT_SET, null, targetOthers,
                    openingOf(Component.text(MARKER).style(targetOthers))), out);
        }
        if (target.color() != null && !target.color().equals(open.color())) {
            push(stack, new Entry(Kind.COLOR, null, TextDecoration.State.NOT_SET, target.color(), Style.empty(),
                    openingOf(Component.text(MARKER).color(target.color()))), out);
        }
        for (TextDecoration decoration : TextDecoration.values()) {
            TextDecoration.State wanted = effective(target.decoration(decoration), decoration, strip);
            if (wanted != effective(open.decoration(decoration), decoration, strip)) {
                push(stack, new Entry(Kind.DECORATION, decoration, wanted, null, Style.empty(),
                        openingOf(Component.text(MARKER).decoration(decoration, wanted))), out);
            }
        }
    }

    /**
     * Ends the color and the decorations that the target does not have. The closing tag of the lowest of them also
     * ends every tag above it, so the tags above that stay are opened again.
     */
    private static void close(List<Entry> stack, boolean dropColor, Set<TextDecoration> dropped, StringBuilder out) {
        int lowest = 0;
        while (lowest < stack.size() && !isDropped(stack.get(lowest), dropColor, dropped)) {
            lowest++;
        }
        if (lowest == stack.size()) {
            return;
        }
        List<Entry> kept = new ArrayList<>();
        for (Entry entry : stack.subList(lowest, stack.size())) {
            if (!isDropped(entry, dropColor, dropped)) {
                kept.add(entry);
            }
        }
        Entry first = stack.get(lowest);
        if (first.isClosable()) {
            out.append(first.close());
            stack.subList(lowest, stack.size()).clear();
        } else {
            out.append(RESET_TAG);
            kept.addAll(0, stack.subList(0, lowest));
            stack.clear();
        }
        for (Entry entry : kept) {
            push(stack, entry, out);
        }
    }

    private static boolean isDropped(Entry entry, boolean dropColor, Set<TextDecoration> dropped) {
        return entry.kind() == Kind.COLOR && dropColor
                || entry.kind() == Kind.DECORATION && dropped.contains(entry.decoration());
    }

    private static void push(List<Entry> stack, Entry entry, StringBuilder out) {
        out.append(entry.open());
        stack.add(entry);
    }

    /** The tags that a component with the marker text opens, as written in front of the marker. */
    private static String openingOf(Component marked) {
        String text = MM.serialize(marked);
        return text.substring(0, text.indexOf(MARKER));
    }

    /** The style that the open tags give to the text after them; a later tag wins. */
    private static Style styleOf(List<Entry> stack) {
        Style.Builder builder = Style.style();
        for (Entry entry : stack) {
            switch (entry.kind()) {
                case COLOR -> builder.color(entry.color());
                case DECORATION -> builder.decoration(entry.decoration(), entry.state());
                case OTHERS -> builder.merge(entry.others());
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
