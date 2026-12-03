# NBTManagerPlugin

Paper plugin that validates and stores item edits made in the NBTManager editor. Type: Paper plugin. Companion client mod: `NBTManager`.

## Requirements
- Minecraft 1.21.11, Paper, Java 21
- Companion mod `NBTManager` 2.1.0 (required for any editing; the plugin does nothing for players without it)

## Build and run
```bash
./gradlew build      # build/libs/NBTManagerPlugin-<version>.jar
./gradlew runServer  # Paper 1.21.11 test server
```
The Gradle wrapper is not committed; create it once with `gradle wrapper`.

## Architecture
```text
net.dvmn2.nbtmanagerplugin
├── NBTManagerPlugin          composition root
├── Lang                      localisation (MiniMessage, RU and EN)
├── Permissions               permission constants
├── NBTManagerSettings        config snapshot
├── ItemEditManager           protocol logic and per-player state
├── NBTManagerListener        Bukkit events
├── api/                      PlayerItemEditEvent
├── command/                  /nbtmanager tree
├── editor/                   RichText, LoreSerializer, GradientFolder, ItemSnapshotFactory, ItemPatchApplier
├── model/                    ItemData, ItemPatch, enums shared with the wire format
├── network/                  Channels, Wire, Packets, NBTManagerChannelListener
└── util/                     KeyParser, ItemFingerprint
```

| Class | Responsibility |
|---|---|
| `NBTManagerPlugin` | wiring, enable/disable order, `reloadAll()` |
| `ItemEditManager` | announces the editor, opens items, validates and stores edits, renders previews; main thread only |
| `ItemSnapshotFactory` | reads an item into `ItemData` through `ItemMeta` |
| `ItemPatchApplier` | validates a patch and applies it to a copy of the item |
| `RichText` | MiniMessage to component and back, default-italic handling |
| `GradientFolder` | Recognises per-character colors that form a gradient, so they can be written as one tag |
| `NBTManagerChannelListener` | registers channels, decodes messages, moves work to the main thread |
| `Packets` / `Wire` | message encoding and decoding |

Threading: plugin message callbacks may arrive on any thread. Decoding is pure; the call into `ItemEditManager` always runs on the main thread. No disk I/O.

Lifecycle: `onEnable` saves the default config, builds settings and language, creates the manager, registers channels, listener and command. `onDisable` unregisters channels and clears the manager.

Flow: the mod registers its S2C channels, which triggers `PlayerRegisterChannelEvent`; the plugin answers with `hello`. A click in the mod sends `open`; the plugin replies with `item` (snapshot plus fingerprint). `save` carries only the changed sections and the fingerprint; the plugin re-checks permissions, slot, fingerprint, validates every value, fires `PlayerItemEditEvent`, stores the item and replies with `result`.

## Public API
The plugin registers no service. It fires one event.

| Event | Cancellable | Description |
|---|---|---|
| `PlayerItemEditEvent` | yes | Fired on the main thread before a validated edit is stored. Provides the player, the Bukkit slot and copies of the item before and after. Cancelling discards the edit. |

```java
@EventHandler
public void onEdit(PlayerItemEditEvent event) {
    if (event.getAfter().getType() == Material.BEDROCK) {
        event.setCancelled(true);
    }
}
```

## Protocol
Current protocol version: 4. The format of every message is documented in the Javadoc of `Packets`.

| Channel | Direction | Protocol | Purpose |
|---|---|---|---|
| `dvmn2:nbtm_hello` | S2C | 4 | permitted tabs and limits (visual only) |
| `dvmn2:nbtm_open` | C2S | 4 | open the editor on a slot |
| `dvmn2:nbtm_item` | S2C | 4 | full item snapshot |
| `dvmn2:nbtm_save` | C2S | 4 | edited sections |
| `dvmn2:nbtm_result` | S2C | 4 | outcome of open or save |
| `dvmn2:nbtm_preview_req` | C2S | 4 | request to render editor text |
| `dvmn2:nbtm_preview_res` | S2C | 4 | rendered text as component JSON |

A message with another protocol number is ignored (`fine` log on the server). Any format change bumps `Channels.PROTOCOL` here and `NBTManagerProtocol.PROTOCOL` in the mod.

## Data and files
`config.yml` only; the plugin stores no data. Per-player runtime state (preview throttle) is removed on quit.

## Conventions and constraints
- Paper API only. Editing goes through `ItemMeta`; raw component or SNBT editing is impossible without NMS. Persistent data is edited through `PersistentDataContainer` for the types string, int, long, double, float, short and byte. Entries of other types are neither shown nor touched.
- A save patch only ever removes persistent data keys the client names explicitly, so entries the editor could not show survive an edit.
- The fingerprint is the first 64 bits of the SHA-256 of `ItemStack#serializeAsBytes()`. Any change to the item in the slot makes a later save fail with `STALE`.
- Editing is limited to players in creative mode (checked on open and again on save, answer `NOT_CREATIVE`) and to the player's own inventory (slots 0-40). Container windows are not supported because Paper exposes no window id to verify them.
- Items whose text, lore or entry counts exceed the protocol limits (`Channels.MAX_*`) cannot be opened in the editor.
- The custom name belongs to the Lore section of the wire format and is governed by `nbtmanager.edit.lore`; the General section holds the item name.
- Texts are MiniMessage. With `settings.strip-default-italic` the italic that vanilla adds is switched off for custom names and lore unless the text sets italic itself; the editor hides that implicit `<!italic>` when showing an item.
- Lore lines are joined with `<br>`, parsed once and split at the line breaks (`RichText.parseLore`), so a tag opened on one line stays active on the following lines; the stored lore is still one component per line. When an item is opened, `LoreSerializer` writes the lines back without repeating a style that the previous line leaves open (tags are written only where the style changes; a style that must stop becomes `<reset>` plus the tags still needed), so the editor text parses back to the same stored lines. `LoreSerializer` also folds a stretch of three or more single characters whose colors lie on a gradient (two colors, or more when the stops fall on whole characters) back into one `<gradient:#rrggbb:#rrggbb>…</gradient>` tag instead of one color tag per character, so a gradient survives saving and reopening; the colors are equal to within one step of a channel. The custom name and the item name are written the same way (`RichText.serialize`). Limits apply to each editor line and to the line count after the split. Preview kind 3 renders the whole lore the same way and is answered with a JSON array.
- Attribute modifiers set through the editor replace the item's default attributes, as in vanilla.
- A successful edit writes one `info` line when `settings.log-edits` is true. This is a deliberate exception to the "no per-player log noise" rule: edits are rare administrator actions.
- Permission checks are repeated on every request; the `hello` message is only a hint for the client.
- Network packages `network` and `editor` are not in the layout of STYLE.md section 3.1; they group the protocol and the item logic.

## License
All rights reserved.
