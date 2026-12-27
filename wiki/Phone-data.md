Rainmeter's measures know what a PC has. For what only a phone has, Drizzle has a plugin of its own:

```ini
[MeasureAlarm]
Measure=Plugin
Plugin=Android
AndroidType=NextAlarm

[Alarm]
Meter=String
MeasureName=MeasureAlarm
Text=Next alarm: %1
```

`AndroidType` picks the value. Each has a number, and most have a text too, as with other measures. `MinValue` and `MaxValue` are set to what is usual, so bars, lines and gauges work, and you can set your own.

- **What a phone doesn't tell** shows as a dash (–), like in all measures. No phone has everything
- **On and off** are the numbers 1 and 0, so `IfCondition=MeasureVpn = 1` works
- **Empty** is an empty text, like when no alarm is set. `Substitute` can put something else there

<img src="https://raw.githubusercontent.com/MikeLBN/drizzle/main/wiki/images/phone.webp" width="334" alt="The skin Phone: the next alarm, the battery, the sound and the mobile network">

The skin **Phone** in the suite Drizzle uses it. In the list of skins, open its editor to see how.

## The battery

| AndroidType | | Like |
|---|---|---|
| `BatteryTemperature` | Degrees Celsius | 31.5 |
| `BatteryVoltage` | Volts | 4.12 |
| `BatteryCurrent` | Milliamperes, less than 0 while it empties | -320 |
| `BatteryPower` | Watts, less than 0 while it empties | -1.3 |
| `BatteryCharge` | Milliampere hours in it now | 3180 |
| `BatteryCycles` | How often it was charged (Android 14 and newer) | 112 |
| `BatteryHealth` | `Good`, `Too hot`, `Too cold`, `Dead`, `Too much voltage` or `Failure`. 1 when good | Good |
| `BatteryStatus` | `Discharging` (0), `Not charging` (1), `Charging` (2) or `Full` (3) | Charging |
| `BatteryPlug` | `None` (0), `Charger` (1), `USB` (2), `Wireless` (3) or `Dock` (4) | USB |
| `BatteryTechnology` |  | Li-ion |
| `TimeToFull` | Hours and minutes. The number is seconds. Empty while it doesn't charge | 1:15 |
| `TimeToEmpty` | Android's own guess (Android 12 and newer). Empty while it's plugged in | 18:40 |
| `PowerSave` | Battery saver, `On` or `Off` | Off |

## The next alarm

| AndroidType | | Like |
|---|---|---|
| `NextAlarm` | The time, with the day when it isn't today. The number is a time stamp for the measure `Time`. Empty when none is set | Mon 07:30 |
| `NextAlarmIn` | Hours and minutes until then. The number is seconds | 8:15 |

## Sound

| AndroidType | | Like |
|---|---|---|
| `Ringer` | `Silent` (0), `Vibrate` (1) or `Ring` (2) | Ring |
| `DoNotDisturb` | `On` or `Off` | Off |
| `VolumeMedia` | Percent, as are all volumes. 0 while muted | 60 |
| `VolumeRing` |  | 70 |
| `VolumeNotification` |  | 50 |
| `VolumeAlarm` |  | 80 |
| `VolumeCall` |  | 40 |
| `Headphones` | The name of what is connected, by cable, USB or Bluetooth. Empty without any | Buds |
| `MicrophoneMuted` | `Yes` or `No` | No |

## Networks

| AndroidType | | Like |
|---|---|---|
| `Network` | `Wi-Fi`, `Mobile data`, `Ethernet`, `Bluetooth`, `Online` or `Offline` (0) | Wi-Fi |
| `Metered` | Whether data costs something, `Yes` or `No` | No |
| `Vpn` | `On` or `Off` | Off |
| `AirplaneMode` | `On` or `Off` | Off |
| `WifiOn` | `On` or `Off`, also while it isn't connected | On |
| `WifiSpeed` | Megabits per second of the connection | 866 |
| `WifiBand` | `2.4 GHz`, `5 GHz` or `6 GHz` | 5 GHz |
| `WifiSignal` | dBm. For percent there is Rainmeter's `WiFiStatus` | -52 |
| `MobileType` | `2G` to `5G` (Android 13 and newer). Many networks report 4G while the phone shows 5G | 4G |
| `MobileSignal` | Percent, in steps of 25 as the bars at the top of the screen | 75 |
| `MobileSignalDbm` | dBm (Android 10 and newer) | -97 |
| `Operator` | The mobile network's name. Empty without one | Orange |
| `Roaming` | `Yes` or `No` | No |
| `MobileReceived` | Bytes of mobile data since the phone started | 52428800 |
| `MobileSent` | The same, sent | 7340032 |

## Radios and light

| AndroidType | | Like |
|---|---|---|
| `BluetoothOn` | `On` or `Off` | On |
| `BluetoothDevices` | Their names. The number says how many. Headphones, headsets and hearing aids count. **Needs a permission** | Buds |
| `NfcOn` | `On` or `Off` | On |
| `LocationOn` | `On` or `Off`. The place itself isn't there | On |
| `Flashlight` | `On` or `Off` | Off |

