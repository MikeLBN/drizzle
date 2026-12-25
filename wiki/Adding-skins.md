## Packages

On **Home** or in **Skins**, tap **Install** and pick a `.rmskin`, or a `.zip` with skin folders. You see what is in it before anything is installed, and can leave parts out. You can also open a `.rmskin` from your browser or file manager.

- If a suite is there already, a `.rmskin` replaces it. The old one goes to `@Backup`, and variables stay where the package asks for that
- Plugins in a package are Windows programs and are left out

## Folders

The folder in the app is always there. **Skins > Folders > Add a folder** adds more, from anywhere on the phone or an SD card. Pick a folder with suites in it, like Rainmeter's own `Skins` folder, or a single suite.

- Skins in added folders stay there, so you can edit them with other apps or from a computer
- After changing files outside Drizzle, tap **Folders > Read again**
- The same suite can be in two folders
- If a folder is gone, like on a card you took out, its skins leave the screen and come back with it
- Removing a folder from the list deletes nothing

Android asks for access to files when you add the first one. Installing packages doesn't need it.

## Copying your skins from Windows

1. On the computer, find `Documents\Rainmeter\Skins`.
2. Copy it, or the suites you want, to the phone with a USB cable.
3. In Drizzle: **Skins > Folders > Add a folder**, and pick the folder you copied.

## Fonts

Drizzle looks for a font as Rainmeter does: installed fonts first, then the suite's `@Resources\Fonts`, then `LocalFont`. If it is nowhere, the skin shows in Selawik, Microsoft's open font with the widths of Segoe UI.

- **For all skins:** on **Home**, tap **Install** below the fonts and pick files, or a `.zip` with fonts in it. They count as installed, as in Windows. Tap the number of fonts to see or remove them
- **For one suite:** load the skin, open its **⋮** in **Skins**. It names the missing fonts, and **Add the font** copies one into the suite
- **For all skins:** **Settings > Fonts folder**. The fonts in that folder count as installed, like those in `C:\Windows\Fonts`

`.ttf`, `.otf`, `.ttc` and variable fonts work. Old `.fon` and Type 1 fonts don't. Check a font's license before you copy it from Windows.
