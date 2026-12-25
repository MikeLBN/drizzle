Checked against Drizzle 1.0.95. In **Skins**, a yellow triangle marks what doesn't work, and the details of a skin say why.

## Skin files

UTF-16, UTF-8 and Windows-1252, `@Include`, `@Resources`, `@Inherit`, `MeterStyle`, variables, section and nested variables, `DynamicVariables`, `UpdateDivider`, formulas, `Substitute` and `RegExpSubstitute`, `IfCondition`, `IfMatch`, `IfAboveAction` and the rest, `OnRefreshAction`, `OnUpdateAction` and `OnChangeAction`.

## Meters

String, Image, Bar, Line, Histogram, Shape, Roundline, Rotator, Bitmap, Button and TextEdit. With containers, transformations, gradients, bevels, masks and inline settings.

## Measures

| | |
|---|---|
| **Work** | Calc, String, Time, Uptime, Loop, CPU, PhysicalMemory, SwapMemory, VirtualMemory, NetIn, NetOut, NetTotal, FreeDiskSpace, SysInfo, WebParser, NowPlaying, MediaKey |
| **Only in Drizzle** | [Android](https://github.com/MikeLBN/drizzle/wiki/Phone-data): what a phone knows and Windows doesn't, like the next alarm |
| **Plugins that work** | ActionTimer, FolderInfo, InputText, Ping, Power, Quote, UsageMonitor (processor and network), WiFiStatus (`SSID` and `Quality`), Win7Audio |

The plugins are part of Drizzle. The DLLs themselves can't run.

## What is different

| | |
|---|---|
| **CPU** | Worked out from the idle time of the cores. A phone without those counters gets an estimate from the clock speed, shown with `~` |
| **NetIn, NetOut** | All traffic of the phone: Wi-Fi, mobile data and cable |
| **NowPlaying** | Shows whichever app is playing, whatever `PlayerName` says. Skins for WebNowPlaying and MediaPlayer work the same way |
| **MediaKey** | Controls whichever app is playing, and the phone's media volume. With **Music info** on in Settings, the player gets it directly. The log says where each press went. `!SendKey` does the same for the media keys, and nothing for others |
| **WebParser** | Runs only while the skin shows, and loads a page at most every 15 seconds. Pages can have 8 MB |
| **Drive speeds** | Android hides them on most phones |

`–` means that the phone doesn't tell the value. Drizzle never makes up a number.

## Bangs

| | |
|---|---|
| **Skins** | `!Refresh`, `!RefreshApp`, `!Update`, `!Redraw`, `!Show`, `!Hide`, `!Toggle`, `!Move`, `!ZPos`, `!SetTransparency`, `!SetWindowPosition`, `!ActivateConfig`, `!DeactivateConfig`, `!ToggleConfig` |
| **Meters, measures, groups** | show, hide, toggle, enable, disable, pause, update, `!MoveMeter`, `!SetOption`, `!SetVariable`, `!CommandMeasure`, mouse actions |
| **Other** | `!WriteKeyValue`, `!Delay`, `!Log`, `!LoadLayout`, `!SetWallpaper`, `!SetClip`, `!EditSkin`, `!About`, `Play`, `PlayLoop`, `PlayStop` |

## What doesn't work

| | Why |
|---|---|
| **Lua scripts** (`Script`) | Not planned |
| **Other plugins** | They are Windows programs |
| **AudioLevel** | It would need the microphone permission |
| **Process, AdvancedCPU, PerfMon** | Android hides other apps' processes |
| **Registry, RecycleManager, RunCommand, WindowMessage, ResMon, iTunes, CoreTemp, SpeedFan** | Android has nothing like it, or apps can't reach it |
| **Lyrics in NowPlaying** | Players don't tell Android. The same goes for the year, genre, rating, file and shuffle with many of them |
| **Blur, `!Draggable`, `!ClickThrough`, `!SnapEdges`, `!KeepOnScreen`, `!TrayMenu`** | Wallpapers and widgets have no windows. These do nothing and cause no error |
| **In widgets:** faster than once a second, dragging | See [Widgets](https://github.com/MikeLBN/drizzle/wiki/Widgets) |
