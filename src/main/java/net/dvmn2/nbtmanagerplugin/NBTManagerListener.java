package net.dvmn2.nbtmanagerplugin;

import net.dvmn2.nbtmanagerplugin.network.Channels;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;

/** Bukkit event handlers: announces the editor to clients with the mod and cleans up on quit. */
public final class NBTManagerListener implements Listener {

    private final ItemEditManager manager;

    public NBTManagerListener(ItemEditManager manager) {
        this.manager = manager;
    }

    @EventHandler
    public void onRegisterChannel(PlayerRegisterChannelEvent event) {
        if (Channels.HELLO.equals(event.getChannel())) {
            manager.sendHello(event.getPlayer());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        manager.onQuit(event.getPlayer().getUniqueId());
    }
}
