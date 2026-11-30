package net.dvmn2.nbtmanagerplugin.network;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Minecraft-compatible primitive encoding: big-endian, VarInt/VarLong, length-prefixed UTF-8. */
public final class Wire {

    private static final int SEGMENT_MASK = 0x7F;
    private static final int CONTINUE_BIT = 0x80;
    private static final int SEGMENT_BITS = 7;
    private static final int VARINT_MAX_SHIFT = 35;
    private static final int VARLONG_MAX_SHIFT = 70;

    private Wire() {
    }

    public static void writeVarInt(DataOutput out, int value) throws IOException {
        int rest = value;
        while ((rest & ~SEGMENT_MASK) != 0) {
            out.writeByte((rest & SEGMENT_MASK) | CONTINUE_BIT);
            rest >>>= SEGMENT_BITS;
        }
        out.writeByte(rest);
    }

    public static void writeVarLong(DataOutput out, long value) throws IOException {
        long rest = value;
        while ((rest & ~((long) SEGMENT_MASK)) != 0) {
            out.writeByte((int) ((rest & SEGMENT_MASK) | CONTINUE_BIT));
            rest >>>= SEGMENT_BITS;
        }
        out.writeByte((int) rest);
    }

    /** Writes a string; throws if its UTF-8 form is longer than {@code maxBytes}. */
    public static void writeString(DataOutput out, String value, int maxBytes) throws IOException {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > maxBytes) {
            throw new IOException("String longer than " + maxBytes + " bytes");
        }
        writeVarInt(out, bytes.length);
        out.write(bytes);
    }

    public static int readVarInt(DataInput in) throws IOException {
        int value = 0;
        int shift = 0;
        while (true) {
            byte read = in.readByte();
            value |= (read & SEGMENT_MASK) << shift;
            if ((read & CONTINUE_BIT) == 0) {
                return value;
            }
            shift += SEGMENT_BITS;
            if (shift >= VARINT_MAX_SHIFT) {
                throw new IOException("VarInt is too long");
            }
        }
    }

    public static long readVarLong(DataInput in) throws IOException {
        long value = 0;
        int shift = 0;
        while (true) {
            byte read = in.readByte();
            value |= (long) (read & SEGMENT_MASK) << shift;
            if ((read & CONTINUE_BIT) == 0) {
                return value;
            }
            shift += SEGMENT_BITS;
            if (shift >= VARLONG_MAX_SHIFT) {
                throw new IOException("VarLong is too long");
            }
        }
    }

    /** Reads a string; throws if the declared length exceeds {@code maxBytes}. */
    public static String readString(DataInput in, int maxBytes) throws IOException {
        int length = readVarInt(in);
        if (length < 0 || length > maxBytes) {
            throw new IOException("String length out of range: " + length);
        }
        byte[] bytes = new byte[length];
        in.readFully(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
