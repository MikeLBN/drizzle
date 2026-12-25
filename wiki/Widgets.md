<img src="https://raw.githubusercontent.com/MikeLBN/drizzle/main/wiki/images/widgets.webp" width="260" alt="The weather and the clock as widgets on the home screen"> <img src="https://raw.githubusercontent.com/MikeLBN/drizzle/main/wiki/images/widget-page.webp" width="260" alt="The list to choose a widget's skin from">

Any skin can be a widget on the home screen, with or without the live wallpaper.

## Adding one

1. Hold an empty spot on the home screen, tap **Widgets** and pick **Drizzle**. Or tap **More > Settings > Add a widget** in Drizzle.
2. Choose the skin from the list. Each one shows what it looks like.

Hold the widget to change its size. The skin keeps its shape and becomes as big as fits.

To change the skin later, hold the widget and tap the pencil (Android 12 and newer), or tap the widget's name in **More > Settings**.

## Live or once a minute

- **Live:** once a second, the most a widget is good for. Faster animations jump from second to second
- **Once a minute:** uses less battery. Fine for a clock without a second hand, the weather or a note

Either way nothing happens while the screen is off.

Live widgets need Drizzle to keep running. While it is your wallpaper, it does anyway, and the widgets rest while an app covers the home screen. If it isn't, Android keeps a notification for it. From Android 13 on you don't see that one, because Drizzle never asks to show notifications.

## Taps

Buttons, links and text fields work. The wheel and hovering work with taps, as on the [wallpaper](https://github.com/MikeLBN/drizzle/wiki/Using-Drizzle).

## What a widget can't do

- **Dragging:** a slider jumps to about where you tap, but doesn't follow the finger
- **The skin's own menu:** holding a widget is for the home screen. The entries are in the app, on the same skin
- **Opening other skins:** there is room for one. A widget can switch to another file of its own skin
- **Changing its own place or size:** the home screen decides, so `!Move`, `!ZPos` and `!SetZoomFactor` do nothing
- **Android TV:** TVs have no widgets

## Apart from the wallpaper

A widget runs its skin for itself, so the same skin can be on the wallpaper and in several widgets. What a skin writes into its own file, like the weather's city, is the same for all of them.

If the skin's file is gone, like on a card you took out, the widget says so and goes on when it is back.
