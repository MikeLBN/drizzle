<img src="https://raw.githubusercontent.com/MikeLBN/drizzle/main/wiki/images/tv.webp" width="520" alt="Drizzle on a TV">

Drizzle works with a remote. It was tested only in an automatic test so far, not on a real TV.

- **Arrows** go from skin to skin
- **OK** opens the skin's menu, which also has **Move**, **Click** and **Size**
- After a while only the skins are left, as big as the screen. Any key brings the rest back
- TVs have no home screen widgets

## A slideshow of your pictures

1. Put the pictures in a folder on the TV, or on a USB stick.
2. In Drizzle: **Background > Slideshow**, and allow access to photos.
3. Open the folder and press **Use**.

Without pictures of your own, take **Background > Landscapes** and set **Change**.

Either runs behind the skins, also in the screensaver. For pictures alone, load an empty layout: **Layouts > New empty layout**.

## As a screensaver

Most TVs have no live wallpapers, but a screensaver: the TV's settings > **Screen saver** > **Drizzle**.

Many Google TVs hide that choice. Then set it once from a computer, with [adb](https://developer.android.com/tools/adb):

```
adb shell settings put secure screensaver_components app.drizzle/.ui.Saver
```
