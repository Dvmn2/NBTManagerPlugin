package net.dvmn2.nbtmanagerplugin.api;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;

/**
 * Called on the main thread before an administrator's edit from the NBTManager editor is stored.
 *
 * <p>Cancelling the event discards the edit; the item stays unchanged. The item copies returned by
 * this event are snapshots: changing them has no effect.
 */
public final class PlayerItemEditEvent extends PlayerEvent implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final int slot;
    private final ItemStack before;
    private final ItemStack after;
    private boolean cancelled;

    /**
     * Creates the event.
     *
     * @param player the editing player
     * @param slot   player inventory slot (Bukkit index) of the item
     * @param before copy of the item before the edit
     * @param after  copy of the item as it will be stored
     */
    public PlayerItemEditEvent(Player player, int slot, ItemStack before, ItemStack after) {
        super(player);
        this.slot = slot;
        this.before = before.clone();
        this.after = after.clone();
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    /** Returns the Bukkit slot index of the edited item in the player's inventory. */
    public int getSlot() {
        return slot;
    }

    /** Returns a copy of the item before the edit. */
    public ItemStack getBefore() {
        return before.clone();
    }

    /** Returns a copy of the item as it will be stored. */
    public ItemStack getAfter() {
        return after.clone();
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancel) {
        cancelled = cancel;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }
}
