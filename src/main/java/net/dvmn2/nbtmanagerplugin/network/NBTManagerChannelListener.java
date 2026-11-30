package net.dvmn2.nbtmanagerplugin.network;

import net.dvmn2.nbtmanagerplugin.ItemEditManager;
import net.dvmn2.nbtmanagerplugin.NBTManagerPlugin;
import net.dvmn2.nbtmanagerplugin.model.ItemPatch;
import net.dvmn2.nbtmanagerplugin.model.PreviewRequest;
import org.bukkit.entity.Player;
import org.bukkit.plugin.messaging.Messenger;
import org.bukkit.plugin.messaging.PluginMessageListener;

import java.util.List;

/**
 * Owns the plugin message channels: registers them, decodes incoming messages and hands them to the
 * {@link ItemEditManager} on the main thread.
 *
 * <p>The receive callback may run on a non-main thread; decoding is pure, and the manager call is
 * always moved to the main thread.
 */
public final class NBTManagerChannelListener implements PluginMessageListener {

    private static final List<String> OUTGOING = List.of(
            Channels.HELLO, Channels.ITEM, Channels.RESULT, Channels.PREVIEW_REPLY);
    private static final List<String> INCOMING = List.of(
            Channels.OPEN, Channels.SAVE, Channels.PREVIEW_REQUEST);

    private final NBTManagerPlugin plugin;
    private final ItemEditManager manager;

    public NBTManagerChannelListener(NBTManagerPlugin plugin, ItemEditManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    /** Registers the S2C channels as outgoing and the C2S channels as incoming. */
    public void register() {
        Messenger messenger = plugin.getServer().getMessenger();
        for (String channel : OUTGOING) {
            messenger.registerOutgoingPluginChannel(plugin, channel);
        }
        for (String channel : INCOMING) {
            messenger.registerIncomingPluginChannel(plugin, channel, this);
        }
    }

    /** Unregisters every channel of the plugin. */
    public void unregister() {
        Messenger messenger = plugin.getServer().getMessenger();
        messenger.unregisterOutgoingPluginChannel(plugin);
        messenger.unregisterIncomingPluginChannel(plugin);
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        switch (channel) {
            case Channels.OPEN -> onOpen(player, message);
            case Channels.SAVE -> onSave(player, message);
            case Channels.PREVIEW_REQUEST -> onPreview(player, message);
            default -> plugin.getLogger().fine("Ignored a message on unexpected channel " + channel);
        }
    }

    private void onOpen(Player player, byte[] message) {
        int slot = Packets.readOpen(message);
        if (slot == Packets.NO_SLOT) {
            logIgnored(Channels.OPEN, player);
            return;
        }
        runOnMainThread(() -> manager.handleOpen(player, slot));
    }

    private void onSave(Player player, byte[] message) {
        ItemPatch patch = Packets.readSave(message);
        if (patch == null) {
            logIgnored(Channels.SAVE, player);
            return;
        }
        runOnMainThread(() -> manager.handleSave(player, patch));
    }

    private void onPreview(Player player, byte[] message) {
        PreviewRequest request = Packets.readPreview(message);
        if (request == null) {
            logIgnored(Channels.PREVIEW_REQUEST, player);
            return;
        }
        runOnMainThread(() -> manager.handlePreview(player, request));
    }

    private void logIgnored(String channel, Player player) {
        plugin.getLogger().fine("Ignored a malformed or foreign-version " + channel + " message from "
                + player.getName());
    }

    private void runOnMainThread(Runnable task) {
        if (plugin.getServer().isPrimaryThread()) {
            task.run();
        } else {
            plugin.getServer().getScheduler().runTask(plugin, task);
        }
    }
}
