<p align="center"><img src="docs/img/icon.png" width="84" alt=""></p>

<h1 align="center">Drizzle</h1>

<p align="center"><b>Rainmeter skins on Android.</b><br>
A live wallpaper and home screen widgets, straight from the skin files: <code>.ini</code>, <code>.inc</code>, <code>.rmskin</code>.</p>

<p align="center">
  <a href="https://github.com/MikeLBN/drizzle/releases/latest"><b>Download the APK</b></a> &nbsp;·&nbsp;
  <a href="https://mikelbn.github.io/drizzle/">Website</a> &nbsp;·&nbsp;
  <a href="https://github.com/MikeLBN/drizzle/releases">All releases</a>
</p>

<p align="center">
  <img src="docs/img/drizzle.webp" width="24%" alt="The suite Drizzle on the screen: a clock, the weather, music, system rings, the network and a note">
  <img src="docs/img/controls.webp" width="24%" alt="Skins for a phone: the next alarm with timers, a compass with a level, quick controls, and volumes">
  <img src="docs/img/widgets.webp" width="24%" alt="Two widgets on the home screen, one with a clock and one with five skins">
  <img src="docs/img/gallery.webp" width="24%" alt="The gallery, with a picture of each skin">
</p>

<p align="center"><sub>Screenshots of Drizzle on a test phone, an Android emulator, with the suite that comes with it. The readings are the test phone's own. It has no processor counters and plays no music.</sub></p>

Drizzle has its own engine, written after Rainmeter's source code: the same options, formulas, fonts, positions and rounding. No Windows, no emulator, no account. The app is less than a megabyte.

## Highlights

- **Your skins as they are**: suites with `@Resources`, `@Include`, variables, styles, formulas, actions and bangs
- **Live data**: processor, memory, battery, network, storage, volume, brightness, music, web pages
- **Phone data**: the next alarm, the battery's temperature, volumes, mobile network, sensors and [more](https://github.com/MikeLBN/drizzle/wiki/Phone-data), with Drizzle's own measure
- **Install** `.rmskin` packages, or add folders of skins from anywhere on the phone or a card
- **Layouts** in Rainmeter's own format, and separate ones for horizontal and vertical
- **Rainmeter's log** with a debug mode, and an **editor** with syntax colors, on the phone or in the browser of a PC on the same network, with **PC editor** at the top of the start page. There with two files side by side, a color picker and Rainmeter's manual for the word under the mouse, and skins go up and down as packages
- **One skin for both**: `DrizzleIgnore` in `[Rainmeter]` lists sections that only Windows should run
- **Says what doesn't work**: skins that ask for something Android can't do have a yellow triangle in the list, with the reason
- **Widgets**: areas on the home screen for one skin or several, each where and as big as you want it, live or once a minute
- **Media keys and what is playing**: skins control and show any player, whichever one they were made for
- **Light**: nothing runs while the screen is off
- **Android TV**: works with a remote, also as a screensaver

## Install

Android 9 or newer.

