A browser on a PC in the same network can edit the skins on the phone, with a picture of the skin and its log next to the text. The PC needs nothing installed. It is tried with Firefox.

<img src="https://raw.githubusercontent.com/MikeLBN/drizzle/main/wiki/images/pc.webp" width="800" alt="The page in Firefox: the files on the left, the skin's text in the middle, its picture, files and log on the right">

## Turning it on

1. Tap **PC editor** at the top of the start page. That turns it on, and the button is lit as long as it stays on
2. Open the address that shows there in the browser on the PC
3. Type the code from the phone

**Turn off** ends it. **Settings**, **PC editor** opens the same page. It also ends by itself after 30 minutes without the PC.

<img src="https://raw.githubusercontent.com/MikeLBN/drizzle/main/wiki/images/pc-phone.webp" width="260" alt="The page on the phone, with the address and the code">

## Editing

- The files of all skins folders are on the left. **Ctrl+S** or **Save** writes the file to the phone and refreshes the skins there, on the wallpaper and in widgets too
- A dot marks the folders with skins that are in use, and under each of their files it says where, like **On the wallpaper** or **In a widget with Battery**. **Active** above the list shows only these. What you load or unload on the phone shows here within seconds
- The picture shows the skin as the phone draws it, once a second. The skin doesn't have to be on the screen for it
- The picture runs a copy of the skin that can't change anything: taps, `!WriteKeyValue` and `!CommandMeasure` do nothing in it
- **Refresh** on the picture starts the skin in it over from its saved files, like Rainmeter's Refresh, and empties its log first. It is only the page's own copy: a skin that is loaded on the phone refreshes when you save
- The mouse wheel zooms into the picture where the pointer is, dragging moves it, and a double-click shows all of it again. **+**, **−** and **Fit** do the same. The phone draws the skin bigger for it, so it stays sharp. Only a large skin gets blurry when it is very close
- Under the picture are the files of the skin's folder, with small pictures and with fonts in their own letters. The path above them leads to the other folders. A click opens a text file in the editor, and shows a picture larger
- The log shows what is wrong with this skin. A click on a line goes to its section
- **New file** makes a file, and the folders on the way to it. A new `.ini` starts as a small skin that works
- **Font** shows every font the skin can use, each in its own letters as the phone draws them, those of the suite first. The headings fold, and the phone's own fonts start folded. The top says what a click changes, see [below](#what-gets-changed). **Ctrl+Z** takes it back
- Files keep their encoding. If a file was changed on the phone meanwhile, Drizzle asks before it saves over it
- The arrow next to a line number folds that section, a click on it again unfolds it. **Fold all** and **Unfold all** do it for the whole file, **Ctrl+Shift+[** and **Ctrl+Shift+]** for the section you are in. The header says how many lines are folded
- What is folded stays part of the file: it is saved, and copied or cut with a selection that goes over it. A click in the log unfolds the section it goes to. So does the search of a browser that can look into hidden text, like Firefox from version 139
- **Colors** switches between the page's own colors and RainLexer's dark and light ones

<img src="https://raw.githubusercontent.com/MikeLBN/drizzle/main/wiki/images/pc-fonts.webp" width="800" alt="The fonts to choose from, over the text of a skin">

## Colors in the text

<img src="https://raw.githubusercontent.com/MikeLBN/drizzle/main/wiki/images/pc-color.webp" width="800" alt="The color picker over the file with the colors of a suite">

Each color has a line under it and a patch at the end of the row, in the order they stand there. A click on a patch opens the picker, and **Use** writes the color the way it was written, like `255,128,0` or `FF8000`. The transparency is only written if it was there or if you change it. **Ctrl+Z** takes it back in one step.

- **Color** next to **Font** opens it for the color at the caret, also for an option that is still empty, like `FontColor=`
- A round patch is a color from a variable, like `FontColor=#Text#`. **Go to Text** in the picker leads to the place where the variable is set, also in an included file
- Colors in inline settings, shapes, gradients and bangs like `!SetOption` and `!SetVariable` have patches too
- In `[Variables]` a value gets a patch if a color option uses it, or if it can hardly be anything else
- Colors with a formula in them get none
- The picker offers the colors that the open files and the skin have already

## What gets changed

