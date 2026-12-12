package net.dvmn2.nbtmanagerplugin;

import net.dvmn2.nbtmanagerplugin.api.PlayerItemEditEvent;
import net.dvmn2.nbtmanagerplugin.editor.ItemPatchApplier;
import net.dvmn2.nbtmanagerplugin.editor.ItemSnapshotFactory;
import net.dvmn2.nbtmanagerplugin.editor.RichText;
import net.dvmn2.nbtmanagerplugin.model.EditProblem;
import net.dvmn2.nbtmanagerplugin.model.EditResult;
import net.dvmn2.nbtmanagerplugin.model.ItemData;
import net.dvmn2.nbtmanagerplugin.model.ItemPatch;
import net.dvmn2.nbtmanagerplugin.model.PreviewRequest;
import net.dvmn2.nbtmanagerplugin.model.Problem;
import net.dvmn2.nbtmanagerplugin.model.SlotFingerprint;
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

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.logging.Level;

/**
 * Runs the editor protocol: announces the editor, opens items, validates and stores edits and renders
 * text previews.
 *
 * <p>Main server thread only. The channel listener hops to the main thread before calling in.
 */
public final class ItemEditManager {

    private static final int FIRST_SLOT = 0;
    private static final long PREVIEW_MIN_INTERVAL_NANOS = 50_000_000L;
    private static final String LINE_FEED = "\n";

    private final NBTManagerPlugin plugin;
    private final Supplier<NBTManagerSettings> settings;
    private final Map<UUID, Long> lastPreviewNanos = new HashMap<>();
    /** Main thread only. */
    private boolean snapshotFailureLogged;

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

    /**
     * Reads the item for the editor. A failure is answered to the player, because the mod waits for an answer and
     * would otherwise block further requests until its timeout; it is logged only the first time.
     *
     * @return the data, or null if the item could not be read and the player was told so
     */
    private @Nullable ItemData readItem(Player player, ItemStack item, int slot) {
        try {
            return ItemSnapshotFactory.create(item, settings.get());
        } catch (RuntimeException ex) {
            // The item holds data from other plugins or datapacks that the snapshot code does not foresee.
            if (!snapshotFailureLogged) {
                snapshotFailureLogged = true;
                plugin.getLogger().log(Level.WARNING, "Could not read the " + item.getType().getKey()
                        + " in slot " + slot + " of " + player.getName() + " for the editor; further failures are not "
                        + "logged", ex);
            }
            respond(player, EditResult.INVALID_DATA, Problem.of(EditProblem.ITEM_UNREADABLE), slot);
            return null;
        }
    }

    /** Handles a request to open the editor on an inventory slot. */
    public void handleOpen(Player player, int slot) {
        EditResult gate = checkGate(player, slot, 0);
        if (gate != EditResult.SUCCESS) {
            respond(player, gate, null, slot);
            return;
        }
        ItemStack item = player.getInventory().getItem(slot);
        ItemData data = readItem(player, item, slot);
        if (data == null) {
            return;
        }
        byte[] message = Packets.item(slot, ItemFingerprint.of(item), effectiveTabMask(player),
                item.getType().getKey().asString(), ItemSnapshotFactory.allFlagNames(),
                slotFingerprints(player, slot), data);
        if (message == null || !send(player, Channels.ITEM, message)) {
            respond(player, EditResult.INVALID_DATA, Problem.of(EditProblem.TOO_LARGE), slot);
        }
    }

    /**
     * Fingerprints the other inventory slots so that the editor can name an item as the use remainder. Only players
     * who may edit the Food tab get them; fingerprinting every slot is wasted work for the others.
     */
    private List<SlotFingerprint> slotFingerprints(Player player, int openedSlot) {
        if (!Tab.FOOD.isIn(effectiveTabMask(player))) {
            return List.of();
        }
        List<SlotFingerprint> fingerprints = new ArrayList<>();
        for (int slot = FIRST_SLOT; slot <= Channels.MAX_SLOT; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (slot != openedSlot && stack != null && !stack.getType().isAir()) {
                fingerprints.add(new SlotFingerprint(slot, ItemFingerprint.of(stack)));
            }
        }
        return fingerprints;
    }

    /** Handles a save request: validates it, fires the event and stores the edited item. */
    public void handleSave(Player player, ItemPatch patch) {
        int slot = patch.slot();
        EditResult gate = checkGate(player, slot, patch.sectionMask());
        if (gate != EditResult.SUCCESS) {
            respond(player, gate, null, slot);
            return;
        }
        ItemStack item = player.getInventory().getItem(slot);
        if (ItemFingerprint.of(item) != patch.fingerprint()) {
            respond(player, EditResult.STALE, null, slot);
            return;
        }
        if (patch.sectionMask() == 0) {
            respond(player, EditResult.INVALID_DATA, Problem.of(EditProblem.NO_CHANGES), slot);
            return;
        }

        ItemStack edited = item.clone();
        ItemPatchApplier.Outcome outcome = applyGuarded(player, edited, patch);
        if (outcome.result() != EditResult.SUCCESS) {
            respond(player, outcome.result(), outcome.problem(), slot);
            return;
        }

        PlayerItemEditEvent event = new PlayerItemEditEvent(player, slot, item, edited);
        plugin.getServer().getPluginManager().callEvent(event);
        if (event.isCancelled()) {
            respond(player, EditResult.CANCELLED, null, slot);
            return;
        }

        player.getInventory().setItem(slot, edited);
        if (settings.get().logEdits()) {
            plugin.getLogger().info(player.getName() + " edited " + item.getType().getKey().asString()
                    + " in slot " + slot + " (sections " + patch.sectionMask() + ")");
        }
        respond(player, EditResult.SUCCESS, null, slot);
    }

