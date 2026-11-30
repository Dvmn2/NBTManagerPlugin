package net.dvmn2.nbtmanagerplugin;

import net.dvmn2.nbtmanagerplugin.network.Channels;
import org.bukkit.configuration.ConfigurationSection;

import java.util.logging.Logger;

/**
 * Immutable snapshot of {@code config.yml}.
 *
 * @param language                message language: {@code ru}, {@code en} or {@code auto}
 * @param maxTextLength           maximum length of one name or lore line, characters
 * @param maxLoreLines            maximum number of lore lines
 * @param maxEnchantmentLevel     highest enchantment level an editor may set
 * @param allowUnsafeEnchantments whether vanilla enchantment restrictions are bypassed
 * @param stripDefaultItalic      whether names and lore lose the default italic
 * @param logEdits                whether every saved edit is written to the server log
 */
public record NBTManagerSettings(
        String language,
        int maxTextLength,
        int maxLoreLines,
        int maxEnchantmentLevel,
        boolean allowUnsafeEnchantments,
        boolean stripDefaultItalic,
        boolean logEdits) {

    private static final String ROOT = "settings.";
    private static final int DEFAULT_MAX_TEXT_LENGTH = 256;
    private static final int MIN_TEXT_LENGTH = 16;
    private static final int DEFAULT_MAX_LORE_LINES = 50;
    private static final int DEFAULT_MAX_ENCHANTMENT_LEVEL = 255;

    /** Reads the snapshot; invalid values log a warning and fall back to the defaults. */
    public static NBTManagerSettings parse(ConfigurationSection config, Logger log) {
        return new NBTManagerSettings(
                config.getString(ROOT + "language", "auto"),
                readRange(config, log, "max-text-length",
                        DEFAULT_MAX_TEXT_LENGTH, MIN_TEXT_LENGTH, Channels.MAX_TEXT_CHARS),
                readRange(config, log, "max-lore-lines",
                        DEFAULT_MAX_LORE_LINES, 1, Channels.MAX_LORE_LINES),
                readRange(config, log, "max-enchantment-level",
                        DEFAULT_MAX_ENCHANTMENT_LEVEL, 1, Channels.MAX_ENCHANT_LEVEL),
                config.getBoolean(ROOT + "allow-unsafe-enchantments", true),
                config.getBoolean(ROOT + "strip-default-italic", true),
                config.getBoolean(ROOT + "log-edits", true));
    }

    private static int readRange(ConfigurationSection config, Logger log, String key,
            int defaultValue, int min, int max) {
        int value = config.getInt(ROOT + key, defaultValue);
        if (value < min || value > max) {
            log.warning("settings." + key + " must be in " + min + ".." + max + ", got " + value
                    + "; using " + defaultValue);
            return defaultValue;
        }
        return value;
    }
}
