package net.dvmn2.nbtmanagerplugin.network;

import net.dvmn2.nbtmanagerplugin.model.ComponentMode;
import net.dvmn2.nbtmanagerplugin.model.EffectEntry;
import org.jetbrains.annotations.Nullable;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Building blocks shared by the message and section codecs: bounded collections, optional values and the shared
 * {@link EffectEntry} format.
 *
 * <pre>
 * Effect = String type, VarInt duration, VarInt amplifier, Boolean ambient, Boolean particles, Boolean icon
 * </pre>
 */
final class WireIo {

    private WireIo() {
    }

    static void writeOptionalString(DataOutputStream out, @Nullable String value, int maxBytes)
            throws IOException {
        out.writeBoolean(value != null);
        if (value != null) {
            Wire.writeString(out, value, maxBytes);
        }
    }

    static @Nullable String readOptionalString(DataInputStream in, int maxBytes) throws IOException {
        return in.readBoolean() ? Wire.readString(in, maxBytes) : null;
    }

    static void writeStrings(DataOutputStream out, List<String> values, int maxCount, int maxBytes)
            throws IOException {
        writeCount(out, values.size(), maxCount);
        for (String value : values) {
            Wire.writeString(out, value, maxBytes);
        }
    }

    static List<String> readStrings(DataInputStream in, int maxCount, int maxBytes) throws IOException {
        int count = readCount(in, maxCount);
        List<String> values = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            values.add(Wire.readString(in, maxBytes));
        }
        return List.copyOf(values);
    }

    static void writeCount(DataOutputStream out, int count, int max) throws IOException {
        if (count > max) {
            throw new IOException("Collection larger than " + max);
        }
        Wire.writeVarInt(out, count);
    }

    static int readCount(DataInputStream in, int max) throws IOException {
        int count = Wire.readVarInt(in);
        if (count < 0 || count > max) {
            throw new IOException("Collection size out of range: " + count);
        }
        return count;
    }

    /** Writes a short identifier: a key, an enum name or a color name. */
    static void writeId(DataOutputStream out, String value) throws IOException {
        Wire.writeString(out, value, Channels.MAX_ID_BYTES);
    }

    static String readId(DataInputStream in) throws IOException {
        return Wire.readString(in, Channels.MAX_ID_BYTES);
    }

    static void writeMode(DataOutputStream out, ComponentMode mode) throws IOException {
        Wire.writeVarInt(out, mode.getId());
    }

    /** Reads a component mode; an unknown id is a malformed message, because a valid client never sends one. */
    static ComponentMode readMode(DataInputStream in) throws IOException {
        int id = Wire.readVarInt(in);
        ComponentMode mode = ComponentMode.fromId(id);
        if (mode == null) {
            throw new IOException("Unknown component mode " + id);
        }
        return mode;
    }

    static void writeEffects(DataOutputStream out, List<EffectEntry> effects) throws IOException {
        writeCount(out, effects.size(), Channels.MAX_EFFECTS);
        for (EffectEntry effect : effects) {
            writeEffect(out, effect);
        }
    }

    static List<EffectEntry> readEffects(DataInputStream in) throws IOException {
        int count = readCount(in, Channels.MAX_EFFECTS);
        List<EffectEntry> effects = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            effects.add(readEffect(in));
        }
        return List.copyOf(effects);
    }

    static void writeEffect(DataOutputStream out, EffectEntry effect) throws IOException {
        writeId(out, effect.type());
        Wire.writeVarInt(out, effect.duration());
        Wire.writeVarInt(out, effect.amplifier());
        out.writeBoolean(effect.ambient());
        out.writeBoolean(effect.particles());
        out.writeBoolean(effect.icon());
    }

    static EffectEntry readEffect(DataInputStream in) throws IOException {
        String type = readId(in);
        int duration = Wire.readVarInt(in);
        int amplifier = Wire.readVarInt(in);
        boolean ambient = in.readBoolean();
        boolean particles = in.readBoolean();
        boolean icon = in.readBoolean();
        return new EffectEntry(type, duration, amplifier, ambient, particles, icon);
    }
}
