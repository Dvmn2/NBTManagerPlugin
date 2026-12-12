# NBTManagerPlugin

Paper plugin that validates and stores item edits made in the NBTManager editor. Type: Paper plugin. Companion client mod: `NBTManager`.

## Requirements
- Minecraft 1.21.11, Paper, Java 21
- Companion mod `NBTManager` 3.1.0 (required for any editing; the plugin does nothing for players without it)

## Build and run
```bash
./gradlew build      # build/libs/NBTManagerPlugin-<version>.jar
./gradlew test       # unit tests (JUnit 5): tag nesting, lore round trip, tag restriction, packets, messages
./gradlew runServer  # Paper 1.21.11 test server
```
The Gradle wrapper is not committed; create it once with `gradle wrapper`. The tests need no server. JUnit is a test-only dependency and is not shipped.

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
├── editor/                   RichText, TagNesting, LoreSerializer, GradientFolder, ItemSnapshotFactory, ItemPatchApplier
├── model/                    ItemData, ItemPatch, EditProblem, Problem, enums shared with the wire format
├── network/                  Channels, Wire, Packets, NBTManagerChannelListener
└── util/                     KeyParser, ItemFingerprint
```

| Class | Responsibility |
|---|---|
| `NBTManagerPlugin` | wiring, enable/disable order, `reloadAll()` |
| `ItemEditManager` | announces the editor, opens items, validates and stores edits, renders previews; main thread only |
| `ItemSnapshotFactory` | reads an item into `ItemData` through `ItemMeta` |
| `ItemPatchApplier` | validates a patch and applies it to a copy of the item |
| `RichText` | MiniMessage to component and back, default-italic handling, the set of understood tags |
| `TagNesting` | rewrites closing tags so that a closing tag closes only its own tag |
| `EditProblem` / `Problem` | the reason an edit was rejected and the values its message mentions; translated by `Lang` here and by the mod on the client |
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
Current protocol version: 6 (version 4 sent an English text as the reason of a rejection; version 5 sends a numeric `EditProblem` id and its values, so each side translates it itself; version 6 adds the Special, Equipment, Food and Weapon sections, the repair cost, dye color and armor trim in General, the tooltip style, and the inventory slot fingerprints of the item message). The format of every message is documented in the Javadoc of `Packets`.

| Channel | Direction | Protocol | Purpose |
|---|---|---|---|
| `dvmn2:nbtm_hello` | S2C | 6 | permitted tabs and limits (visual only) |
| `dvmn2:nbtm_open` | C2S | 6 | open the editor on a slot |
| `dvmn2:nbtm_item` | S2C | 6 | full item snapshot |
| `dvmn2:nbtm_save` | C2S | 6 | edited sections |
| `dvmn2:nbtm_result` | S2C | 6 | outcome of open or save, with the reason of a rejection |
| `dvmn2:nbtm_preview_req` | C2S | 6 | request to render editor text |
| `dvmn2:nbtm_preview_res` | S2C | 6 | rendered text as component JSON |

A message with another protocol number is ignored (`fine` log on the server). Any format change bumps `Channels.PROTOCOL` here and `NBTManagerProtocol.PROTOCOL` in the mod.

## Data and files
`config.yml` only; the plugin stores no data. Per-player runtime state (preview throttle) is removed on quit.

## Conventions and constraints
- Paper API only. Editing goes through `ItemMeta`; raw component or SNBT editing is impossible without NMS. Persistent data is edited through `PersistentDataContainer` for the types string, int, long, double, float, short and byte. Entries of other types are neither shown nor touched.
- A save patch only ever removes persistent data keys the client names explicitly, so entries the editor could not show survive an edit.
- The fingerprint is the first 64 bits of the SHA-256 of `ItemStack#serializeAsBytes()`. Any change to the item in the slot makes a later save fail with `STALE`.
- Editing is limited to players in creative mode (checked on open and again on save, answer `NOT_CREATIVE`) and to the player's own inventory (slots 0-40). Container windows are not supported because Paper exposes no window id to verify them.
- Items whose text, lore, enchantment or attribute counts exceed the protocol limits (`Channels.MAX_*`) cannot be opened in the editor. Persistent data is the exception: at most 64 entries are listed, in key order, so the same entries appear every time; the rest stay untouched. Values longer than 1024 bytes are left out the same way.
- The custom name belongs to the Lore section of the wire format and is governed by `nbtmanager.edit.lore`; the General section holds the item name.
- Client text is parsed as MiniMessage, which is the purpose of the editor, but only the tags the configuration allows are understood (`RichText`): colors, decorations, `gradient`, `reset` and line breaks always, the others only when listed in `settings.allowed-tags`. By default that is `rainbow`, `transition`, `font` and `shadow`; the interactive tags (`click`, `hover`, `insertion`, `selector`, `score`, `nbt`, `keybind`, `translatable`) are off. A tag that is not allowed stays plain text. The serializer writes only the allowed tags, with one exception: `translatable` and `keybind` components are always readable, so an item with a translated name opens whatever the configuration says. A component that no tag can express (`selector`, `score`, `nbt`, events that are not allowed) is shown as plain text. A name or a lore that the player did not change is not written back, so it keeps such components exactly as stored; only when the player edits it is it parsed again, and a tag that is not allowed is dropped. An item that the editor fails to read is answered with `ITEM_UNREADABLE` and one `warning` log with the stack trace. Markup that makes the parser fail is answered with `TEXT_REJECTED` (or an empty preview) and a `fine` log line instead of an exception.
- Texts are MiniMessage. With `settings.strip-default-italic` the italic that vanilla adds is switched off for custom names and lore unless the text sets italic itself; the editor hides that implicit `<!italic>` when showing an item.
- Lore lines are joined with `<br>`, parsed once and split at the line breaks (`RichText.parseLore`), so a tag opened on one line stays active on the following lines; the stored lore is still one component per line. When an item is opened, `LoreSerializer` writes the lines back without repeating a style that the previous line leaves open (tags are written only where the style changes; a style that must stop becomes `<reset>` plus the tags still needed), so the editor text parses back to the same stored lines. `LoreSerializer` also folds a stretch of three or more single characters whose colors lie on a gradient (two colors, or more when the stops fall on whole characters) back into one `<gradient:#rrggbb:#rrggbb>…</gradient>` tag instead of one color tag per character, so a gradient survives saving and reopening; the colors are equal to within one step of a channel. The custom name and the item name are written the same way (`RichText.serialize`). Limits apply to each editor line and to the line count after the split. Preview kind 3 renders the whole lore the same way and is answered with a JSON array.
- Durability is applied only to an item that has one (by its type or an explicit max damage); the `damageable` flag of the client is not trusted. The damage may not exceed the max damage. A stackable item with a durability is allowed, but in the game the whole stack then shares one durability value and it is not restored when one item breaks, so the following items break at once; this is vanilla behaviour, not a plugin limit.
- Enchantments on an enchanted book are checked like regular ones when `settings.allow-unsafe-enchantments` is false (level and conflicts; the item type does not matter for a book).
- A preview reply that would exceed the plugin message limit has its oversized texts blanked, so the others still arrive; a blank text is shown by the client as the plain text.
- Attribute modifiers set through the editor replace the item's default attributes, as in vanilla.
- A successful edit writes one `info` line when `settings.log-edits` is true. This is a deliberate exception to the "no per-player log noise" rule: edits are rare administrator actions.
- The `nbtmanager.edit.data` permission lets a player overwrite the persistent data of other plugins on an item (for example tokens or markers); give it only to administrators.
- The Equipment, Food and Weapon tabs edit data components through Paper's data component API, which Paper marks as experimental; the plugin targets Paper 1.21.11 and may need changes with a new Paper version. Each component has three states (`ComponentMode`): following the item type (`resetData`), custom (`setData`) and removed (`unsetData`), so an item can lose a component its type has by default. The components are changed after the meta is stored, because storing a meta rewrites the components it covers.
- The use remainder is copied from an inventory slot, never sent by the client. The item message lists the fingerprint of every other slot (only for players with `nbtmanager.edit.food`); a save names a slot and its fingerprint, and the server refuses with `REMAINDER_CHANGED` when the slot holds something else now, and with `REMAINDER_SLOT_INVALID` for an empty slot or the edited one.
- The Special tab is read from the meta type of the item (potion, suspicious stew, written book, head, compass, goat horn, axolotl and tropical fish bucket, firework rocket and star, banner and shield); a part the item does not support is null and ignored in a patch. A head owner is a player name or a UUID and is stored as an unresolved profile; an owner that was not changed is not written back, so a resolved profile keeps its textures. A compass target is a world key and block coordinates; the world must exist on the server.
- Dye color works on leather armor (`LeatherArmorMeta`) and potions; wolf armor and other dyeable items are not covered yet. Repair cost is written only when it differs from the stored one.
- Permission checks are repeated on every request; the `hello` message is only a hint for the client.
- Network packages `network` and `editor` are not in the layout of STYLE.md section 3.1; they group the protocol and the item logic.

## License
All rights reserved.