    /** Renders editor texts the way they will be stored and sends them back as component JSON. */
    public void handlePreview(Player player, PreviewRequest request) {
        if (!player.hasPermission(Permissions.USE) || isThrottled(player.getUniqueId())) {
            return;
        }
        NBTManagerSettings current = settings.get();
        List<String> rendered = new ArrayList<>(request.entries().size());
        for (PreviewRequest.Entry entry : request.entries()) {
            rendered.add(renderGuarded(player, entry, current));
        }
        byte[] message = Packets.previewReply(request.requestId(), fitReply(rendered));
        if (message != null) {
            send(player, Channels.PREVIEW_REPLY, message);
        }
    }

    // ---------- Internals ----------

    /**
     * Renders one preview text; a text that cannot be rendered (too long, unknown kind, markup too complex) comes
     * back as an empty string, which the client shows as the plain text.
     */
    private String renderGuarded(Player player, PreviewRequest.Entry entry, NBTManagerSettings current) {
        RichText.Kind kind = RichText.Kind.fromId(entry.kind());
        if (kind == null) {
            return "";
        }
        try {
            if (kind == RichText.Kind.LORE_BLOCK) {
                return renderLoreBlock(entry.text(), current);
            }
            if (entry.text().length() > current.maxTextLength()) {
                return "";
            }
            return GsonComponentSerializer.gson()
                    .serialize(RichText.parse(entry.text(), kind, current.stripDefaultItalic()));
        } catch (RuntimeException | StackOverflowError ex) {
            // The text is a player's input. A StackOverflowError from deeply nested tags is expected here and
            // must not escape into the scheduler; the preview is cosmetic, so the plain text is shown instead.
            logRejectedText(player, ex);
            return "";
        }
    }

    /**
     * Renders a whole lore (editor lines separated by {@code '\n'}) as a JSON array with one component per stored
     * lore line, or an empty string when the text exceeds the limits that saving enforces.
     */
    private static String renderLoreBlock(String text, NBTManagerSettings current) {
        int maxChars = Math.min(Channels.MAX_PREVIEW_TEXT_CHARS,
                current.maxLoreLines() * (current.maxTextLength() + LINE_FEED.length()));
        List<String> lines = List.of(text.split(LINE_FEED, -1));
        if (text.length() > maxChars || lines.size() > current.maxLoreLines()) {
            return "";
        }
        for (String line : lines) {
            if (line.length() > current.maxTextLength()) {
                return "";
            }
        }
        StringJoiner json = new StringJoiner(",", "[", "]");
        for (Component line : RichText.parseLore(lines, current.stripDefaultItalic())) {
            json.add(GsonComponentSerializer.gson().serialize(line));
        }
        return json.toString();
    }

    /**
     * Blanks the texts that do not fit into one reply, so that the other texts still arrive; the client shows a
     * blanked text as plain text.
     */
    private static List<String> fitReply(List<String> rendered) {
        List<String> fitted = new ArrayList<>(rendered.size());
        int used = 0;
        for (String json : rendered) {
            int size = json.getBytes(StandardCharsets.UTF_8).length + Integer.BYTES;
            if (size > Channels.MAX_JSON_BYTES || used + size > Channels.MAX_PREVIEW_REPLY_BYTES) {
                fitted.add("");
                continue;
            }
            used += size;
            fitted.add(json);
        }
        return fitted;
    }

    /** Applies a patch; markup that breaks the parser is reported as a rejected text instead of an exception. */
    private ItemPatchApplier.Outcome applyGuarded(Player player, ItemStack edited, ItemPatch patch) {
        try {
            return ItemPatchApplier.apply(edited, patch, settings.get(), player.getInventory());
        } catch (RuntimeException | StackOverflowError ex) {
            // See renderGuarded: the patch holds a player's text.
            logRejectedText(player, ex);
            return new ItemPatchApplier.Outcome(EditResult.INVALID_DATA, Problem.of(EditProblem.TEXT_REJECTED));
        }
    }

    private void logRejectedText(Player player, Throwable failure) {
        plugin.getLogger().log(Level.FINE, "Rejected the text of " + player.getName() + ": " + failure);
    }

    /**
     * Checks what every request needs: the permission for the requested sections, creative mode, a valid slot and
     * an item in it.
     *
     * @param requested the {@link Tab} bits the request touches; 0 for a request that only reads
     * @return {@link EditResult#SUCCESS} when the request may go on, otherwise the reason it may not
     */
    private EditResult checkGate(Player player, int slot, int requested) {
        int allowed = effectiveTabMask(player);
        if (allowed == 0 || (requested & ~allowed) != 0) {
            return EditResult.NO_PERMISSION;
        }
        if (!isCreative(player)) {
            return EditResult.NOT_CREATIVE;
        }
        if (slot < FIRST_SLOT || slot > Channels.MAX_SLOT) {
            return EditResult.INVALID_SLOT;
        }
        ItemStack item = player.getInventory().getItem(slot);
        return item == null || item.getType().isAir() ? EditResult.EMPTY_ITEM : EditResult.SUCCESS;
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
    private void respond(Player player, EditResult result, @Nullable Problem problem, int slot) {
        Component detail = problem == null ? Component.empty() : Lang.problem(problem, player);
        player.sendMessage(Lang.get(messageKey(result), player,
                Placeholder.unparsed("slot", String.valueOf(slot)),
                Placeholder.component("detail", detail)));
        send(player, Channels.RESULT, Packets.result(result, problem));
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
