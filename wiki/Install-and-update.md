## Install

1. On the phone, open the [newest release](https://github.com/MikeLBN/drizzle/releases/latest) and download `drizzle-1.0.N.apk`.
2. Open the file. Android asks once to allow installs from your browser.
3. Open Drizzle. Tap **Live wallpaper**, then **Set wallpaper**. Or tap **Add a widget**, put skins in it and tap **Save**. See [Widgets](https://github.com/MikeLBN/drizzle/wiki/Widgets).

Drizzle needs Android 9 or newer. It isn't in the Play Store.

## If Google Play Protect warns about it

Play Protect checks apps from outside the Play Store and may warn about Drizzle, or block it. That doesn't mean it found something harmful. It is about what the app *could* do: Drizzle can ask for permissions that harmful apps like too, and Google names notification access as one of the reasons for a block.

| Android calls it | What Drizzle does with it |
|---|---|
| **Notification access** | Shows the title, artist, cover and position of what is playing, in any player. Android gives that only to apps with this access. Drizzle doesn't read your notifications |
| **All files** | Folders with skins or fonts that you add, and skins that show files or pictures of the phone |
| **Record audio** | Skins with the AudioLevel plugin. They hear what the phone plays, never the microphone, and nothing is kept |
| **Display over other apps** | Opens apps and links when you tap a skin on the live wallpaper |
| **Install unknown apps** | Installs Drizzle's own updates, after you tap Install |
| **Notifications** | Skins that send some, like that the battery is low. That is not the access above: it lets Drizzle show its own, not read those of others |
| **Location** | Only the name of the Wi-Fi. Android counts it as location |

**What to tap**

- **It offers to scan the app:** let it. The app's details go to Google, and the answer comes after a moment
- **It only warns:** the way to install it is usually behind the link with more details. Take it only if the file comes from [Drizzle's releases](https://github.com/MikeLBN/drizzle/releases)
- **It blocks the app and offers nothing else:** then your phone doesn't take apps with notification access from a browser. Drizzle can't change that

Leave Play Protect on, it is there for your other apps too.

**Why you can trust it**

- All of the [source code](https://github.com/MikeLBN/drizzle) is public. GitHub Actions builds each release from it, and the release names the exact version of the code
- Each of these permissions is optional. You are asked when a skin or a setting needs one, and you can take it back in Android's settings
- No account, no ads, no tracking. What does go over the network is [listed here](https://github.com/MikeLBN/drizzle/wiki/Settings-and-permissions#what-goes-over-the-network)
- Skins by others can load web pages and use what you have allowed Drizzle. Take them from people you trust, as in Rainmeter

## First start

<img src="https://raw.githubusercontent.com/MikeLBN/drizzle/main/wiki/images/size.webp" width="260" alt="Drizzle asks for the size of a suite">

A skin's pixel is a pixel of the screen, which is small on a phone. So Drizzle asks once for each suite: fit it to the screen, or keep its own pixels. You can change it later in the skin's menu.

The suite **Drizzle** comes with the app. **Clock**, **Weather**, **Controls**, **System** and **Network** are on the screen at first, on a TV without **Controls**. The others wait in **Skins**, see [Skins that come with it](https://github.com/MikeLBN/drizzle/wiki/Skins-that-come-with-it).

It is a suite like any other. Edit, unload or delete its skins. **Settings > Start over** brings the first ones back.

## Update

Drizzle looks for a new release once a day when you open it. You can also look yourself: **Settings > Check for updates** shows what it finds, the download and, if something goes wrong, why. Nothing is installed until you tap **Install**, and your skins, layouts and settings stay.

Up to 1.0.180 the suite HistogramW11 came with the app too. It stays if you changed it, or if the wallpaper, a widget, a saved layout or another skin uses it. Otherwise the update removes it.

## Uninstall

Skins and layouts inside the app go with it. Folders you added in **Skins > Files and folders > Folders** stay where they are.
