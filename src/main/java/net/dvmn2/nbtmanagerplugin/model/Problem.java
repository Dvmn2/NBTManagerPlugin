package net.dvmn2.nbtmanagerplugin.model;

import java.util.Arrays;
import java.util.List;

/**
 * A rejected edit: the reason and the values its message mentions.
 *
 * @param code the reason
 * @param args values for the placeholders of the message, at most {@link #MAX_ARGS}, each at most
 *             {@link #MAX_ARG_CHARS} characters
 */
public record Problem(EditProblem code, List<String> args) {

    /** Most values a problem carries. */
    public static final int MAX_ARGS = 4;
    /** Longest value, UTF-16 units; longer values are cut. */
    public static final int MAX_ARG_CHARS = 64;

    private static final String ELLIPSIS = "...";

    /** Creates a problem; values are converted to text and cut to fit the protocol. */
    public static Problem of(EditProblem code, Object... args) {
        return new Problem(code, Arrays.stream(args)
                .limit(MAX_ARGS)
                .map(value -> cut(String.valueOf(value)))
                .toList());
    }

    private static String cut(String text) {
        if (text.length() <= MAX_ARG_CHARS) {
            return text;
        }
        int end = MAX_ARG_CHARS - ELLIPSIS.length();
        // Do not leave half of a surrogate pair at the end.
        if (Character.isHighSurrogate(text.charAt(end - 1))) {
            end--;
        }
        return text.substring(0, end) + ELLIPSIS;
    }
}
