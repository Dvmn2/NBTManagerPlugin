package net.dvmn2.nbtmanagerplugin.editor;

import java.util.ArrayList;
import java.util.List;

/**
 * Finds the stretches of per-character colors that a {@code <gradient>} tag produced, so that they can be written
 * back as one tag.
 *
 * <p>MiniMessage colors the i-th of n characters of a gradient with the position {@code i / (n - 1)} along the
 * colors of the tag, interpolating each RGB channel and rounding. This class inverts that: a stretch fits when
 * every known color is within {@link #TOLERANCE} of the interpolated one. Stateless; safe from any thread.
 */
final class GradientFolder {

    /** Shortest stretch that is folded; two characters cannot be told apart from two plain colors. */
    static final int MIN_LENGTH = 3;
    /** Most colors a folded gradient may have. */
    static final int MAX_STOPS = 8;
    /** Fewest characters between two stops of a gradient with more than two colors. */
    private static final int MIN_SEGMENT_STEP = 2;
    /** Largest accepted difference of one RGB channel, absorbing the rounding of the original gradient. */
    private static final int TOLERANCE = 1;
    /** Longest stretch searched; bounds the quadratic search on very long lines. */
    private static final int MAX_LENGTH = 512;
    private static final int CHANNEL_MASK = 0xFF;
    private static final int RED_SHIFT = 16;
    private static final int GREEN_SHIFT = 8;
    /** Marks a character whose color does not matter, such as a space. */
    static final int ANY = -1;

    /**
     * A stretch of characters that is one gradient.
     *
     * @param start first character, inclusive
     * @param end   last character, exclusive
     * @param stops the RGB colors of the gradient tag, at least two
     */
    record Fit(int start, int end, List<Integer> stops) {

        Fit {
            stops = List.copyOf(stops);
        }
    }

    private GradientFolder() {
    }

    /**
     * Finds non-overlapping gradient stretches, longest first from the left.
     *
     * @param rgb the color of each character as {@code 0xRRGGBB}, or {@link #ANY}
     * @return the stretches in order; empty when nothing is a gradient
     */
    static List<Fit> fold(int[] rgb) {
        List<Fit> fits = new ArrayList<>();
        int i = 0;
        while (i < rgb.length) {
            Fit fit = rgb[i] == ANY ? null : longestFrom(rgb, i);
            if (fit == null) {
                i++;
            } else {
                fits.add(fit);
                i = fit.end();
            }
        }
        return fits;
    }

    private static Fit longestFrom(int[] rgb, int start) {
        int last = Math.min(rgb.length, start + MAX_LENGTH) - 1;
        for (int end = last; end >= start + MIN_LENGTH - 1; end--) {
            if (rgb[end] == ANY) {
                continue;
            }
            Fit fit = fit(rgb, start, end);
            if (fit != null) {
                return fit;
            }
        }
        return null;
    }

    /** Tries two colors first, then more colors whose stops land on whole characters. */
    private static Fit fit(int[] rgb, int start, int end) {
        int length = end - start + 1;
        for (int count = 2; count <= MAX_STOPS && count <= length; count++) {
            if ((length - 1) % (count - 1) != 0) {
                continue;
            }
            List<Integer> stops = new ArrayList<>(count);
            int step = (length - 1) / (count - 1);
            if (count > 2 && step < MIN_SEGMENT_STEP) {
                // Every character would be a stop of its own, which fits any text and proves nothing.
                break;
            }
            for (int s = 0; s < count; s++) {
                int color = rgb[start + s * step];
                if (color == ANY) {
                    break;
                }
                stops.add(color);
            }
            if (stops.size() == count && !isFlat(stops) && matches(rgb, start, length, stops)) {
                return new Fit(start, end + 1, stops);
            }
        }
        return null;
    }

    private static boolean isFlat(List<Integer> stops) {
        for (int stop : stops) {
            if (stop != stops.get(0)) {
                return false;
            }
        }
        return true;
    }

    private static boolean matches(int[] rgb, int start, int length, List<Integer> stops) {
        int segments = stops.size() - 1;
        for (int i = 0; i < length; i++) {
            int actual = rgb[start + i];
            if (actual == ANY) {
                continue;
            }
            float position = (float) i / (length - 1) * segments;
            int segment = Math.min((int) position, segments - 1);
            int expected = lerp(position - segment, stops.get(segment), stops.get(segment + 1));
            if (!isClose(actual, expected)) {
                return false;
            }
        }
        return true;
    }

    private static int lerp(float fraction, int from, int to) {
        return channel(fraction, from, to, RED_SHIFT) << RED_SHIFT
                | channel(fraction, from, to, GREEN_SHIFT) << GREEN_SHIFT
                | channel(fraction, from, to, 0);
    }

    private static int channel(float fraction, int from, int to, int shift) {
        int a = from >> shift & CHANNEL_MASK;
        int b = to >> shift & CHANNEL_MASK;
        return Math.round(a + fraction * (b - a));
    }

    private static boolean isClose(int actual, int expected) {
        return Math.abs((actual >> RED_SHIFT & CHANNEL_MASK) - (expected >> RED_SHIFT & CHANNEL_MASK)) <= TOLERANCE
                && Math.abs((actual >> GREEN_SHIFT & CHANNEL_MASK) - (expected >> GREEN_SHIFT & CHANNEL_MASK))
                <= TOLERANCE
                && Math.abs((actual & CHANNEL_MASK) - (expected & CHANNEL_MASK)) <= TOLERANCE;
    }
}
