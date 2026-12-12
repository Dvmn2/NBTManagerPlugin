# NBTManagerPlugin

Paper plugin that lets administrators edit items from their creative inventory in a graphical editor and checks every change on the server.

## Features
- Edit item name, amount, durability, unbreakable, enchantment glint, rarity, item model and custom model data
- Edit custom name and lore, enchantments (and stored enchantments on books), attribute modifiers, tooltip visibility and style, and persistent data entries
- Edit repair cost, dye color and armor trim
- Edit potions, suspicious stew, written books, heads, compasses, goat horns, axolotl and tropical fish buckets, fireworks, banners and shields
- Edit the equippable, food, consumable, use remainder and spear components, including removing what an item type has by default
- Separate permission for every editor tab
- Editing works only for players in creative mode
- Edits are validated on the server; an item that changed while the editor was open is not overwritten
- Other plugins can veto an edit through the `PlayerItemEditEvent` event
- Only the markup tags you allow are understood; interactive tags such as `click` are off by default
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
| `nbtmanager.edit.special` | op | Edit potions, books, heads, compasses, fireworks, banners and other special items |
| `nbtmanager.edit.equipment` | op | Edit the equippable component |
| `nbtmanager.edit.food` | op | Edit food, consumable and use remainder components |
| `nbtmanager.edit.weapon` | op | Edit spear (kinetic and piercing weapon) components |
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
| `settings.allowed-tags` | list | `rainbow`, `transition`, `font`, `shadow` | `rainbow`, `transition`, `font`, `shadow`, `click`, `hover`, `insertion`, `keybind`, `translatable`, `selector`, `score`, `nbt` | Optional MiniMessage tags the editor understands. Colors, decorations, `gradient`, `reset` and line breaks are always on. A tag that is not listed stays plain text and is removed from an item when its text is edited and saved again; a name or lore left unchanged keeps its components as stored. Turn on interactive tags only for editors you fully trust |

Lore: each line of the editor's lore box is joined with `<br>` and parsed once, so a MiniMessage tag such as `<red>` stays active on the following lines until it is closed or `<reset>` is used. The item still stores one lore line per row, and the tag is written onto every row when saved. When an item is opened, a style that the previous row already leaves open is not repeated in the editor. A gradient that was saved comes back as one `<gradient>` tag, not as a color tag per letter.

Stacks: an item that has a durability can also be made stackable. The game then keeps one durability value for the whole stack and does not restore it when one item breaks, so the next items break at once. The plugin allows this; it is how the game works.

The `nbtmanager.edit.data` permission lets a player overwrite the stored data of other plugins on an item, so give it only to administrators.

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
The Fabric client mod `NBTManager` adds the editor window: the administrator presses Enter over an item in the creative inventory. Without the mod the plugin does nothing for that player. Limits from `config.yml` are sent to the mod so its input fields match the server.

## Troubleshooting
- **Nothing opens on Enter:** the player needs the mod, creative mode, `nbtmanager.use` and at least one `nbtmanager.edit.*` permission. After changing permissions, rejoin or run `/nbtmanager reload`.
- **"Items can be edited only in creative mode":** the player left creative mode; switch back and open the editor again.
- **"The item changed while you were editing it":** the item in the slot changed after the editor opened. Open the editor again.
- **"Invalid data" with a reason:** the server rejected a value, for example an unknown enchantment or a level above `settings.max-enchantment-level`. The reason is shown in the language of the player.
- **A tag shows up as plain text:** it is not in `settings.allowed-tags`.
- **The preview shows plain text for a line:** the text is longer than the limits or the preview is too large; saving still follows the limits.
- **An item cannot be opened:** its texts or lists exceed the editor's size limits.

## License
All rights reserved.

## Русский

Плагин Paper, который позволяет администраторам редактировать предметы из инвентаря в графическом редакторе (только в творческом режиме) и проверяет каждое изменение на сервере.

### Возможности
- Имя предмета, количество, прочность, неразрушимость, свечение, редкость, модель предмета и данные модели
- Название и описание, зачарования (и хранимые зачарования книг), модификаторы атрибутов, скрытие и стиль подсказки, записи постоянных данных
- Стоимость ремонта, цвет окраски и отделка брони
- Зелья, подозрительное рагу, подписанные книги, головы, компасы, козьи рога, вёдра с аксолотлем и рыбой, фейерверки, баннеры и щиты
- Компоненты экипировки, еды, употребления, остатка после использования и копья, включая удаление того, что есть у типа предмета по умолчанию
- Отдельное право на каждую вкладку редактора
- Редактирование только в творческом режиме
- Сервер проверяет все правки; предмет, изменившийся при открытом редакторе, не перезаписывается
- Другие плагины могут запретить правку через событие `PlayerItemEditEvent`
- Понимаются только разрешённые теги разметки; интерактивные теги, например `click`, по умолчанию выключены
- Сообщения на русском и английском

### Требования
- Paper 1.21.11, Java 21
- Парный мод `NBTManager` на клиенте администратора (см. «Парный мод»)

### Установка
1. Поместите `NBTManagerPlugin-<версия>.jar` в папку `plugins`.
2. Запустите сервер; будет создан `plugins/NBTManagerPlugin/config.yml`.
3. Выдайте администраторам право `nbtmanager.admin` и попросите установить клиентский мод.

### Команды
| Команда | Право | Описание |
|---|---|---|
| `/nbtmanager reload` | `nbtmanager.reload` | Перечитать `config.yml` и разослать подключённым игрокам новые лимиты |

