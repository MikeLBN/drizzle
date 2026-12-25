<img src="https://raw.githubusercontent.com/MikeLBN/drizzle/main/wiki/images/settings.webp" width="260" alt="The settings">

Everything is in **More > Settings**.

## Skins

- **User name:** what `USER_NAME` gives, because Android doesn't tell it
- **Drives:** which storage a drive letter means. C is the phone, D the SD card if there is one
- **Fonts folder:** see [Adding skins](https://github.com/MikeLBN/drizzle/wiki/Adding-skins)

## Widgets

The [widgets](https://github.com/MikeLBN/drizzle/wiki/Widgets) on your home screen, each with its skin and how often it updates, and a way to add one.

## Permissions

All of them are optional. Drizzle works without them, and only the skins that need one show less.

| | What for |
|---|---|
| **Wi-Fi name** | The name of the network. Android counts it as location |
| **Backlight** | Skins that change the brightness |
| **Music info** | Title, artist and cover of what is playing. Android gives that only to apps with notification access. Drizzle doesn't read your notifications |
| **Open apps from the wallpaper** | Links and windows a skin opens from the home screen. Without it, Android may block them |
| **Access to files** | Only for folders with skins or fonts that you add yourself |
| **Photos** | Only for a folder as the background's slideshow, and to pick a picture on a TV. Picking pictures in the gallery needs nothing |

Android allows these without asking: running at the start of the phone, alarms on the minute, and staying on in the background. Only widgets use them.

If Android grays out **Music info**: open Android's **Settings > Apps > Drizzle > ⋮ > Allow restricted settings**, then try again.

## What goes over the network

- Once a day, Drizzle asks GitHub for a new release
- Skins with `WebParser` or `Ping` contact the addresses written in them
- The Weather skin asks Open-Meteo, once you have chosen a city. Only the city goes there

There is no account, no ads and no tracking.
