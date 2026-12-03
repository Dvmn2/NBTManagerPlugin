package net.dvmn2.nbtmanagerplugin.editor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Rewrites editor text so that a closing tag closes only its own tag.
 *
 * <p>MiniMessage closes every tag that was opened after the one a closing tag names: in
 * {@code <bold><white>a</bold>b} the {@code </bold>} also ends the white. The editor wants the
 * stricter reading, so each closing tag that has other tags open above it is rewritten: the tags above are closed,
 * the closing tag follows and the tags above are opened again, giving {@code <bold><white>a</white></bold><white>b}.
 * Text that is nested properly comes out unchanged.
 *
 * <p>Only tags that change how text looks are tracked: decorations, colors, {@code gradient}, {@code transition},
 * {@code rainbow}, {@code pride}, {@code font}, {@code shadow}, {@code click}, {@code hover} and
 * {@code insertion}. Every other tag, and every tag that is malformed, is copied as it is. A gradient that has to be
 * opened again starts anew at that point. Stateless; safe from any thread.
 */
final class TagNesting {

    /** Most tags tracked at once; further tags are copied without being tracked. */
    private static final int MAX_STACK = 64;
    /** Longest tag read, characters; a longer stretch is plain text. */
    private static final int MAX_TAG_LENGTH = 512;
    private static final int HEX_LENGTH = 7;
    private static final int HEX_RADIX = 16;

    private static final Set<String> COLOR_NAMES = Set.of(
            "black", "dark_blue", "dark_green", "dark_aqua", "dark_red", "dark_purple", "gold", "gray", "grey",
            "dark_gray", "dark_grey", "blue", "green", "aqua", "red", "light_purple", "yellow", "white",
            "color", "colour", "c");
    private static final Set<String> OTHER_NAMES = Set.of(
            "gradient", "transition", "rainbow", "pride", "font", "shadow", "click", "hover", "insertion");

    /** A tag read from the source. */
    private record Tag(String raw, String name, boolean closing, boolean negated, int end) {
    }

    /** An open tag: the key a closing tag is matched by, its opening text and the text that closes it. */
    private record Open(String key, String open, String close) {
    }

    private TagNesting() {
    }

    /** Returns {@code source} with every closing tag rewritten to close only its own tag. */
    static String normalize(String source) {
        StringBuilder out = new StringBuilder(source.length() + 16);
        List<Open> stack = new ArrayList<>();
        int i = 0;
        while (i < source.length()) {
            char c = source.charAt(i);
            if (c == '\\' && i + 1 < source.length() && (source.charAt(i + 1) == '<'
                    || source.charAt(i + 1) == '\\')) {
                out.append(c).append(source.charAt(i + 1));
                i += 2;
                continue;
            }
            Tag tag = c == '<' ? readTag(source, i) : null;
            if (tag == null) {
                out.append(c);
                i++;
                continue;
            }
            handle(tag, stack, out);
            i = tag.end();
        }
        return out.toString();
    }

    private static void handle(Tag tag, List<Open> stack, StringBuilder out) {
        if (tag.name().equals("reset") && !tag.closing()) {
            stack.clear();
            out.append(tag.raw());
            return;
        }
        String key = keyOf(tag.name());
        if (key == null) {
            out.append(tag.raw());
            return;
        }
        if (!tag.closing()) {
            if (stack.size() < MAX_STACK) {
                stack.add(new Open(key, tag.raw(), "</" + (tag.negated() ? "!" : "") + tag.name() + ">"));
            }
            out.append(tag.raw());
            return;
        }
        int index = -1;
        for (int k = stack.size() - 1; k >= 0; k--) {
            if (stack.get(k).key().equals(key)) {
                index = k;
                break;
            }
        }
        if (index < 0) {
            out.append(tag.raw());
            return;
        }
        List<Open> above = new ArrayList<>(stack.subList(index + 1, stack.size()));
        for (int k = above.size() - 1; k >= 0; k--) {
            out.append(above.get(k).close());
        }
        out.append(tag.raw());
        stack.subList(index, stack.size()).clear();
        for (Open open : above) {
            out.append(open.open());
            stack.add(open);
        }
    }

    /** The name a tag is matched by when it is closed, or null for a tag that is not tracked. */
    private static String keyOf(String name) {
        String decoration = switch (name) {
            case "bold", "b" -> "bold";
            case "italic", "i", "em" -> "italic";
            case "underlined", "u" -> "underlined";
            case "strikethrough", "st" -> "strikethrough";
            case "obfuscated", "obf" -> "obfuscated";
            default -> null;
        };
        if (decoration != null) {
            return decoration;
        }
        if (COLOR_NAMES.contains(name) || isHex(name)) {
            return "color";
        }
        return OTHER_NAMES.contains(name) ? name : null;
    }

    private static boolean isHex(String name) {
        if (name.length() != HEX_LENGTH || name.charAt(0) != '#') {
            return false;
        }
        for (int i = 1; i < name.length(); i++) {
            if (Character.digit(name.charAt(i), HEX_RADIX) < 0) {
                return false;
            }
        }
        return true;
    }

    /**
     * Reads the tag that starts at {@code start}, honouring quotes. Returns null when the characters there are not
     * a tag: no closing bracket, a second opening bracket first, or no valid name.
     */
    private static Tag readTag(String source, int start) {
        int i = start + 1;
        boolean closing = false;
        if (i < source.length() && source.charAt(i) == '/') {
            closing = true;
            i++;
        }
        boolean negated = false;
        if (i < source.length() && source.charAt(i) == '!') {
            negated = true;
            i++;
        }
        StringBuilder name = new StringBuilder();
        boolean inName = true;
        char quote = 0;
        int limit = Math.min(source.length(), start + MAX_TAG_LENGTH);
        while (i < limit) {
            char c = source.charAt(i);
            if (quote != 0) {
                if (c == '\\' && i + 1 < source.length()) {
                    i += 2;
                    continue;
                }
                if (c == quote) {
                    quote = 0;
                }
            } else if (c == '\'' || c == '"') {
                quote = c;
                inName = false;
            } else if (c == '<') {
                return null;
            } else if (c == ':') {
                inName = false;
            } else if (c == '>') {
                String text = name.toString().toLowerCase(Locale.ROOT);
                return text.isEmpty() || !isNameValid(text) ? null
                        : new Tag(source.substring(start, i + 1), text, closing, negated, i + 1);
            } else if (inName) {
                name.append(c);
            }
            i++;
        }
        return null;
    }

    private static boolean isNameValid(String name) {
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (!(Character.isLetterOrDigit(c) || c == '_' || c == '#' || c == '.' || c == '-')) {
                return false;
            }
        }
        return true;
    }
}
