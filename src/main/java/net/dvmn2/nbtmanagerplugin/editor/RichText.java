package net.dvmn2.nbtmanagerplugin.editor;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.minimessage.tag.standard.StandardTags;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Converts between editor text (MiniMessage) and components stored on items.
 *
 * <p>Safe from any thread. The editor text is the administrator's own markup, so it is deserialised as a whole
 * and is never spliced into another template. Only the tags that the configuration allows are understood: the
 * core tags (colors, decorations, gradient, reset, line break) always, the others only when listed in
 * {@code settings.allowed-tags}; a tag that is not allowed stays plain text, and the serializer never writes it.
 * A closing tag closes only its own tag ({@link TagNesting}), unlike plain MiniMessage, where it also closes the
 * tags opened after it.
 *
 * <p>Reading is more tolerant than writing: the serializer always understands {@code translatable} and
 * {@code keybind} components, so an item that carries one can be opened whatever {@code settings.allowed-tags}
 * says. Whether such a tag survives a save is still decided by the parser. A component that no tag can express is
 * shown as its plain text.
 *
 * <p>Holds two pieces of static mutable state, the configured parser and serializer, replaced by
 * {@link #configure}.
 */
public final class RichText {

    /** Tags that cannot be switched off: the editor and the serializer write them themselves. */
    private static final Map<String, TagResolver> CORE_TAGS = new LinkedHashMap<>();
    /** Tags that {@code settings.allowed-tags} can switch on. */
    private static final Map<String, TagResolver> OPTIONAL_TAGS = new LinkedHashMap<>();

    /** Optional tags the serializer writes even when the parser does not understand them. */
    private static final Set<String> READABLE_TAGS = Set.of("translatable", "keybind");

    static {
        CORE_TAGS.put("color", StandardTags.color());
        CORE_TAGS.put("decorations", StandardTags.decorations());
        CORE_TAGS.put("gradient", StandardTags.gradient());
        CORE_TAGS.put("reset", StandardTags.reset());
        CORE_TAGS.put("newline", StandardTags.newline());
        OPTIONAL_TAGS.put("rainbow", StandardTags.rainbow());
        OPTIONAL_TAGS.put("transition", StandardTags.transition());
        OPTIONAL_TAGS.put("font", StandardTags.font());
        OPTIONAL_TAGS.put("shadow", StandardTags.shadowColor());
        OPTIONAL_TAGS.put("click", StandardTags.clickEvent());
        OPTIONAL_TAGS.put("hover", StandardTags.hoverEvent());
        OPTIONAL_TAGS.put("insertion", StandardTags.insertion());
        OPTIONAL_TAGS.put("keybind", StandardTags.keybind());
        OPTIONAL_TAGS.put("translatable", StandardTags.translatable());
        OPTIONAL_TAGS.put("selector", StandardTags.selector());
        OPTIONAL_TAGS.put("score", StandardTags.score());
        OPTIONAL_TAGS.put("nbt", StandardTags.nbt());
    }

    private static volatile MiniMessage mm = build(Set.of());
    private static volatile MiniMessage serializer = build(READABLE_TAGS);
    private static final String LINE_BREAK_TAG = "<br>";
    private static final String LINE_BREAK = "\n";

    /** The place a text is used; decides whether the default italic applies. */
    public enum Kind {
        CUSTOM_NAME(0),
        ITEM_NAME(1),
        LORE(2),
        /** A whole lore, one editor line per text line; rendered with {@link RichText#parseLore}. */
        LORE_BLOCK(3);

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

    /** Returns the names that {@code settings.allowed-tags} may contain. */
    public static Set<String> optionalTags() {
        return Set.copyOf(OPTIONAL_TAGS.keySet());
    }

    /**
     * Sets the optional tags that are understood from now on; names that are not optional tags are ignored.
     *
     * @param allowed names from {@link #optionalTags()}
     */
    public static void configure(Set<String> allowed) {
        Set<String> readable = new LinkedHashSet<>(allowed);
        readable.addAll(READABLE_TAGS);
        mm = build(allowed);
        serializer = build(readable);
    }

    /**
     * Writes one component without children as editor text.
     *
     * <p>A component that no allowed tag can express (a selector, a score, NBT, or a style with events that are not
     * allowed) is written as its escaped plain text instead of failing, because an item the editor cannot read
     * cannot be opened at all.
     */
    static String serializeRun(Component run) {
        try {
            return serializer.serialize(run);
        } catch (IllegalStateException ex) {
            // MiniMessage reports a component that no tag claims with this exception; plain text is the fallback.
            return serializer.escapeTags(PlainTextComponentSerializer.plainText().serialize(run));
        }
    }

    private static MiniMessage build(Set<String> allowed) {
        Set<TagResolver> resolvers = new LinkedHashSet<>(CORE_TAGS.values());
        OPTIONAL_TAGS.forEach((name, resolver) -> {
            if (allowed.contains(name)) {
                resolvers.add(resolver);
            }
        });
        return MiniMessage.builder().tags(TagResolver.resolver(resolvers)).build();
    }

    /** Parses editor text into the component that will be stored on the item. */
    public static Component parse(String text, Kind kind, boolean stripDefaultItalic) {
        Component component = mm.deserialize(TagNesting.normalize(text));
        if (stripDefaultItalic && kind.hasDefaultItalic()) {
            return component.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
        }
        return component;
    }

    /**
     * Parses a whole lore into the components stored on the item, one per lore line.
     *
     * <p>The lines are joined with {@code <br>} and parsed once, so a tag opened on one line stays active on the
     * following lines until it is closed. Minecraft cannot carry a style across lore lines, so the result is
     * split at every line break and the active styles are copied onto each part. An explicit {@code <br>} in a
     * line therefore adds a lore line as well.
     *
     * @param lines            editor lines, without line breaks
     * @param stripDefaultItalic switch off the default italic on every line unless the text sets it
     * @return the lore lines; empty when {@code lines} is empty
     */
    public static List<Component> parseLore(List<String> lines, boolean stripDefaultItalic) {
        if (lines.isEmpty()) {
            return List.of();
        }
        List<Component> result = new ArrayList<>();
        String joined = TagNesting.normalize(String.join(LINE_BREAK_TAG, lines));
        for (Component line : splitLines(mm.deserialize(joined))) {
            result.add(stripDefaultItalic
                    ? line.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE) : line);
        }
        return List.copyOf(result);
    }

    /**
     * Serialises a stored component into editor text; the italic that {@link #parse} adds is hidden.
     *
     * <p>Written like a lore line ({@link LoreSerializer}): a tag only where the style changes, and per-character
     * colors that form a gradient folded back into one {@code <gradient>} tag.
     */
    public static String serialize(Component component, Kind kind, boolean stripDefaultItalic) {
        return LoreSerializer.serialize(List.of(component), stripDefaultItalic && kind.hasDefaultItalic()).get(0);
    }

    /**
     * Splits a component at every line break in its text. Every returned line carries the style of the
     * components it came from, so the lines render as they would inside the original component.
     */
    private static List<Component> splitLines(Component component) {
        List<Component> lines = new ArrayList<>();
        Component current;
        if (component instanceof TextComponent text) {
            String[] pieces = text.content().split(LINE_BREAK, -1);
            current = text.content(pieces[0]).children(List.of());
            for (int i = 1; i < pieces.length; i++) {
                lines.add(current);
                current = Component.text(pieces[i]).style(component.style());
            }
        } else {
            current = component.children(List.of());
        }
        for (Component child : component.children()) {
            List<Component> childLines = splitLines(child);
            current = current.append(childLines.get(0));
            for (int i = 1; i < childLines.size(); i++) {
                lines.add(current);
                // The parent's style is repeated on the new line so that the child keeps inheriting it.
                current = Component.text().style(component.style()).append(childLines.get(i)).build();
            }
        }
        lines.add(current);
        return lines;
    }
}
