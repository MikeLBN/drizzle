Most skins need no changes. These points help when a skin should look right on both Windows and a phone.

## Size

- One pixel in a skin is one pixel of the screen, times the size the user chose. A phone in vertical position is often 1080 pixels wide
- `#SCREENAREAWIDTH#` and `#WORKAREAWIDTH#` give the phone's screen, and in a [widget](https://github.com/MikeLBN/drizzle/wiki/Widgets) its size
- Several narrow skins fit a phone better than one wide one

## Touch

- Give things to tap enough room, about 40 pixels in a skin 400 pixels wide
- Don't hide something important behind hovering or the wheel. Both work with taps, but a phone shows no hint of them
- Right and middle clicks work from the menu of a held skin. A meter with only a right click gets it with a tap
- `ToolTipText` shows in that menu too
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
| A program that Android has as an app: `firefox.exe`, `calc`, `outlook.exe` | Opens that app, or the phone's own for it. A web address after a browser goes along |
| A folder or file by its path, like `C:\Users\Me\Music` | Opens the phone's own, with **Files** allowed in Settings |
| Anything else | Writes a line in the log |

## Files

A skin can write only in the skins folder it is in, and `!WriteKeyValue` works there. Pictures, sounds, `FolderInfo`, `FileView` and `Quote` can also read the phone's own files, with **Files** allowed in Settings.

Bring your fonts in `@Resources\Fonts`, because a phone has none of those from Windows.

## One skin for Windows and Android

`DrizzleIgnore` in `[Rainmeter]` lists the sections that Drizzle leaves out. Rainmeter on Windows passes over it.

```ini
[Rainmeter]
Update=1000
DrizzleIgnore=MeasureGPU | GPUText | GPUBar
```

- Names stand between `|`, as in `Group`. Commas and brackets like `[GPUText]` work too, and so do variables
- The skin runs as if these sections weren't there, also those from an `@Include`. Their own `@Include` lines aren't read
- What still points to them is no error. A meter placed with `r` or `R` goes by the one before that is left
- `[Rainmeter]`, `[Variables]` and `[Metadata]` always stay
- The log says what was left out, and which names it didn't find

The other way around, `Plugin=Android` tells a skin that it is on a phone: see [Phone data](https://github.com/MikeLBN/drizzle/wiki/Phone-data).

## PC editor

A browser on a PC in the same network can edit the skins on the phone, with a live picture and the log: [PC editor](https://github.com/MikeLBN/drizzle/wiki/Edit-on-a-PC).

## Editing on the phone

<img src="https://raw.githubusercontent.com/MikeLBN/drizzle/main/wiki/images/editor.webp" width="260" alt="The editor"> <img src="https://raw.githubusercontent.com/MikeLBN/drizzle/main/wiki/images/log.webp" width="260" alt="The log">

Hold a skin and tap **Edit**. The editor colors the text by RainLexer's rules, and **Colors** changes the colors. It keeps the encoding of the file. **Save** refreshes the skins. **Font** shows every font the skin can use, each in its own letters, those of the suite first. A tap puts the name into the line with the caret, like `FontFace=`. In any other line of a meter that shows text it goes into its `FontFace`, or a new one, and elsewhere just where the caret is. If the line says `FontFace=#Font#`, the variable gets it if this file sets it, otherwise only this line changes.

**Debug** in the same menu shows the live values of a skin's measures and variables. With **Debug mode** on, the log also has the files and fonts a skin reads, options that do nothing on Android, and what a tap ran.

## What only a phone has

`Plugin=Android` gives the next alarm, the battery's temperature, sensors and more, and `!Android` turns on the flashlight, sets volumes and alarms, sends notifications, or opens apps and settings: [Phone data](https://github.com/MikeLBN/drizzle/wiki/Phone-data).
