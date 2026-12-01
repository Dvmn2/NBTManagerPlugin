package net.dvmn2.nbtmanagerplugin;

import net.dvmn2.nbtmanagerplugin.api.PlayerItemEditEvent;
import net.dvmn2.nbtmanagerplugin.editor.ItemPatchApplier;
import net.dvmn2.nbtmanagerplugin.editor.ItemSnapshotFactory;
import net.dvmn2.nbtmanagerplugin.editor.RichText;
import net.dvmn2.nbtmanagerplugin.model.EditResult;
import net.dvmn2.nbtmanagerplugin.model.ItemData;
import net.dvmn2.nbtmanagerplugin.model.ItemPatch;
import net.dvmn2.nbtmanagerplugin.model.PreviewRequest;
import net.dvmn2.nbtmanagerplugin.model.Tab;
import net.dvmn2.nbtmanagerplugin.network.Channels;
import net.dvmn2.nbtmanagerplugin.network.Packets;
import net.dvmn2.nbtmanagerplugin.util.ItemFingerprint;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.messaging.Messenger;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Runs the editor protocol: announces the editor, opens items, validates and stores edits and renders
 * text previews.
 *
 * <p>Main server thread only. The channel listener hops to the main thread before calling in.
 */
public final class ItemEditManager {

    private static final int FIRST_SLOT = 0;
    private static final long PREVIEW_MIN_INTERVAL_NANOS = 50_000_000L;
    private static final String DETAIL_TOO_LARGE = "the item data is too large for the editor";

    private final NBTManagerPlugin plugin;
    private final Supplier<NBTManagerSettings> settings;
    private final Map<UUID, Long> lastPreviewNanos = new HashMap<>();

    public ItemEditManager(NBTManagerPlugin plugin, Supplier<NBTManagerSettings> settings) {
        this.plugin = plugin;
        this.settings = settings;
    }

    /** Resets the runtime state; called once when the plugin enables. */
    public void start() {
        lastPreviewNanos.clear();
    }

    /** Drops all per-player state. */
    public void shutdown() {
        lastPreviewNanos.clear();
    }