<img src="https://raw.githubusercontent.com/MikeLBN/drizzle/main/wiki/images/pc-choice.webp" width="800" alt="The color picker for a variable, with the choice to change it everywhere or only here">

Font and Color both say what they change, like "FontColor in [Label]". Where more than one thing makes sense, you choose:

- **A variable**, like `FontColor=#Text#`, changes everywhere it's used, or only here. If it's set in an included file, or by way of another variable, that file opens next to yours. It isn't saved until you save it
- **A transparency of its own**, like `#Color#,#Opacity#`, stays as it is unless you move the transparency. The picker says what it replaces then
- **On an inline setting** for something else, like `InlineSetting2=Size | 12`, a new one with the next free number is offered. `InlineSetting4=None` and empty ones are filled
- **On any other line of a meter**, what that meter has already is offered, also from its `MeterStyle`, and a new option for it
- **Anywhere else** only the name or the color is written, where the caret is. No line is added by itself

## Rainmeter's manual

<img src="https://raw.githubusercontent.com/MikeLBN/drizzle/main/wiki/images/pc-manual.webp" width="800" alt="The manual's part about a bang, over the text of a skin">

Rest the mouse on an option, a type of measure or meter, a bang or a built-in variable. If Rainmeter's manual explains it, a small **?** shows above the word. A click on it opens that part right there, with a link to the full page. **F1** does the same for the word at the caret, and **Esc** closes it.

- It goes by the section: `Format` in a Time measure is something else than in an Uptime measure
- There is no **?** where the place isn't sure, like for an option in a style that means different things in different meters
- `!Android`, `Plugin=Android` and `DrizzleIgnore` are Drizzle's own and lead to this wiki
- The phone loads the page from docs.rainmeter.net when you click, and keeps it for 30 days, so the first look at each page needs the internet
- The text is Rainmeter's documentation, [CC BY-NC-SA 3.0](https://creativecommons.org/licenses/by-nc-sa/3.0/)

## Two files at once

<img src="https://raw.githubusercontent.com/MikeLBN/drizzle/main/wiki/images/pc-two.webp" width="800" alt="A skin and the file it includes next to each other, with one picture for both">

- Over the text of a skin stand the files it includes, also those that come in through another one. A click opens the file next to the skin
- Over the text of an included file stand the skins that use it
- In the list on the left, the small button at the end of a line opens that file next to the other one. **Ctrl** and a click does the same
- The browser's tab has the name of the file you are in, like **Drizzle - Clock.ini**
- Each file has its own **Save**, and a dot in front of its name while it isn't saved. **Ctrl+S** saves the one you are typing in
- The picture shows the skin, whichever of the two you save. With two skins open it shows the one you clicked last

## Download

**Download** makes a `.rmskin` package of the skin that shows in the picture. Drizzle and Rainmeter can install it.

- **Only** the skin: its folder, the suite's `@Resources`, and what else it includes or shows from other folders. Installed, it is added to what is there of the suite
- **All of** the suite. Installed, it takes the place of the old one, which goes to `@Backup`

Skins can hold private things, like your city or a key. Look before you share a package.

## Upload

**Upload** takes several files at once, and you can also drop files and folders onto the page.

- **`.rmskin` and `.zip`** are installed as in the app. First you see what is in the package and what it takes the place of, and you choose what goes in. Plugins stay out
- **Other files and folders** go into a skins folder. The page suggests one, or takes the folder you dropped them on, on the left or the one that shows under the picture. It says which files would take the place of yours before anything is written, and leaves out kinds that skins don't use

## Who can get in

- It is off until you turn it on, and only a browser that typed the code gets in. The code is new each time. Five wrong tries turn it off
- It gives only files in the skins folders, and only kinds that skins use. Of others only the name and size show
- Other websites that are open in the same browser can't reach it
- The page comes from the phone, and the browser loads nothing from the internet. When you open a part of the manual, the phone loads that page from docs.rainmeter.net, only then and only from there
- **It isn't encrypted.** Someone in the same network with the right tools could read what goes between the PC and the phone, the code too. Use it at home, not in a café or a hotel
- It only answers over Wi-Fi, a cable or the phone's own hotspot, never over the mobile network

## When the PC can't open it

- The phone and the PC have to be in the same network. Guest networks often keep devices apart
- A VPN on the phone or the PC can be in the way
