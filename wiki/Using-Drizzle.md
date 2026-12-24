## Moving and resizing

| | |
|---|---|
| **Drag** | Moves a skin. It sticks to the edges of others and to the middle of the screen |
| **Pinch** | Changes its size |
| **Hold** | Opens its menu |
| **Tap** | Clicks, as a mouse would |

You do this in the app. On the home screen the wallpaper takes taps.

## The menu of a skin

<img src="https://raw.githubusercontent.com/MikeLBN/drizzle/main/wiki/images/menu.webp" width="260" alt="The menu of a skin, with its own entries in a box">

The box labeled **Skin** has the entries the skin brings itself (`ContextTitle`). Below it, under **App**, is what Drizzle does with any skin: other variants, size, edit, debug, refresh and unload.

## Taps instead of a mouse

A finger has no wheel and can't hover:

- **Wheel:** on a skin with wheel actions, a tap on the left third is the wheel down and on the right third the wheel up
- **Hover:** if hovering shows something, the first tap shows it and the second one clicks. It goes back after 6 seconds
- **Typing:** `InputText` and `TextEdit` open a small window

## Loading skins

**Skins** lists the folders as Rainmeter does, with a check in front of what is loaded. Tap a file to load or unload it. **⋮** has the details of a skin and its editor, and on a folder it can unload or delete everything in it.

An amber name means that part of the skin can't work on Android. The line below the file says which.

## Layouts

**Layouts** saves what is on the screen under a name, with or without the background. You can load, save over, rename and delete layouts, or start with **New empty layout**. After loading one, **Back to before the last layout** brings back what was there.

They are Rainmeter's own `Rainmeter.ini` files, so layouts in `.rmskin` packages work too.

## Background

A gradient, one color, or your own pictures. Pictures can be placed, sized, turned, mirrored, dimmed, blurred and made less or more colorful. With several of them, the background can change every so often.

## Turning the screen

**More > Settings > When the screen turns**:

- **Separate layouts:** horizontal and vertical each keep their own places and sizes. This is the default
- **No change:** every skin stays at its pixels, so some may end up off screen
- **Proportional:** places spread out with the screen

## Battery

Skins update only while they show. Nothing runs while the screen is off or an app covers the wallpaper.