## Heat

| AndroidType | | Like |
|---|---|---|
| `ThermalStatus` | `Normal` (0), `Light`, `Moderate`, `Severe`, `Critical`, `Emergency` or `Shutdown` (6) (Android 10 and newer) | Normal |
| `ThermalHeadroom` | How near it is to slowing down: 1 is there (Android 11 and newer) | 0.42 |

## The screen

| AndroidType | | Like |
|---|---|---|
| `ScreenWidth` | The whole screen in its own pixels, also in a widget | 1080 |
| `ScreenHeight` |  | 2400 |
| `ScreenDpi` |  | 420 |
| `RefreshRate` | Hertz, as it is now | 120 |
| `Orientation` | `Vertical` (0) or `Horizontal` (1) | Vertical |
| `DarkMode` | `On` or `Off` | On |
| `AutoBrightness` | `On` or `Off`. For the brightness there is Rainmeter's `Backlight` | On |
| `AutoRotate` | `On` or `Off` | Off |
| `ScreenTimeout` | Seconds until the screen turns off | 60 |
| `FontScale` | The font size in Android's settings, 1 is normal | 1.15 |

## Sensors

| AndroidType | | Like |
|---|---|---|
| `Light` | Lux around the phone | 240 |
| `Pressure` | Air pressure in hPa | 1013.2 |
| `Temperature` | Of the air, in degrees Celsius. Very few phones have it | 21.5 |
| `Humidity` | Percent. Very few phones have it | 44 |
| `Compass` | `N`, `NE` and so on. The number is degrees | SW |
| `TiltX` | Degrees, less than 0 to the left | -12.5 |
| `TiltY` | Degrees, 90 is upright | 48.2 |
| `Near` | Whether something covers the front, `Yes` or `No` | No |
| `Steps` | Since the phone started. **Needs a permission** | 18230 |
| `StepsToday` | Counted from the first time a skin shows it on this day. **Needs a permission** | 5120 |

## The device

| AndroidType | | Like |
|---|---|---|
| `Manufacturer` |  | Google |
| `Model` |  | Pixel 9 |
| `DeviceName` | The name in Android's settings | My phone |
| `AndroidVersion` |  | 16 |
| `ApiLevel` |  | 36 |
| `SecurityPatch` |  | 2026-12-05 |
| `Build` |  | BP4A.251205.006 |
| `Chip` |  | Google Tensor G4 |
| `Cores` |  | 8 |
| `Kernel` |  | 6.1.99-android14-11 |
| `Language` |  | English |
| `Country` |  | Poland |

## Apps

| AndroidType | | Like |
|---|---|---|
| `AppName` | The name of the app in `App`. The number is 1 when the phone has it, and without it the text is empty | YouTube |
| `AppIcon` | Its icon, as a picture for an Image meter with `MeasureName` | |

`App` takes a package, a name, or what the app is for: `Phone`, `Messages`, `Browser`, `Camera`, `Mail`, `Maps`, `Calendar`, `Music`, `Gallery`, `Clock`, `Calculator` or `Settings`. That is the app you use for it, so a skin works on any phone:

```ini
[MeasureIcon]
Measure=Plugin
Plugin=Android
AndroidType=AppIcon
App=Browser
UpdateDivider=60

[Icon]
Meter=Image
MeasureName=MeasureIcon
W=50
H=50
LeftMouseUpAction=[!Android App Browser]
```

The time of the alarm in a format of your own:

```ini
[MeasureAlarmTime]
Measure=Time
TimeStamp=[MeasureAlarm:]
Format=%A, %H:%M
DynamicVariables=1
```

## Permissions

Drizzle asks only when a skin uses one of these, and only once. Later you find them in **Settings**.

| | |
|---|---|
| **Steps:** `Steps`, `StepsToday` | Android calls it physical activity (Android 10 and newer) |
| **Bluetooth devices:** `BluetoothDevices` | Android calls it nearby devices (Android 12 and newer) |

## Having the phone do something

`!Android` does what an app may do on a phone. It works in every action:

```ini
LeftMouseUpAction=[!Android Flashlight Toggle]
RightMouseUpAction=[!Android Settings Battery]
```

The same words can go to a measure with `Plugin=Android`: `[!CommandMeasure MeasureLight "Flashlight Toggle"][!UpdateMeasure MeasureLight]`. Texts with spaces need quotes.