1. On the phone, open the [newest release](https://github.com/MikeLBN/drizzle/releases/latest) and download `drizzle-1.0.N.apk`.
2. Open the file. Android asks once to allow installs from your browser.
3. Open Drizzle. Tap **Live wallpaper**, then **Set wallpaper**. Or tap **Add a widget**.

### If Google Play Protect warns about it

Play Protect may warn about Drizzle or block it. The reason is what the app *could* do: it comes from outside the Play Store, and it can ask for permissions that harmful apps like too.

- **Notification access**: the title, cover and position of the music that is playing. Notifications aren't read
- **All files**: folders with skins, fonts and pictures that you choose
- **Recording audio**: the AudioLevel plugin, which hears what the phone plays, never the microphone
- **Display over other apps**: opening apps from the live wallpaper
- **Installing apps**: Drizzle's own updates
- **Sending notifications**: skins that have something to tell you. That doesn't let Drizzle read any

You are asked for each of them only when something needs it, and Drizzle works without any. There is no account, no ads and no tracking. All of the code is here, and GitHub Actions builds every release from it. Skins by others can load web pages, so take them from people you trust.

What to tap, and what goes over the network, is in the [wiki](https://github.com/MikeLBN/drizzle/wiki/Install-and-update#if-google-play-protect-warns-about-it).

### The skins that come with it

The suite **Drizzle** has a clock, the weather, what is playing, rings for the processor, memory and battery, the network and a note. And skins for what only a phone has: quick controls like the flashlight, volume and brightness, alarms and timers, your apps, battery details, steps, a compass with a level, and a sound spectrum. Five of them are on the screen at first, and the others wait in **Skins**. All of them are [in the wiki](https://github.com/MikeLBN/drizzle/wiki/Skins-that-come-with-it)

It is a suite like any other: edit its skins, unload them, or delete them with **⋮** in **Skins > Files and folders**. After an update they stay the way you left them, and a new one only shows up in the list.

Up to 1.0.180 the suite HistogramW11 came with the app too. If you use it or changed it, an update leaves it where it is.

The weather skin asks for your city when you tap it and shows nothing before that. The weather comes from [Open-Meteo](https://open-meteo.com/) every 15 minutes while the skin shows, and only the name and the position of the city are sent there. Tap the temperature for Fahrenheit, and the time of the clock for AM and PM.

### Updates

Drizzle looks for a new release once a day when you open it, or with **Settings > Check for updates**. Nothing is installed until you tap Install. The download is checked against GitHub's SHA-256 first. Skins and settings stay.

## Use

The app opens on **Home**: the wallpaper and every widget as they look now, how many skins and fonts are installed, and buttons to install more.

- **Drag** a skin to move it, **pinch** it or drag the dot at its corner to change its size, **hold** it for its menu: the skin's own entries in a box, and below it variants, size, edit, refresh, unload. **Save** puts it on the home screen
- A **tap** on the wallpaper is a click. A finger has no wheel and can't hover, so:
  - on a skin with wheel actions, the left third is the wheel down and the right third the wheel up
  - if hovering shows something, the first tap shows it and a second one clicks. It goes back after 6 seconds
  - right and middle clicks are in the menu of the skin, for the place you held. What takes only a right click gets it with a tap
- Text fields (`InputText`, `TextEdit`) open a small window to type in
- **All skins with their pictures**: tap the number of skins on Home. Suites show their folder tree, which folds at every level, and **Active** shows only the skins in use. From there each goes onto the wallpaper, into a widget or into a new one
- **Skins**, on the page of the wallpaper or a widget: the same gallery for that place, where a tap loads a skin or takes it off. **Files and folders** in it has the folders as in Rainmeter, with a picture of each skin and a check at what is loaded. **⋮** has the details of a skin, and unloads or deletes a folder
- **Install**: `.rmskin` packages, and `.zip` files with skin folders. Old versions go to `@Backup`, your variables stay. Plugins in them are Windows programs and are left out
- **Folders**: adds folders with skins from anywhere on the phone or a card, next to the one in the app, which is always there. Only that needs access to files. Suites with the same name in two folders are two suites. A skin whose folder is gone, like on a card you took out, leaves the screen and comes back with it
- **Layouts**: save, load, rename, delete, or start with an empty one. They are Rainmeter's own `Rainmeter.ini` files. What was there before the last load can be brought back
- **Background**: gradient, color, five landscapes that come with the app, pictures from your gallery, or a folder as a slideshow, also in the TV's screensaver. With size, position, blur, dim and color strength
- **Settings**: a part for the live wallpaper, one for widgets, one for all skins, then permissions, the log and updates

### Widgets

A widget is an area like the wallpaper: put any skins in it and drag, resize and set up each one. **Widgets** lists every widget on your home screen, and a tap opens it. **Add** makes a new one, as does holding the home screen. Its page says how big it is in the pixels of skins. When you change the widget's size on the home screen, the skins keep theirs. A widget can have layouts and a background of its own, solid or see-through.

- **Live**: once a second. While Drizzle isn't the wallpaper, Android wants a notification for that. From Android 13 on you see it only if you allowed notifications
- **Once a minute**: uses less battery

Neither does anything while the screen is off. Buttons, links and text fields work. Animations faster than once a second and dragging inside a widget don't. More in the [wiki](https://github.com/MikeLBN/drizzle/wiki/Widgets).

### Sizes

A skin's pixel is a pixel of the screen. Because that is small on a phone, Drizzle offers once for each suite to fit the screen. The files aren't changed, it's the same as Rainmeter's Zoom.

### Turning the screen

**Settings > When the screen turns**:

- **Separate layouts** (at first): horizontal and vertical each keep their own places and sizes
- **No change**: every skin stays at its pixels, so some may end up off screen
- **Proportional**: places spread out with the screen

### Fonts

As in Rainmeter: the installed font, then the suite's `@Resources\Fonts`, then `LocalFont`. A font that is nowhere becomes Segoe UI, as on Windows, shown with [Selawik](https://github.com/microsoft/Selawik), Microsoft's open font with the same widths. A skin's details name the missing fonts and can add a file.

Tap the number of fonts on **Home** to see all of them, each in its own letters. Both editors offer the same list where you write a skin.

**Settings > Fonts folder** takes a folder whose fonts count as installed, like `C:\Windows\Fonts`. `.ttf`, `.otf`, `.ttc` and variable fonts work, old `.fon` and Type 1 fonts don't. Windows' fonts belong to Microsoft and others, and their licenses decide where you may use them.

### Log and debug mode

**Settings > Log** is Rainmeter's log, newest first, with the last 500 entries. **Copy** and **Share** add the version, phone and screen, which is what a report about a problem needs. **Debug mode** adds the files and fonts skins read, options that do nothing here, and what a tap runs. **Skins** in it shows the live values of measures and variables.

### Android TV

Arrows go from skin to skin, OK opens the menu, where Move and Size are too. Most TVs have no live wallpapers, so there is a screensaver: the TV's settings > Screen saver > Drizzle. Many Google TVs hide that choice. Then, from a computer:

```
adb shell settings put secure screensaver_components app.drizzle/.ui.Saver
```

## What works

| | |
|---|---|
| **Files** | UTF-16, UTF-8 and Windows-1252, nested `@Include`, `MeterStyle`, `@Inherit`, variables, section and nested variables, `DynamicVariables`, `UpdateDivider`, formulas, `Substitute`, `IfCondition`, `IfMatch` and the other actions |
| **Meters** | String, Image, Bar, Line, Histogram, Shape, Roundline, Rotator, Bitmap, Button, TextEdit. Containers, transformations, gradients, bevels, masks, all image options, inline settings |
| **Measures** | Calc, String, Time, Uptime, CPU, PhysicalMemory, SwapMemory, VirtualMemory, NetIn, NetOut, NetTotal, FreeDiskSpace, WebParser, NowPlaying, MediaKey, SysInfo, Loop |
| **Plugins** | ActionTimer, AdvancedCPU, AudioLevel, FileView, FolderInfo, InputText, PerfMon, Ping, Power, Quote, UsageMonitor, WiFiStatus, Win7Audio. They are part of Drizzle, not the DLLs |
| **Bangs** | Options, variables, meters, measures, groups, mouse actions, `!WriteKeyValue`, `!CommandMeasure`, `!Delay`, `!LoadLayout`, `!SetWallpaper`, `!SetWindowPosition`, `!SetTransparency`, `!Log`, sounds, skins on and off, and more |

### WebParser

`RegExp`, `JsonPointer`, children, `Download`, headers, code pages and the error actions. It works only if a skin uses it, as often as the skin says (every 10 minutes if it doesn't), at most every 15 seconds, and not while the screen is off. Pages are only ever text: at most 8 MB, with a limit on the time an expression may take, so a bad page can't stall the wallpaper.

### The phone itself

`Plugin=Android` shows what only a phone has, like the next alarm, and `!Android` has it do something: the flashlight, volumes, the ringer, alarms, notifications, apps, pages of the settings. All of it is on the [wiki](https://github.com/MikeLBN/drizzle/wiki/Phone-data).

### Sound

AudioLevel hears what all apps play together, in one channel. Android files that under recording audio, so Drizzle asks for this permission once a skin needs it. It never uses the microphone and keeps nothing.

### Programs

A skin that starts a program gets the app that does the same: browsers, players and chats by their name, the phone's own calculator, mail, music, gallery and files, and the pages of Android's settings. The log says when the phone has nothing for it.

### Media keys and NowPlaying

Skins with the MediaKey plugin, or `!SendKey` with a media key, control whichever app is playing and the phone's media volume, with no permission.

NowPlaying shows whichever app is playing, whatever `PlayerName` says: title, artist, album, cover, position, length and what else the player tells Android. Skins for WebNowPlaying and MediaPlayer work the same way. Android gives this only to apps with notification access. Drizzle asks when a skin needs it, and doesn't read your notifications. If Android grays the switch out: **Settings > Apps > Drizzle > ⋮ > Allow restricted settings**, then try again.

### What is different on Android

| | |
|---|---|
| **CPU** | Worked out from each core's idle time. Phones without those counters get an estimate from the clock speed, shown with `~` |
| **NetIn, NetOut** | All of the phone's traffic: Wi-Fi, mobile data and cable together |
| **Drives** | C is the phone, D is the SD card if there is one. Others are up to you in Settings > Drives. Read and write speeds are hidden by Android |
| **Wi-Fi name, brightness** | Need a permission, asked for in Settings |
| **User name** | Android doesn't tell it. Set it in Settings |

`–` always means that the phone doesn't tell. Drizzle never makes up a number. Skins can write only in the skins folder they are in, and read the phone's own files only when you allow **Files** in Settings.

## What doesn't work

| | Why |
|---|---|
| **Lua scripts** (`Script`) | Not planned |
| **Other plugins** (DLLs) | They are Windows programs |
| **Registry, RecycleManager, RunCommand, WindowMessage, ResMon, iTunes, DragDrop, CoreTemp, SpeedFan** | There is nothing like it on Android, or apps can't reach it |
| **Process, and single programs in AdvancedCPU, PerfMon and UsageMonitor** | Android hides other apps' processes |
| **Desktop things**: blur behind a skin, other keys in `!SendKey`, click through, snapping, the Mouse plugin | Wallpapers and widgets have no windows, keyboard or mouse. These bangs do nothing |
| **In a widget**: animations faster than once a second, dragging | Android shows widgets as pictures with areas to tap |
| **NowPlaying lyrics** | Players don't tell Android |

Skins made for a wide desktop may not fit a phone: resize them or load only some. Something that should work and doesn't is worth an [issue](https://github.com/MikeLBN/drizzle/issues), with the text from **Log > Share**.

## Build

GitHub Actions runs the tests and builds an APK on every push. A push to `main` is signed and becomes release `v1.0.N`. The signing key isn't in the code, so an APK you build yourself can't update an installed Drizzle: uninstall that first.

To build it yourself: JDK 17 or newer, the Android SDK and Gradle 8.14, then `gradle assembleDebug`. The tests draw whole skins with Android's own graphics code: `gradle testReleaseUnitTest` puts the pictures in `app/build/pictures`.

## License

[GNU GPL v2](LICENSE). The engine follows [Rainmeter](https://github.com/rainmeter/rainmeter)'s source, © Rainmeter Team, GPL v2, and parts of it are Rainmeter's code rewritten in Java. The editor's rules, word lists and color schemes are [RainLexer](https://github.com/rainmeter/rainmeter/tree/master/RainLexer)'s, from the same repository.

Selawik is © Microsoft, [SIL Open Font License 1.1](app/src/main/assets/fonts/LICENSE.txt). The suite Drizzle is part of Drizzle and under the same license.

The weather skin shows [weather data by Open-Meteo.com](https://open-meteo.com/) under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/), rounded to whole degrees. Cities are found with its search, which is based on [GeoNames](https://www.geonames.org). Its free service is for non-commercial use.

**Drizzle is not an official Rainmeter project.** The Rainmeter Team didn't make it and doesn't support it, so please don't ask them about it. Rainmeter itself is at [rainmeter.net](https://www.rainmeter.net).

## Disclaimer

**Made by Claude, Anthropic's AI model, directed by MikeLBN.** MikeLBN decided what it should do and steered the changes; Claude wrote the code.

It is provided "as is", without warranty of any kind, express or implied, including but not limited to the warranties of merchantability, fitness for a particular purpose and noninfringement. In no event shall MikeLBN, or anyone else involved in making it, be liable for any claim, damages, loss of data or other liability arising from the software or from using it. You use it at your own risk, so keep backups of anything that matters.

It is not an official product of Anthropic, of the Rainmeter Team or of any company whose products it works with. Names and trademarks belong to their owners.

## Dependencies

- Services: Open-Meteo for the weather skin, once you choose a city, and docs.rainmeter.net for the parts of [Rainmeter's documentation](https://github.com/rainmeter/rainmeter-docs) (CC BY-NC-SA 3.0) that you open in the PC editor. No key, no account. The app has only an index of that documentation, none of its text
- No libraries in the app: it uses only what is in Android. It comes with the font Selawik (SIL OFL 1.1) and RainLexer's word lists and colors (GPL v2)
- To build: [Gradle](https://gradle.org) and the Android Gradle Plugin (Apache 2.0)
- Tests only: [JUnit 4](https://junit.org/junit4/) (EPL 1.0), [Robolectric](https://robolectric.org) (MIT), and [illustro](https://github.com/rainmeter/rainmeter/tree/master/Build/Skins/illustro), Rainmeter's own skins (CC BY-NC-SA 3.0), fetched by the build and not part of this repository or the app
