Compared with Rainmeter's own source, for Drizzle 1.0.163. In **Skins**, a yellow triangle marks what doesn't work, and the details of a skin say why.

## Skin files

UTF-16, UTF-8 and Windows-1252, `@Include`, `@Resources`, `@Inherit`, `MeterStyle`, variables, section and nested variables, `DynamicVariables`, `UpdateDivider`, formulas, `Substitute` and `RegExpSubstitute`, `IfCondition`, `IfMatch`, `IfAboveAction` and the rest, `OnRefreshAction`, `OnUpdateAction` and `OnChangeAction`.

Paths work however they are written: with `/` or `\`, doubled, with `..`, without `.png`, in any case. `%USERPROFILE%` and the other variables of Windows stand for what the phone has. A path outside the skins folder, like `C:\Users\Me\Pictures\a.jpg`, is the phone's own Pictures folder, once **Files** is allowed in Settings.

## The mouse

| In the skin | On the phone |
|---|---|
| **Left click**, down, up or double | Tap |
| **Mouse over and leave** | A tap brings the mouse there, a tap elsewhere takes it away |
| **Scroll** | Tap the left third for down, the right third for up |
| **Right click** | Tap, where nothing takes a left click. Otherwise hold the skin on Drizzle's page: its menu has it |
| **Middle click, back, forward** | In the same menu, for the place you held |
| **Tool tips** | At the top of that menu |

Actions run with or without brackets and quotes, also with the old `!Rainmeter` and `!Execute` in front.

## Meters

String, Image, Bar, Line, Histogram, Shape, Roundline, Rotator, Bitmap, Button and TextEdit. With containers, transformations, gradients, bevels, masks and inline settings.

## Measures

| | |
|---|---|
| **Work** | Calc, String, Time, Uptime, Loop, CPU, PhysicalMemory, SwapMemory, VirtualMemory, NetIn, NetOut, NetTotal, FreeDiskSpace, SysInfo, WebParser, NowPlaying, MediaKey |
| **Only in Drizzle** | [Android](https://github.com/MikeLBN/drizzle/wiki/Phone-data): what a phone knows and Windows doesn't, like the next alarm |
| **Plugins that work** | ActionTimer, FolderInfo, InputText, AudioLevel, AdvancedCPU (all programs together), FileView, PerfMon and UsageMonitor (processor, memory, network and uptime), Ping, Power, Quote, WiFiStatus, Win7Audio |

The plugins are part of Drizzle. The DLLs themselves can't run.

## What is different

| | |
|---|---|
| **CPU** | Worked out from the idle time of the cores. A phone without those counters gets an estimate from the clock speed, shown with `~` |
| **NetIn, NetOut** | All traffic of the phone: Wi-Fi, mobile data and cable |
| **NowPlaying** | Shows whichever app is playing, whatever `PlayerName` says. Skins for WebNowPlaying and MediaPlayer work the same way |
| **MediaKey** | Controls whichever app is playing, and the phone's media volume. With **Music info** on in Settings, the player gets it directly. The log says where each press went. `!SendKey` does the same for the media keys, and nothing for others |
| **AudioLevel** | Hears the mix of all apps, in one channel, so left and right are alike. Android files it under recording audio, so it asks for that permission. Drizzle never uses the microphone, so `Port=Input` gives nothing. Loudness is measured against the loudest moment of the last seconds, not against the volume |
| **WebParser** | Runs only while the skin shows, and loads a page at most every 15 seconds. Pages can have 8 MB |
| **Drive speeds** | Android hides them on most phones |

`–` means that the phone doesn't tell the value. Drizzle never makes up a number.

## Bangs

| | |
|---|---|
| **Skins** | `!Refresh`, `!RefreshApp`, `!Update`, `!Redraw`, `!Show`, `!Hide`, `!Toggle`, `!Move`, `!ZPos`, `!SetTransparency`, `!SetWindowPosition`, `!ActivateConfig`, `!DeactivateConfig`, `!ToggleConfig` |
| **Meters, measures, groups** | show, hide, toggle, enable, disable, pause, update, `!MoveMeter`, `!SetOption`, `!SetVariable`, `!CommandMeasure`, mouse actions |
| **Only in Drizzle** | `!Android`: the flashlight, volumes, apps, alarms, notifications and more, see [Phone data](https://github.com/MikeLBN/drizzle/wiki/Phone-data) |
| **Other** | `!WriteKeyValue`, `!Delay`, `!Log`, `!LoadLayout`, `!SetWallpaper`, `!SetClip`, `!EditSkin`, `!About`, `Play`, `PlayLoop`, `PlayStop` |

## Programs

A skin that starts a program gets the app that does the same: browsers, players and chats by their name, and the phone's own calculator, mail, calendar, music, gallery and files. The control panel, `ms-settings:` and the task manager open the page of Android's settings that fits. Addresses open in the app for them, folders and files on the phone too. The log says when the phone has nothing for it. From the home screen, Android wants **Settings > Live wallpaper > Open apps from it** allowed.

## What doesn't work

| | Why |
|---|---|
| **Lua scripts** (`Script`) | Not planned |
| **Other plugins** | They are Windows programs |
| **Process, and single programs in AdvancedCPU, PerfMon and UsageMonitor** | Android hides other apps' processes |
| **Registry, RecycleManager, RunCommand, WindowMessage, ResMon, iTunes, CoreTemp, SpeedFan** | Android has nothing like it, or apps can't reach it |
| **Lyrics in NowPlaying** | Players don't tell Android. The same goes for the year, genre, rating, file and shuffle with many of them |
| **Blur, `!Draggable`, `!ClickThrough`, `!SnapEdges`, `!KeepOnScreen`, `!TrayMenu`** | Wallpapers and widgets have no windows. These do nothing, and the log says so in debug mode |
| **In widgets:** faster than once a second, dragging | See [Widgets](https://github.com/MikeLBN/drizzle/wiki/Widgets) |
