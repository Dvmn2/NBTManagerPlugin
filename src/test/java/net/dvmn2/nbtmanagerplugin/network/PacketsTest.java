package net.dvmn2.nbtmanagerplugin.network;

import net.dvmn2.nbtmanagerplugin.model.EditProblem;
import net.dvmn2.nbtmanagerplugin.model.EditResult;
import net.dvmn2.nbtmanagerplugin.model.Problem;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PacketsTest {

    @Test
    void resultWithProblemIsEncodedAsDocumented() throws IOException {
        byte[] message = Packets.result(EditResult.INVALID_DATA,
                Problem.of(EditProblem.STACK_SIZE_RANGE, 1, 99));
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(message));
        assertEquals(Channels.PROTOCOL, Wire.readVarInt(in));
        assertEquals(EditResult.INVALID_DATA.getId(), Wire.readVarInt(in));
        assertEquals(EditProblem.STACK_SIZE_RANGE.getId(), Wire.readVarInt(in));
        assertEquals(2, Wire.readVarInt(in));
        assertEquals("1", Wire.readString(in, Channels.MAX_PROBLEM_ARG_BYTES));
        assertEquals("99", Wire.readString(in, Channels.MAX_PROBLEM_ARG_BYTES));
        assertEquals(0, in.available());
    }

    @Test
    void resultWithoutProblemHasNoDetails() throws IOException {
        byte[] message = Packets.result(EditResult.SUCCESS, null);
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(message));
        assertEquals(Channels.PROTOCOL, Wire.readVarInt(in));
        assertEquals(EditResult.SUCCESS.getId(), Wire.readVarInt(in));
        assertEquals(0, Wire.readVarInt(in));
        assertEquals(0, Wire.readVarInt(in));
        assertEquals(0, in.available());
    }

    @Test
    void varIntRoundTrips() throws IOException {
        for (int value : new int[] {0, 1, 127, 128, 300, 32767, 1_000_000, Integer.MAX_VALUE}) {
            java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
            Wire.writeVarInt(new java.io.DataOutputStream(bytes), value);
            assertEquals(value, Wire.readVarInt(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()))));
        }
    }
}
