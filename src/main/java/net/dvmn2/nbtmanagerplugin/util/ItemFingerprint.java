package net.dvmn2.nbtmanagerplugin.util;

import org.bukkit.inventory.ItemStack;

import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** Computes the fingerprint that detects an item changing while its editor is open. */
public final class ItemFingerprint {

    private static final String ALGORITHM = "SHA-256";

    private ItemFingerprint() {
    }

    /** Returns the first 64 bits of the SHA-256 of the item's serialized form. */
    public static long of(ItemStack item) {
        try {
            byte[] digest = MessageDigest.getInstance(ALGORITHM).digest(item.serializeAsBytes());
            return ByteBuffer.wrap(digest).getLong();
        } catch (NoSuchAlgorithmException ex) {
            // Every Java runtime is required to provide SHA-256.
            throw new IllegalStateException(ALGORITHM + " is not available", ex);
        }
    }
}