### Права
| Право | По умолчанию | Описание |
|---|---|---|
| `nbtmanager.use` | op | Открывать редактор; нужно для всего остального |
| `nbtmanager.reload` | op | Команда `/nbtmanager reload` |
| `nbtmanager.edit.general` | op | Имя, количество, прочность, модель и другие общие свойства |
| `nbtmanager.edit.lore` | op | Название и описание |
| `nbtmanager.edit.enchantments` | op | Зачарования |
| `nbtmanager.edit.attributes` | op | Модификаторы атрибутов |
| `nbtmanager.edit.tooltip` | op | Видимость подсказки |
| `nbtmanager.edit.data` | op | Записи постоянных данных |
| `nbtmanager.edit.special` | op | Зелья, книги, головы, компасы, фейерверки, баннеры и другие особые предметы |
| `nbtmanager.edit.equipment` | op | Компонент экипировки |
| `nbtmanager.edit.food` | op | Еда, употребление и остаток после использования |
| `nbtmanager.edit.weapon` | op | Компоненты копья (кинетический и колющий) |
| `nbtmanager.admin` | op | Всё перечисленное |

Игрок видит только те вкладки, на которые у него есть право `nbtmanager.edit.*`, и только при наличии `nbtmanager.use`.

### Настройка
Файл: `plugins/NBTManagerPlugin/config.yml`

| Ключ | Тип | По умолчанию | Диапазон | Описание |
|---|---|---|---|---|
| `settings.language` | строка | `auto` | `ru`, `en`, `auto` | Язык сообщений; `auto` берёт язык клиента игрока |
| `settings.max-text-length` | число | `256` | `16..1024` | Самое длинное имя или строка описания в символах, вместе с тегами |
| `settings.max-lore-lines` | число | `50` | `1..128` | Наибольшее число строк описания после переносов |
| `settings.max-enchantment-level` | число | `255` | `1..255` | Наибольший уровень зачарования, который можно задать |
| `settings.allow-unsafe-enchantments` | да/нет | `true` | `true`, `false` | Разрешить уровни выше ванильных, конфликтующие зачарования и зачарования, которые предмет обычно не получает |
| `settings.strip-default-italic` | да/нет | `true` | `true`, `false` | Убирать курсив по умолчанию у имён и описания, если текст сам не задаёт курсив |
| `settings.log-edits` | да/нет | `true` | `true`, `false` | Писать в лог сервера строку о каждой сохранённой правке |
| `settings.allowed-tags` | список | `rainbow`, `transition`, `font`, `shadow` | `rainbow`, `transition`, `font`, `shadow`, `click`, `hover`, `insertion`, `keybind`, `translatable`, `selector`, `score`, `nbt` | Необязательные теги MiniMessage, которые понимает редактор. Цвета, оформление, `gradient`, `reset` и переносы строк включены всегда. Тег вне списка остаётся обычным текстом и пропадает из предмета, когда его текст меняют и сохраняют заново; имя или описание, которые не трогали, сохраняют свои компоненты как были. Интерактивные теги включайте только для тех, кому полностью доверяете |

Описание: каждая строка поля описания склеивается через `<br>` и разбирается один раз, поэтому тег вроде `<red>` действует на следующих строках, пока его не закроют или не поставят `<reset>`. В предмете по-прежнему хранится одна строка на строку, а тег записывается в каждую при сохранении. При открытии предмета стиль, который предыдущая строка уже оставила открытым, в редакторе не повторяется. Сохранённый градиент возвращается одним тегом `<gradient>`, а не тегом цвета на каждую букву.

Стаки: предмету с прочностью можно разрешить складываться в стак. Игра тогда хранит одно значение прочности на весь стак и не восстанавливает его, когда ломается один предмет, поэтому следующие ломаются сразу. Плагин это разрешает; так устроена сама игра.

Право `nbtmanager.edit.data` позволяет переписывать сохранённые данные других плагинов на предмете, поэтому выдавайте его только администраторам.

Пример строгой настройки:

```yaml
settings:
  language: ru
  max-text-length: 128
  max-lore-lines: 20
  max-enchantment-level: 10
  allow-unsafe-enchantments: false
```

### Данные
Плагин создаёт только `config.yml` и больше ничего не хранит; чтобы сбросить настройки, удалите конфиг.

### Парный мод
Клиентский мод Fabric `NBTManager` добавляет окно редактора: администратор нажимает Enter над предметом в творческом инвентаре. Без мода плагин для этого игрока ничего не делает. Лимиты из `config.yml` отправляются моду, чтобы его поля ввода совпадали с сервером.

### Решение проблем
- **Ничего не открывается по Enter:** нужны мод, творческий режим, право `nbtmanager.use` и хотя бы одно право `nbtmanager.edit.*`. После смены прав перезайдите или выполните `/nbtmanager reload`.
- **«Предметы можно редактировать только в творческом режиме»:** игрок вышел из творческого режима; вернитесь в него и откройте редактор снова.
- **«Предмет изменился»:** предмет в слоте изменился после открытия редактора. Откройте редактор заново.
- **«Некорректные данные» с причиной:** сервер отклонил значение, например неизвестное зачарование или уровень выше `settings.max-enchantment-level`. Причина показывается на языке игрока.
- **Тег виден как обычный текст:** его нет в `settings.allowed-tags`.
- **В предпросмотре строка показана обычным текстом:** текст длиннее лимитов или предпросмотр слишком велик; сохранение при этом следует лимитам.
- **Предмет не открывается:** его тексты или списки превышают лимиты размера редактора.

### Лицензия
Все права защищены.
