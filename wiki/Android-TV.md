Drizzle works with a remote. It was tested only in an automatic test so far, not on a real TV.

- **Arrows** go from skin to skin
- **OK** opens the skin's menu, which also has **Move**, **Click** and **Size**
- The buttons disappear after a while. Any key brings them back

## As a screensaver

Most TVs have no live wallpapers, but a screensaver: the TV's settings > **Screen saver** > **Drizzle**.

Many Google TVs hide that choice. Then set it once from a computer, with [adb](https://developer.android.com/tools/adb):

```
adb shell settings put secure screensaver_components app.drizzle/.ui.Saver
```
