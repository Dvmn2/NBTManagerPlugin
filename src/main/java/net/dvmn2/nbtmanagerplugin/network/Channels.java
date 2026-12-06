package net.dvmn2.nbtmanagerplugin.network;

/**
 * Channel ids, protocol version and size limits shared with the client mod.
 *
 * <p>Every constant here has a twin in the mod's {@code NBTManagerProtocol}; change both together
 * and bump {@link #PROTOCOL}.
 */
public final class Channels {

    /** Protocol version; the first field of every message. */
    public static final int PROTOCOL = 5;

    /** S2C: editor availability and limits. */
    public static final String HELLO = "dvmn2:nbtm_hello";
    /** C2S: request to open the editor on a slot. */
    public static final String OPEN = "dvmn2:nbtm_open";
    /** S2C: full item snapshot. */
    public static final String ITEM = "dvmn2:nbtm_item";
    /** C2S: edited sections of an item. */
    public static final String SAVE = "dvmn2:nbtm_save";
    /** S2C: outcome of an open or save request. */
    public static final String RESULT = "dvmn2:nbtm_result";
    /** C2S: request to render editor text. */
    public static final String PREVIEW_REQUEST = "dvmn2:nbtm_preview_req";
    /** S2C: rendered editor text. */
    public static final String PREVIEW_REPLY = "dvmn2:nbtm_preview_res";

    /** Largest configurable text length, UTF-16 units. */
    public static final int MAX_TEXT_CHARS = 1024;
    /** Largest encoded text, bytes (worst case 4 bytes per code point). */
    public static final int MAX_TEXT_BYTES = 4 * MAX_TEXT_CHARS;
    /** Largest preview text, UTF-16 units; a whole lore block. */
    public static final int MAX_PREVIEW_TEXT_CHARS = 6000;
    /** Largest encoded preview text, bytes; stays below the 32767-byte client-to-server payload limit. */
    public static final int MAX_PREVIEW_TEXT_BYTES = 4 * MAX_PREVIEW_TEXT_CHARS;
    /** Largest encoded identifier, bytes. */
    public static final int MAX_ID_BYTES = 256;
    /** Largest encoded persistent data value, bytes. */
    public static final int MAX_VALUE_BYTES = 1024;
    /** Largest encoded value of a rejection reason, bytes (worst case 4 bytes per UTF-16 unit). */
    public static final int MAX_PROBLEM_ARG_BYTES = 4 * 64;
    /** Most values of a rejection reason. */
    public static final int MAX_PROBLEM_ARGS = 4;
    /** Largest preview reply the plugin sends, bytes; a margin below the plugin message limit. */
    public static final int MAX_PREVIEW_REPLY_BYTES = 31_000;
    /** Largest encoded component JSON of a preview line, bytes. */
    public static final int MAX_JSON_BYTES = 65536;
    /** Largest number of lore lines. */
    public static final int MAX_LORE_LINES = 128;
    /** Largest number of enchantment, attribute or data entries. */
    public static final int MAX_ENTRIES = 64;
    /** Largest number of item flags. */
    public static final int MAX_FLAGS = 32;
    /** Largest number of custom model data values per list. */
    public static final int MAX_MODEL_VALUES = 32;
    /** Largest number of texts in one preview request. */
    public static final int MAX_PREVIEW_ENTRIES = MAX_LORE_LINES + 2;
    /** Highest enchantment level the data components allow. */
    public static final int MAX_ENCHANT_LEVEL = 255;
    /** Highest player inventory slot index (off hand). */
    public static final int MAX_SLOT = 40;

    private Channels() {
    }
}
