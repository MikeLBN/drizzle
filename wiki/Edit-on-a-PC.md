A browser on a PC in the same network can edit the skins on the phone, with a picture of the skin and its log next to the text. The PC needs nothing installed. It is tried with Firefox.

<img src="https://raw.githubusercontent.com/MikeLBN/drizzle/main/wiki/images/pc.webp" width="800" alt="The page in Firefox: the files on the left, the skin's text in the middle, its picture and log on the right">

## Turning it on

1. Tap **Settings**, **Edit on a PC**, **Turn on**
2. Open the address that shows there in the browser on the PC
3. Type the code from the phone

**Turn off** ends it. It also ends by itself after 30 minutes without the PC.

<img src="https://raw.githubusercontent.com/MikeLBN/drizzle/main/wiki/images/pc-phone.webp" width="260" alt="The page on the phone, with the address and the code">

## Editing

- The files of all skins folders are on the left. **Ctrl+S** or **Save** writes the file to the phone and refreshes the skins there, on the wallpaper and in widgets too
- The picture shows the skin as the phone draws it, once a second. The skin doesn't have to be on the screen for it
- The picture runs a copy of the skin that can't change anything: taps, `!WriteKeyValue` and `!CommandMeasure` do nothing in it
- The log shows what is wrong with this skin. A click on a line goes to its section
- **New file** makes a file, and the folders on the way to it. A new `.ini` starts as a small skin that works
- **Add a file** puts a picture, a font or a sound on the phone, best in the suite's `@Resources`
- Files keep their encoding. If a file was changed on the phone meanwhile, Drizzle asks before it saves over it
- **Colors** switches between RainLexer's dark and light colors

## Who can get in

- It is off until you turn it on, and only a browser that typed the code gets in. The code is new each time. Five wrong tries turn it off
- It gives only files in the skins folders, and only kinds that skins use
- Other websites that are open in the same browser can't reach it
- The page comes from the phone and loads nothing from the internet
- **It isn't encrypted.** Someone in the same network with the right tools could read what goes between the PC and the phone, the code too. Use it at home, not in a café or a hotel
- It only answers over Wi-Fi, a cable or the phone's own hotspot, never over the mobile network

## When the PC can't open it

- The phone and the PC have to be in the same network. Guest networks often keep devices apart
- A VPN on the phone or the PC can be in the way
