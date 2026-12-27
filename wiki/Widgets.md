<img src="https://raw.githubusercontent.com/MikeLBN/drizzle/main/wiki/images/widgets.webp" width="260" alt="Two widgets on the home screen, one with a clock and one with five skins"> <img src="https://raw.githubusercontent.com/MikeLBN/drizzle/main/wiki/images/widget-page.webp" width="260" alt="The big one in the app, where its skins are arranged"> <img src="https://raw.githubusercontent.com/MikeLBN/drizzle/main/wiki/images/widget-list.webp" width="260" alt="The list of all widgets">

A widget is an area on the home screen. Put one skin in it or several, each where you want it and as big as you want it, as on the [wallpaper](https://github.com/MikeLBN/drizzle/wiki/Using-Drizzle). It works with or without the live wallpaper.

## Adding one

The short way: on **Home**, tap the number of skins, tap a skin, then **Add to a widget**. It goes into a widget you have, or into a new one.

Or start with the widget:

1. Open **Widgets** in Drizzle and tap **Add**. Or hold an empty spot on the home screen, tap **Widgets** and pick **Drizzle**.
2. Its page opens, or tap the new widget. Tap **Skins** there and load what you want in it.
3. Arrange the skins:

| | |
|---|---|
| **Drag** | Moves a skin |
| **Pinch, or drag the dot at its corner** | Changes its size |
| **Hold** | Opens its menu: exact size, variants, edit, unload and the skin's own entries |

4. Tap **Save**. Until then the home screen shows what was saved last.

What you see is the widget in its real size, and [where it is](#where-it-is-on-the-home-screen) on your home screen. When you leave with changes, Drizzle asks. After the home button they wait in the app until you save them.

**Widgets** in Drizzle lists every widget on your home screen as it looks now. Tap one to change it. Holding the widget and tapping its pencil opens the same page (Android 12 and newer).

## Where it is on the home screen

<img src="https://raw.githubusercontent.com/MikeLBN/drizzle/main/wiki/images/widget-place-home.webp" width="260" alt="A widget with a clock on the home screen"> <img src="https://raw.githubusercontent.com/MikeLBN/drizzle/main/wiki/images/widget-place.webp" width="260" alt="The same widget in the app, at the same place on the same piece of the wallpaper">

The page has the widget where and as big as it is on the home screen, with the same piece of your wallpaper behind it, so you can fit skins to the picture. It works with any wallpaper, also a live one, and needs no permission. Only the wallpaper shows, without icons and other widgets.

- Android tells Drizzle where a widget is only when you tap it. Tap two opposite corners of it on the home screen, one after the other. It takes two because some home screens, show widgets smaller than they tell. Until then the page has the widget in the middle and tells you to tap the corners
- After you moved the widget, tap it once more. After you gave it another size, tap two corners again
- If the buttons at the top or bottom would cover the widget, they move together to where it isn't. If the widget is too big for that, **Hide buttons** takes them away. A tap on an empty spot or going back brings them back, and they also leave while you drag
- If your wallpaper moves when you swipe between pages, start from the page with the widget
- With the background's settings open, the widget is in the middle

## The size of the widget

Hold the widget on the home screen and drag its edges. The skins keep their size and place. What no longer fits stays in the widget and shows in the app, faded, outside the frame.

## Skins made for a widget

The line below the widget says how big it is, like **1080 × 540**. That is in the pixels of skins: one with `W=1080` and `H=540` at 100% fills it to the edges. Next to it is the skin you touched last: its own size, where it is, and its size in percent.

In a skin, `#SCREENAREAWIDTH#`, `#WORKAREAWIDTH#` and the other variables for the screen have the size of the widget, divided by the skin's own size in percent. When the widget or the skin gets another size, skins that use them start again with the new values.

Some home screens say another size than they give a widget. Drizzle notices with the first tap on it and corrects the number.

## Background

- **Background:** none at first, so the wallpaper shows. Or a color, a gradient, a landscape, pictures or a slideshow
- **Transparency**, in the background's settings: how much of the wallpaper shows through it, from solid to fully clear. The skins stay as they are
- **Corners**, in the background's settings: how round they are. They also cut skins that reach into them. **Like other widgets** takes the size that Android 12 and newer give to widgets

<img src="https://raw.githubusercontent.com/MikeLBN/drizzle/main/wiki/images/corners.webp" width="260" alt="A widget with a landscape and round corners, and the settings of its background">

## Layouts

**Layouts**, on the widget's page and in the list of widgets, keeps what is in a widget under a name: its skins with their places and sizes, and the background if you like.

- **Load** puts it into this widget, or into another one. When that has another size, you choose: **Keep the sizes** leaves every skin as it was, and **Fit this widget** makes them bigger or smaller together. Tap **Save** when it looks right
- **Export** writes a `.rmskin` file, which you can keep or send to another phone. **Only the layout** needs the same skins there. **With its skins** takes along all files of the suites it uses, so think of what is written in them, like your city or a key for a service
- **Import** reads such a file into this widget
- **Rename**, **Save over it** and **Delete** are in the menu of each layout

Pictures of your own in the background and folders of this phone don't go along. Layouts of the wallpaper are in the list too, and both kinds work in both places.

## Live or once a minute

Each widget has its own setting, at the top of its page and in the list.

- **Live:** once a second, the most a widget is good for. Faster animations jump from second to second
- **Once a minute:** uses less battery. Fine for a clock without a second hand, the weather or a note

Either way nothing happens while the screen is off.

Live widgets need Drizzle to keep running. While it is your wallpaper, it does anyway, and the widgets rest while an app covers the home screen. If it isn't, Android keeps a notification for it. From Android 13 on you see that one only if you allowed notifications, which Drizzle asks for when a skin sends some. You can swipe it away, or turn off **Live widgets** in Android's settings for Drizzle's notifications.

## Taps

Buttons, links and text fields work, each in its own skin. The wheel and hovering work with taps, as on the wallpaper.

## What a widget can't do

- **Dragging:** a slider jumps to about where you tap, but doesn't follow the finger
- **Holding a skin:** that is for the home screen. The skin's menu is on the widget's page
- **Android TV:** TVs have no widgets

## Apart from the wallpaper

A widget runs its skins for itself, so the same skin can be on the wallpaper and in several widgets. What a skin writes into its own file, like the weather's city, is the same for all of them.
