# NBTManagerPlugin

Paper plugin that lets administrators edit items from their creative inventory in a graphical editor and checks every change on the server.

## Features
- Edit item name, amount, durability, unbreakable, enchantment glint, rarity, item model and custom model data
- Edit custom name and lore, enchantments (and stored enchantments on books), attribute modifiers, tooltip visibility and persistent data entries
- Separate permission for every editor tab
- Editing works only for players in creative mode
- Edits are validated on the server; an item that changed while the editor was open is not overwritten
- Other plugins can veto an edit through the `PlayerItemEditEvent` event
- Messages in Russian and English

## Requirements
- Paper 1.21.11, Java 21
- The companion mod `NBTManager` on the administrator's client (see Companion mod)

## Installation
1. Put `NBTManagerPlugin-<version>.jar` into the `plugins` folder.
2. Start the server; `plugins/NBTManagerPlugin/config.yml` is created.
3. Give your administrators the `nbtmanager.admin` permission and have them install the client mod.

## Commands
| Command | Permission | Description |
|---|---|---|
| `/nbtmanager reload` | `nbtmanager.reload` | Reload `config.yml` and send the new limits to connected players |

## Permissions
| Permission | Default | Description |
|---|---|---|
| `nbtmanager.use` | op | Open the editor; required for everything else |
| `nbtmanager.reload` | op | Use `/nbtmanager reload` |
| `nbtmanager.edit.general` | op | Edit item name, amount, durability, model and other general properties |
| `nbtmanager.edit.lore` | op | Edit custom name and lore |
| `nbtmanager.edit.enchantments` | op | Edit enchantments |
| `nbtmanager.edit.attributes` | op | Edit attribute modifiers |
| `nbtmanager.edit.tooltip` | op | Edit tooltip visibility |
| `nbtmanager.edit.data` | op | Edit persistent data entries |
| `nbtmanager.admin` | op | All of the above |

A player sees only the tabs whose `nbtmanager.edit.*` permission they have, and only if they also have `nbtmanager.use`.

## Configuration
File: `plugins/NBTManagerPlugin/config.yml`

| Key | Type | Default | Range | Description |
|---|---|---|---|---|
| `settings.language` | string | `auto` | `ru`, `en`, `auto` | Message language; `auto` follows the player's client language |
| `settings.max-text-length` | int | `256` | `16..1024` | Longest name or lore line, in characters, tags included |
| `settings.max-lore-lines` | int | `50` | `1..128` | Most lore lines on one item, counted after line breaks are applied |
| `settings.max-enchantment-level` | int | `255` | `1..255` | Highest enchantment level an editor may set |
| `settings.allow-unsafe-enchantments` | boolean | `true` | `true`, `false` | Allow levels above the vanilla maximum, conflicting enchantments and enchantments the item cannot normally have |
| `settings.strip-default-italic` | boolean | `true` | `true`, `false` | Make names and lore non-italic unless the text sets italic itself |
| `settings.log-edits` | boolean | `true` | `true`, `false` | Write one line to the server log for every saved edit |

Lore: each line of the editor's lore box is joined with `<br>` and parsed once, so a MiniMessage tag such as `<red>` stays active on the following lines until it is closed or `<reset>` is used. The item still stores one lore line per row, and the tag is written onto every row when saved. When an item is opened, a style that the previous row already leaves open is not repeated in the editor. A gradient that was saved comes back as one `<gradient>` tag, not as a color tag per letter.

Typical strict setup:

```yaml
settings:
  language: en
  max-text-length: 128
  max-lore-lines: 20
  max-enchantment-level: 10
  allow-unsafe-enchantments: false
```

## Data
The plugin creates only `config.yml`. It stores no other data; there is nothing to back up or reset beyond deleting the config to restore defaults.

## Companion mod
The Fabric client mod `NBTManager` adds the editor window: the administrator presses Ctrl+Space over an item in the creative inventory. Without the mod the plugin does nothing for that player. Limits from `config.yml` are sent to the mod so its input fields match the server.

## Troubleshooting
- **Nothing opens on Ctrl+Space:** the player needs the mod, creative mode, `nbtmanager.use` and at least one `nbtmanager.edit.*` permission. After changing permissions, rejoin or run `/nbtmanager reload`.
- **"Items can be edited only in creative mode":** the player left creative mode; switch back and open the editor again.
- **"The item changed while you were editing it":** the item in the slot changed after the editor opened. Open the editor again.
- **"Invalid data" with a reason:** the server rejected a value, for example an unknown enchantment or a level above `settings.max-enchantment-level`.
- **An item cannot be opened:** its texts or lists exceed the editor's size limits.

## License
All rights reserved.

## Русский

Плагин Paper, который позволяет администраторам редактировать предметы из инвентаря в графическом редакторе (только в творческом режиме) и проверяет каждое изменение на сервере.

### Возможности
- Имя предмета, количество, прочность, неразрушимость, свечение, редкость, модель предмета и данные модели
- Название и описание, зачарования (и хранимые зачарования книг), модификаторы атрибутов, скрытие подсказки и записи постоянных данных
- Отдельное право на каждую вкладку редактора
- Сервер проверяет все правки; предмет, изменившийся при открытом редакторе, не перезаписывается
- Другие плагины могут запретить правку через событие `PlayerItemEditEvent`
- Сообщения на русском и английском

### Требования
- Paper 1.21.11, Java 21
- Парный мод `NBTManager` на клиенте администратора

### Установка
1. Поместите `NBTManagerPlugin-<версия>.jar` в папку `plugins`.
2. Запустите сервер; будет создан `plugins/NBTManagerPlugin/config.yml`.
3. Выдайте администраторам право `nbtmanager.admin` и попросите установить клиентский мод.

### Команды и права
Команда `/nbtmanager reload` (право `nbtmanager.reload`) перечитывает конфиг и рассылает игрокам новые лимиты. Права перечислены в таблице выше; все по умолчанию у операторов. Вкладка доступна, если у игрока есть `nbtmanager.use` и соответствующее право `nbtmanager.edit.*`.

### Настройка
Ключи `config.yml` и их значения описаны в таблице выше. Плагин не хранит других данных.

### Решение проблем
- Ничего не открывается: нужны мод, творческий режим, право `nbtmanager.use` и хотя бы одно право `nbtmanager.edit.*`.
- «Предмет изменился»: откройте редактор заново.
- «Некорректные данные»: сервер отклонил значение, причина указана в сообщении.
