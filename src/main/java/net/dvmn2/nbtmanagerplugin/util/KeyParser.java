package net.dvmn2.nbtmanagerplugin.util;

import org.bukkit.NamespacedKey;
import org.jetbrains.annotations.Nullable;

import java.util.regex.Pattern;

/** Parses untrusted namespaced identifiers sent by clients. */
public final class KeyParser {

    private static final int MAX_KEY_LENGTH = 256;
    private static final String DEFAULT_NAMESPACE = "minecraft:";
    private static final Pattern KEY_PATTERN = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    private KeyParser() {
    }

    /**
     * Parses a key; input without a namespace is normalised to {@code minecraft:}.
     *
     * @return the key, or null if the text is not a valid identifier
     */
    public static @Nullable NamespacedKey parse(String raw) {
        if (raw.isEmpty() || raw.length() > MAX_KEY_LENGTH) {
            return null;
        }
        String normalized = raw.indexOf(':') < 0 ? DEFAULT_NAMESPACE + raw : raw;
        if (!KEY_PATTERN.matcher(normalized).matches()) {
            return null;
        }
        return NamespacedKey.fromString(normalized);
    }
}