    /** Re-announces the editor to every client with the mod, because limits and permissions may have changed. */
    public void onSettingsReloaded() {
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            sendHello(player);
        }
    }

    /** Forgets the per-player state of a player who left. */
    public void onQuit(UUID playerId) {
        lastPreviewNanos.remove(playerId);
    }

    // ---------- Protocol entry points ----------

    /** Tells a client with the mod which tabs it may use and the current limits. */
    public void sendHello(Player player) {
        NBTManagerSettings current = settings.get();
        send(player, Channels.HELLO, Packets.hello(effectiveTabMask(player), current.maxTextLength(),
                current.maxLoreLines(), current.maxEnchantmentLevel()));
    }

    /** Handles a request to open the editor on an inventory slot. */
    public void handleOpen(Player player, int slot) {
        int mask = effectiveTabMask(player);
        if (mask == 0) {
            respond(player, EditResult.NO_PERMISSION, "", slot);
            return;
        }
        if (!isCreative(player)) {
            respond(player, EditResult.NOT_CREATIVE, "", slot);
            return;
        }
        EditResult slotCheck = checkSlot(slot);
        if (slotCheck != EditResult.SUCCESS) {
            respond(player, slotCheck, "", slot);
            return;
        }
        ItemStack item = player.getInventory().getItem(slot);
        if (item == null || item.getType().isAir()) {
            respond(player, EditResult.EMPTY_ITEM, "", slot);
            return;
        }

        ItemData data = ItemSnapshotFactory.create(item, settings.get());
        byte[] message = Packets.item(slot, ItemFingerprint.of(item), mask,
                item.getType().getKey().asString(), ItemSnapshotFactory.allFlagNames(), data);
        if (message == null || !send(player, Channels.ITEM, message)) {
            respond(player, EditResult.INVALID_DATA, DETAIL_TOO_LARGE, slot);
        }
    }

    /** Handles a save request: validates it, fires the event and stores the edited item. */
    public void handleSave(Player player, ItemPatch patch) {
        int slot = patch.slot();
        int allowed = effectiveTabMask(player);
        if (allowed == 0 || (patch.sectionMask() & ~allowed) != 0) {
            respond(player, EditResult.NO_PERMISSION, "", slot);
            return;
        }
        if (!isCreative(player)) {
            respond(player, EditResult.NOT_CREATIVE, "", slot);
            return;
        }
        EditResult slotCheck = checkSlot(slot);
        if (slotCheck != EditResult.SUCCESS) {
            respond(player, slotCheck, "", slot);
            return;
        }
        ItemStack item = player.getInventory().getItem(slot);
        if (item == null || item.getType().isAir()) {
            respond(player, EditResult.EMPTY_ITEM, "", slot);
            return;
        }
        if (ItemFingerprint.of(item) != patch.fingerprint()) {
            respond(player, EditResult.STALE, "", slot);
            return;
        }
        if (patch.sectionMask() == 0) {
            respond(player, EditResult.INVALID_DATA, "the edit contains no changes", slot);
            return;
        }

        ItemStack edited = item.clone();
        ItemPatchApplier.Outcome outcome = ItemPatchApplier.apply(edited, patch, settings.get());
        if (outcome.result() != EditResult.SUCCESS) {
            respond(player, outcome.result(), outcome.detail(), slot);
            return;
        }

        PlayerItemEditEvent event = new PlayerItemEditEvent(player, slot, item, edited);
        plugin.getServer().getPluginManager().callEvent(event);
        if (event.isCancelled()) {
            respond(player, EditResult.CANCELLED, "", slot);
            return;
        }

        player.getInventory().setItem(slot, edited);
        if (settings.get().logEdits()) {
            plugin.getLogger().info(player.getName() + " edited " + item.getType().getKey().asString()
                    + " in slot " + slot + " (sections " + patch.sectionMask() + ")");
        }
        respond(player, EditResult.SUCCESS, "", slot);
    }

    /** Renders editor texts the way they will be stored and sends them back as component JSON. */
    public void handlePreview(Player player, PreviewRequest request) {
        if (!player.hasPermission(Permissions.USE) || isThrottled(player.getUniqueId())) {
            return;
        }
        NBTManagerSettings current = settings.get();
        List<String> rendered = new ArrayList<>(request.entries().size());
        for (PreviewRequest.Entry entry : request.entries()) {
            RichText.Kind kind = RichText.Kind.fromId(entry.kind());
            if (kind == RichText.Kind.LORE_BLOCK) {
                rendered.add(renderLoreBlock(entry.text(), current));
                continue;
            }
            if (kind == null || entry.text().length() > current.maxTextLength()) {
                rendered.add("");
                continue;
            }
            rendered.add(GsonComponentSerializer.gson()
                    .serialize(RichText.parse(entry.text(), kind, current.stripDefaultItalic())));
        }
        byte[] message = Packets.previewReply(request.requestId(), rendered);
        if (message != null) {
            send(player, Channels.PREVIEW_REPLY, message);
        }
    }

    // ---------- Internals ----------

    /**
     * Renders a whole lore (editor lines separated by {@code '\n'}) as a JSON array with one component per stored
     * lore line, or an empty string when the text exceeds the limits.
     */
    private static String renderLoreBlock(String text, NBTManagerSettings current) {
        int maxChars = Math.min(Channels.MAX_PREVIEW_TEXT_CHARS,
                current.maxLoreLines() * (current.maxTextLength() + 1));
        List<String> lines = List.of(text.split("\n", -1));
        if (text.length() > maxChars || lines.size() > current.maxLoreLines()) {
            return "";
        }
        StringJoiner json = new StringJoiner(",", "[", "]");
        for (Component line : RichText.parseLore(lines, current.stripDefaultItalic())) {
            json.add(GsonComponentSerializer.gson().serialize(line));
        }
        return json.toString();
    }

    private int effectiveTabMask(Player player) {
        if (!player.hasPermission(Permissions.USE)) {
            return 0;
        }
        int mask = 0;
        for (Tab tab : Tab.values()) {
            if (player.hasPermission(tab.getPermission())) {
                mask |= tab.getMask();
            }
        }
        return mask;
    }

    /** Editing is limited to creative mode; checked again on save, because the mode can change meanwhile. */
    private static boolean isCreative(Player player) {
        return player.getGameMode() == GameMode.CREATIVE;
    }

    private EditResult checkSlot(int slot) {
        return slot < FIRST_SLOT || slot > Channels.MAX_SLOT ? EditResult.INVALID_SLOT : EditResult.SUCCESS;
    }

    private boolean isThrottled(UUID playerId) {
        long now = System.nanoTime();
        Long last = lastPreviewNanos.get(playerId);
        if (last != null && now - last < PREVIEW_MIN_INTERVAL_NANOS) {
            return true;
        }
        lastPreviewNanos.put(playerId, now);
        return false;
    }

    /** Tells the player the outcome by chat message and, when the mod is present, by result message. */
    private void respond(Player player, EditResult result, String detail, int slot) {
        player.sendMessage(Lang.get(messageKey(result), player,
                Placeholder.unparsed("slot", String.valueOf(slot)),
                Placeholder.unparsed("detail", detail)));
        send(player, Channels.RESULT, Packets.result(result, detail));
    }

    private static Lang.Key messageKey(EditResult result) {
        return switch (result) {
            case SUCCESS -> Lang.Key.EDIT_SUCCESS;
            case NO_PERMISSION -> Lang.Key.EDIT_NO_PERMISSION;
            case STALE -> Lang.Key.EDIT_STALE;
            case INVALID_SLOT -> Lang.Key.EDIT_INVALID_SLOT;
            case EMPTY_ITEM -> Lang.Key.EDIT_EMPTY_ITEM;
            case INVALID_DATA -> Lang.Key.EDIT_INVALID_DATA;
            case CANCELLED -> Lang.Key.EDIT_CANCELLED;
            case NOT_CREATIVE -> Lang.Key.EDIT_NOT_CREATIVE;
        };
    }

    private boolean hasMod(Player player) {
        return player.getListeningPluginChannels().contains(Channels.HELLO);
    }

    /** Sends a message to a player with the mod; returns false if it was not sent. */
    private boolean send(Player player, String channel, @Nullable byte[] message) {
        if (message == null || message.length > Messenger.MAX_MESSAGE_SIZE || !hasMod(player)) {
            return false;
        }
        player.sendPluginMessage(plugin, channel, message);
        return true;
    }
}
