Most skins need no changes. These points help when a skin should look right on both Windows and a phone.

## Size

- One pixel in a skin is one pixel of the screen, times the size the user chose. A phone in vertical position is often 1080 pixels wide
- `#SCREENAREAWIDTH#` and `#WORKAREAWIDTH#` give the phone's screen
- Several narrow skins fit a phone better than one wide one

## Touch

- Give things to tap enough room, about 40 pixels in a skin 400 pixels wide
- Don't hide something important behind hovering or the wheel. Both work with taps, but a phone shows no hint of them
- Entries in `ContextTitle` show up in the skin's menu when the user holds it

## As a widget

- A [widget](https://github.com/MikeLBN/drizzle/wiki/Widgets) is an area with one or more skins, each at the size its owner gives it. Give the skin a background of its own, since any wallpaper can be behind it
- It updates once a second or once a minute. A skin with a faster `Update` still counts right: what is due every so many updates comes on time

## What a skin can open

| In the action | On Android |
|---|---|
| `["https://…"]` | Opens the browser |
| A skin's own `.ini`, `.inc` or `.txt` | Opens Drizzle's editor |
| `["C:\"]`, `explorer.exe C:` | Opens the phone's files |
| `taskmgr.exe`, `appwiz.cpl` | Opens the list of apps |
| `control.exe`, `ms-settings:` | Opens Android's settings |
| Any other program | Writes a line in the log |

## Files

A skin can read and write only in the skins folder it is in. `!WriteKeyValue` works there.

Bring your fonts in `@Resources\Fonts`, because a phone has none of those from Windows.

## Editing on the phone

<img src="https://raw.githubusercontent.com/MikeLBN/drizzle/main/wiki/images/editor.webp" width="260" alt="The editor"> <img src="https://raw.githubusercontent.com/MikeLBN/drizzle/main/wiki/images/log.webp" width="260" alt="The log">

Hold a skin and tap **Edit**. The editor has RainLexer's colors and keeps the encoding of the file. **Save** refreshes the skins.

**Debug** in the same menu shows the live values of a skin's measures and variables. With **Debug mode** on, the log also has the files and fonts a skin reads, options that do nothing on Android, and what a tap ran.

## What only a phone has

`Plugin=Android` gives the next alarm, the battery's temperature, sensors and more: [Phone data](https://github.com/MikeLBN/drizzle/wiki/Phone-data).
