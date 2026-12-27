<img src="https://raw.githubusercontent.com/MikeLBN/drizzle/main/wiki/images/settings.webp" width="260" alt="The settings">

## Live wallpaper

- **Open apps from it:** links and windows that a skin opens from the home screen. Without it, Android may block them
- **When the screen turns:** separate layouts, no change, or proportional
- **As a screensaver too:** opens Android's page for screensavers
- **Start over:** unloads everything on the wallpaper and brings the default skins back. Widgets stay as they are

## Widgets

- **All widgets:** once a second or once a minute, for all of them together. Each one also has it on its page
- **New widgets:** how the ones you add start

## All skins

These count on the wallpaper and in widgets:

- **User name:** what `USER_NAME` gives, because Android doesn't tell it
- **Drives:** which storage a drive letter means. C is the phone, D the SD card if there is one
- **Fonts folder:** see [Adding skins](https://github.com/MikeLBN/drizzle/wiki/Adding-skins)
- **PC editor:** the skins in the browser of a PC in the same network, see [PC editor](https://github.com/MikeLBN/drizzle/wiki/Edit-on-a-PC)

## Permissions

All of them are optional. Drizzle works without them, and only the skins that need one show less.

| | What for |
|---|---|
| **Wi-Fi name** | The name of the network. Android counts it as location |
| **Backlight** | Skins that change the brightness |
| **Music info** | Title, artist, cover and position of what is playing, in any app. Android gives that only to apps with notification access. Drizzle doesn't read your notifications. Play, pause, next, previous and volume work without it |
| **Steps** | Your steps, only for skins that show them. Android calls it physical activity |
| **Bluetooth devices** | The names of connected devices, only for skins that show them. Android calls it nearby devices |
| **Sound levels** | Skins that move to the music. Android calls it recording audio, but Drizzle hears only what the phone plays, never the microphone, and keeps nothing |
| **Files** | Skins that show pictures or files of the phone, and folders with skins or fonts that you add yourself |
| **Notifications** | Skins that send some, with `!Android Notify`. From Android 13 on, Android asks before that. Drizzle itself only has one while it stays on for live widgets or **PC editor** |
| **Do Not Disturb access** | Skins that turn it on, or silence the phone. Android asks for it only after you tap such a button |
| **Photos** | Only for a folder as the background's slideshow, and to pick a picture on a TV. Picking pictures in the gallery needs nothing |

Android allows these without asking: running at the start of the phone, alarms on the minute, and staying on in the background. Only widgets use them, and **PC editor** while it is on.

If Android grays out **Music info**: open Android's **Settings > Apps > Drizzle > ⋮ > Allow restricted settings**, then try again.

Google Play Protect may warn about the app because of these. See [Install and update](https://github.com/MikeLBN/drizzle/wiki/Install-and-update#if-google-play-protect-warns-about-it).

## What goes over the network

- Once a day, Drizzle asks GitHub for a new release
- Skins with `WebParser` or `Ping` contact the addresses written in them
- The Weather skin asks Open-Meteo, once you have chosen a city. Only the city goes there
- The cover of the music, if the player only says where it is on the web
- **PC editor**, while you have it on, answers a PC in the same network, unencrypted. When you open a part of Rainmeter's manual there, the phone loads that page from docs.rainmeter.net and keeps it for 30 days

There is no account, no ads and no tracking.