| `!Android` | | |
|---|---|---|
| `Flashlight` | `On`, `Off`, `Toggle`, or how bright in percent on phones that can (Android 13 and newer) |  |
| `VolumeMedia`, `VolumeRing`, `VolumeNotification`, `VolumeAlarm`, `VolumeCall` | Percent like `50`, a step like `+5` or `-5`, or `Mute`, `Unmute`, `Toggle` | Muting the ringer or notifications: **Do Not Disturb access** |
| `Ringer` | `Ring`, `Vibrate`, `Silent`, or `Toggle` between the first two | `Silent`: **Do Not Disturb access** |
| `DoNotDisturb` | `On`, `Off`, `Toggle`, `Alarms` (only alarms) or `Silence` | **Do Not Disturb access** |
| `Brightness` | Percent, a step like `+10`, or `Auto` | **Backlight** in Settings |
| `AutoBrightness`, `AutoRotate` | `On`, `Off` or `Toggle` | **Backlight** in Settings |
| `ScreenTimeout` | Seconds, like `120` | **Backlight** in Settings |
| `Vibrate` | Milliseconds, 50 if there is no number |  |
| `Message` | Shows a text for a moment: `[!Android Message "Tea is ready"]` |  |
| `Notify` | Sends a notification: `[!Android Notify "Tea" "It is ready"]`. A third value is a name. See [below](#notifications) | **Notifications** in Settings |
| `NotifyClear` | Takes back the skin's notification with a name, or all of the skin's: `[!Android NotifyClear "Tea"]` |  |
| `Speak` | Says a text. Without one, it stops |  |
| `App` | Opens an app by its name, its package or what it is for, as in `App=`: `[!Android App "YouTube Music"]` |  |
| `PickApp` | Shows the phone's apps. The one you pick is written into a variable of the skin: `[!Android PickApp App1]` |  |
| `Settings` | Opens Android's settings, or a page: `Wifi`, `Internet`, `Bluetooth`, `Mobile`, `DataUsage`, `Hotspot`, `Vpn`, `Nfc`, `Location`, `AirplaneMode`, `Sound`, `Volume`, `DoNotDisturb`, `Display`, `DarkMode`, `NightLight`, `Battery`, `Storage`, `Apps`, `Date`, `Language`, `Keyboard`, `Accessibility`, `Security`, `Accounts`, `Cast`, `Screensaver`, `Developer`, `About`. `Drizzle` opens Drizzle's own, at what skins may use |  |
| `Wifi`, `Bluetooth`, `Internet`, `Nfc`, `Location`, `AirplaneMode`, `Hotspot`, `PowerSave`, `DarkMode`, `Vpn` | Opens the switch for it. Android lets only the user turn these on and off |  |
| `Alarm` | Sets one: `[!Android Alarm 7:30 "Get up"]`. Without a time, it shows the alarms |  |
| `Timer` | Seconds or minutes, and a name: `[!Android Timer 300 Tea]`, `[!Android Timer 5:00 Tea]`. Without, it shows the timers |  |
| `Camera` | Opens it. `Video` for videos |  |
| `Dial` | Opens the phone with a number in it, without calling |  |
| `Sms` | Opens a message to a number, with a text if there is one, without sending |  |
| `Map`, `Search` | A place on the map, or words on the web |  |
| `Share` | Hands a text to an app you pick |  |
| `Assistant`, `Home` | The assistant, or the home screen |  |

The last column is what Android has to allow first. A tap on something that needs it opens the right page, and the log says what is missing or what a phone refused. When a tap can't work, like the flashlight on a phone without one, a short message says why. From the home screen, whatever opens another app wants **Settings > Live wallpaper > Open apps from it**.

### Notifications

```ini
[MeasureLow]
Measure=Plugin
Plugin=PowerPlugin
PowerState=Percent
IfCondition=MeasureLow < 20
IfTrueAction=[!Android Notify "Battery" "Only [MeasureLow]% left" "low"]
IfFalseAction=[!Android NotifyClear "low"]
```

- **Values:** a title, a text and a name. With only one value, it is the text, and the skin's name is the title
- **One for each name:** a new one takes the place of the skin's last one with the same name, or without a name. Different names stand side by side, up to 8 for a skin
- **Repeating:** the same words again make no sound, and don't bring back what you swiped away, until the skin has said something else or nothing for 5 minutes. New words in one that still shows make a sound every 30 seconds at most
- **From everywhere:** on the wallpaper and in widgets, from taps and from actions like `IfTrueAction`. A widget that updates once a minute sends once a minute
- **A tap** on it opens Drizzle

From Android 13 on, Drizzle needs your permission. It asks when a skin sends its first one, and until then the log has one line about it. Android's settings for Drizzle's notifications call them **From skins**, where you can turn off their sound.

## Battery use

Nothing runs before a skin asks for it. Sensors, the flashlight and Bluetooth stop 10 seconds after the last skin asked, also when the screen goes off. Give values that change slowly an `UpdateDivider`.

## In Rainmeter on Windows

Windows has no `Android` plugin. Rainmeter writes that into its log, the measure stays 0 or empty, and the rest of the skin works. A skin for both can hide those parts there:

```ini
[MeasureIsPhone]
Measure=Plugin
Plugin=Android
AndroidType=ApiLevel
IfCondition=MeasureIsPhone > 0
IfTrueAction=[!ShowMeterGroup Phone]
```

## What isn't there

Your place, calendar, messages, calls, contacts, the notifications of other apps and the apps you use. A skin can send what it knows to the web, so these stay out. A skin can ask for one app by name, not for a list of them: only you see that, in `PickApp`.
