// Drizzle, GPL v2.
package app.drizzle.ui;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.SharedPreferences;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.AlarmClock;
import android.provider.MediaStore;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.speech.tts.TextToSpeech;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What a skin can have the phone do: [!Android Flashlight Toggle], or the same words sent to a measure with Plugin=Android.
 * Only what Android lets every app do. What it keeps for itself, like turning Wi-Fi on, opens the switch for it instead.
 */
final class Actions {
    private Actions() {}

    private static final Map<String, Integer> VOLUMES = Map.of("volumemedia", AudioManager.STREAM_MUSIC, "volumering", AudioManager.STREAM_RING, "volumenotification", AudioManager.STREAM_NOTIFICATION,
            "volumealarm", AudioManager.STREAM_ALARM, "volumecall", AudioManager.STREAM_VOICE_CALL);
    /** Android's pages, by the words after Settings. */
    private static final Map<String, String> PAGES = new java.util.HashMap<>();
    static {
        String all = "wifi WIFI_SETTINGS internet panel.action.INTERNET_CONNECTIVITY bluetooth BLUETOOTH_SETTINGS nfc NFC_SETTINGS location LOCATION_SOURCE_SETTINGS airplanemode AIRPLANE_MODE_SETTINGS mobile DATA_ROAMING_SETTINGS "
                + "datausage DATA_USAGE_SETTINGS vpn VPN_SETTINGS hotspot WIRELESS_SETTINGS sound SOUND_SETTINGS volume panel.action.VOLUME donotdisturb ZEN_MODE_SETTINGS display DISPLAY_SETTINGS darkmode DARK_THEME_SETTINGS "
                + "nightlight NIGHT_DISPLAY_SETTINGS battery BATTERY_SAVER_SETTINGS powersave BATTERY_SAVER_SETTINGS storage INTERNAL_STORAGE_SETTINGS apps APPLICATION_SETTINGS date DATE_SETTINGS language LOCALE_SETTINGS keyboard INPUT_METHOD_SETTINGS "
                + "accessibility ACCESSIBILITY_SETTINGS security SECURITY_SETTINGS accounts SYNC_SETTINGS cast CAST_SETTINGS screensaver DREAM_SETTINGS developer APPLICATION_DEVELOPMENT_SETTINGS about DEVICE_INFO_SETTINGS";
        String[] w = all.split(" ");
        for (int i = 0; i < w.length; i += 2) PAGES.put(w[i], "android.settings." + w[i + 1]);
    }

    static final class Wrong extends RuntimeException { Wrong(String s) { super(s); } }

    static void run(Desktop d, app.drizzle.engine.Skin skin, String from, List<String> words) {
        if (words.isEmpty() || words.get(0).trim().isEmpty()) { d.log.error(from, "!Android: It needs to know what to do, like Flashlight"); return; }
        String what = words.get(0).trim().toLowerCase(Locale.ROOT), arg = words.size() > 1 ? words.get(1).trim() : "", more = words.size() > 2 ? words.get(2) : "";
        try {
            if (what.equals("pickapp")) {
                if (!arg.matches("\\w+")) throw new Wrong("It needs the name of a variable");
                d.pickApp(skin, arg);
            } else if (what.equals("notify")) notify(d, skin, from, words);
            else if (what.equals("notifyclear")) clear(d, skin, arg);
            else if (!does(d, from, what, arg, more)) d.log.error(from, "!Android: Unknown: " + words.get(0));
            else d.log.debug(from, "!Android " + String.join(" ", words));
        } catch (Wrong e) {
            d.log.error(from, "!Android " + words.get(0) + ": " + e.getMessage());
            // who tapped wants to know why nothing happens
            if (SystemClock.uptimeMillis() - d.root.tapped < 3000) MessageActivity.show(d, e.getMessage());
        }
        catch (CameraAccessException | RuntimeException e) { d.log.warning(from, "!Android " + words.get(0) + ": The phone refused: " + e.getMessage()); }
    }

    /** The words on, off and toggle, or nothing for toggle. */
    private static boolean on(String arg, boolean now) {
        switch (arg.toLowerCase(Locale.ROOT)) {
            case "": case "toggle": return !now;
            case "on": case "1": return true;
            case "off": case "0": return false;
            default: throw new Wrong(arg + " isn't On, Off or Toggle");
        }
    }
    /** "50", or "+5" and "-5" from where it is. */
    private static double number(String arg, double now) {
        try { double v = Double.parseDouble(arg.replace("%", "")); return arg.startsWith("+") || arg.startsWith("-") ? now + v : v; }
        catch (NumberFormatException e) { throw new Wrong((arg.isEmpty() ? "It" : arg) + " needs a number, like 50 or +5"); }
    }
    private static double limit(double v, double low, double high) { return Math.max(low, Math.min(high, v)); }
    private static void open(Desktop d, Intent i, String none) { if (!d.open(i)) throw new Wrong(none); }
    private static void page(Desktop d, String p) { if (!d.open(new Intent(p))) open(d, new Intent(Settings.ACTION_SETTINGS), "This device has no such page"); }

    /** What needs a page of Android's to allow it opens that page, but only right after a tap, so that no skin does it on its own. */
    private static boolean allowed(Desktop d, String from, boolean may, String name, String action, boolean own) {
        if (may) return true;
        d.log.warning(from, "!Android: Android has to allow Drizzle \"" + name + "\" first");
        if (SystemClock.uptimeMillis() - d.root.tapped > 3000) return false;
        if (d.open(own ? new Intent(action, Uri.parse("package:" + d.c.getPackageName())) : new Intent(action))) MessageActivity.show(d, "Allow Drizzle here, then try again");
        return false;
    }
    private static boolean writes(Desktop d, String from) { return allowed(d, from, Settings.System.canWrite(d.c), "Modify system settings", Settings.ACTION_MANAGE_WRITE_SETTINGS, true); }
    private static boolean disturbs(Desktop d, String from) { return allowed(d, from, d.c.getSystemService(NotificationManager.class).isNotificationPolicyAccessGranted(), "Do Not Disturb access", Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS, false); }
    private static void put(Desktop d, String key, int v) { if (!Settings.System.putInt(d.c.getContentResolver(), key, v)) throw new Wrong("Android didn't take it"); }
    private static int get(Desktop d, String key, int or) { return Settings.System.getInt(d.c.getContentResolver(), key, or); }

    private static boolean does(Desktop d, String from, String what, String arg, String more) throws CameraAccessException {
        Integer stream = VOLUMES.get(what);
        if (stream != null) { volume(d, from, stream, arg); return true; }
        switch (what) {
            case "flashlight": flashlight(d, arg); return true;
            case "ringer": ringer(d, from, arg); return true;
            case "donotdisturb": {
                if (!disturbs(d, from)) return true;
                NotificationManager m = d.c.getSystemService(NotificationManager.class);
                int now = m.getCurrentInterruptionFilter();
                int to = arg.equalsIgnoreCase("Alarms") ? NotificationManager.INTERRUPTION_FILTER_ALARMS : arg.equalsIgnoreCase("Silence") ? NotificationManager.INTERRUPTION_FILTER_NONE
                        : on(arg, now != NotificationManager.INTERRUPTION_FILTER_ALL) ? NotificationManager.INTERRUPTION_FILTER_PRIORITY : NotificationManager.INTERRUPTION_FILTER_ALL;
                m.setInterruptionFilter(to);
                return true;
            }
            case "brightness":
                if (!writes(d, from)) return true;
                if (arg.equalsIgnoreCase("Auto")) put(d, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC);
                else d.phone.setBacklight(limit(number(arg, d.phone.backlight()), 0, 100));
                return true;
            case "autobrightness": if (writes(d, from)) put(d, Settings.System.SCREEN_BRIGHTNESS_MODE, on(arg, get(d, Settings.System.SCREEN_BRIGHTNESS_MODE, 0) == 1) ? 1 : 0); return true;
            case "autorotate": if (writes(d, from)) put(d, Settings.System.ACCELEROMETER_ROTATION, on(arg, get(d, Settings.System.ACCELEROMETER_ROTATION, 0) == 1) ? 1 : 0); return true;
            case "screentimeout": if (writes(d, from)) put(d, Settings.System.SCREEN_OFF_TIMEOUT, (int) (1000 * limit(number(arg, get(d, Settings.System.SCREEN_OFF_TIMEOUT, 60000) / 1000.0), 5, 86400))); return true;
            case "vibrate": {
                VibrationEffect e = VibrationEffect.createOneShot((long) limit(arg.isEmpty() ? 50 : number(arg, 0), 1, 2000), VibrationEffect.DEFAULT_AMPLITUDE);
                // the usual kind is dropped while Drizzle isn't in front
                if (Build.VERSION.SDK_INT >= 33) d.c.getSystemService(Vibrator.class).vibrate(e, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_PHYSICAL_EMULATION));
                else d.c.getSystemService(Vibrator.class).vibrate(e);
                return true;
            }
            case "message": if (!MessageActivity.show(d, arg)) throw new Wrong("Android didn't show it"); return true;
            case "speak": speak(d, arg); return true;
            case "settings": {
                String k = arg.toLowerCase(Locale.ROOT).replaceAll("[ _-]", "");
                if (k.isEmpty()) { page(d, Settings.ACTION_SETTINGS); return true; }
                if (k.equals("drizzle")) { d.open(new Intent(d.c, SettingsActivity.class).putExtra("permissions", true)); return true; }
                if (!PAGES.containsKey(k)) throw new Wrong("There is no page " + arg);
                page(d, PAGES.get(k));
                return true;
            }
            // Android keeps these for the user, so the page or the panel with the switch comes up
            case "wifi": case "bluetooth": case "nfc": case "location": case "airplanemode": case "powersave": case "darkmode": case "vpn": case "internet": case "hotspot":
                page(d, Build.VERSION.SDK_INT >= 29 && what.equals("wifi") ? Settings.Panel.ACTION_WIFI : Build.VERSION.SDK_INT >= 29 && what.equals("nfc") ? Settings.Panel.ACTION_NFC : PAGES.get(what));
                return true;
            case "app": {
                if (arg.isEmpty()) throw new Wrong("It needs the name of an app");
                app.drizzle.phone.Apps.One o = app.drizzle.phone.Apps.find(d.c, arg);
                if (o == null) throw new Wrong("There is no app " + arg);
                open(d, o.start(), "Android didn't open it");
                return true;
            }
            case "home": open(d, new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), "There is no home screen"); return true;
            case "camera": open(d, new Intent(arg.equalsIgnoreCase("Video") ? MediaStore.INTENT_ACTION_VIDEO_CAMERA : MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), "There is no camera app"); return true;
            case "assistant": open(d, new Intent(Intent.ACTION_VOICE_COMMAND), "There is no assistant"); return true;
            case "search": open(d, new Intent(Intent.ACTION_WEB_SEARCH).putExtra("query", arg), "No app searches the web"); return true;
            case "map": open(d, new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(arg))), "There is no app for maps"); return true;
            case "dial": open(d, new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(arg))), "This device makes no calls"); return true;
            case "sms": open(d, new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(arg))).putExtra("sms_body", more), "There is no app for messages"); return true;
            case "share": open(d, Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, arg), null), "No app takes it"); return true;
            case "alarm": {
                if (arg.isEmpty()) { open(d, new Intent(AlarmClock.ACTION_SHOW_ALARMS), "There is no clock app"); return true; }
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d{1,2}):(\\d{2})").matcher(arg);
                if (!m.matches() || Integer.parseInt(m.group(1)) > 23 || Integer.parseInt(m.group(2)) > 59) throw new Wrong(arg + " isn't a time like 7:30");
                open(d, new Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, Integer.parseInt(m.group(1))).putExtra(AlarmClock.EXTRA_MINUTES, Integer.parseInt(m.group(2))).putExtra(AlarmClock.EXTRA_MESSAGE, more), "There is no clock app");
                return true;
            }
            case "timer": {
                if (arg.isEmpty()) { open(d, new Intent(AlarmClock.ACTION_SHOW_TIMERS), "There is no clock app"); return true; }
                int s = (int) limit(arg.matches("\\d+:\\d\\d") ? 60.0 * Integer.parseInt(arg.replaceFirst(":.*", "")) + Integer.parseInt(arg.replaceFirst(".*:", "")) : number(arg, 0), 1, 86400);
                open(d, new Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, s).putExtra(AlarmClock.EXTRA_MESSAGE, more), "There is no clock app");
                return true;
            }
            default: return false;
        }
    }

    // ---- notifications

    private static final String CHANNEL = "skins";
    private static final int NOTICE = 3, MOST = 8;
    /** What each one said last, when a skin asked for it last, when it made a sound last, and when that was kept. */
    private static final Map<String, Object[]> SAID = new java.util.HashMap<>();

    private static String tag(app.drizzle.engine.Skin s, String name) { return s.config.toLowerCase(Locale.ROOT) + "\n" + name.trim().toLowerCase(Locale.ROOT); }
    /** Those of a skin that show now, the oldest first. */
    private static List<StatusBarNotification> shown(NotificationManager m, app.drizzle.engine.Skin s) {
        List<StatusBarNotification> l = new java.util.ArrayList<>();
        for (StatusBarNotification n : m.getActiveNotifications()) if (n.getId() == NOTICE && n.getTag() != null && n.getTag().startsWith(tag(s, ""))) l.add(n);
        l.sort(java.util.Comparator.comparingLong(StatusBarNotification::getPostTime));
        return l;
    }

    /**
     * One notification for each skin and name, so that a skin that repeats itself changes the one that is there. The same words again make no sound, and
     * don't bring back what was swiped away while the skin goes on repeating them.
     */
    private static void notify(Desktop d, app.drizzle.engine.Skin s, String from, List<String> words) {
        String own = s.config.substring(s.config.lastIndexOf('\\') + 1);
        String title = words.size() > 2 ? words.get(1).trim() : own, text = words.size() > 2 ? words.get(2).trim() : words.size() > 1 ? words.get(1).trim() : "";
        if (title.isEmpty()) title = own;
        if (text.isEmpty() && words.size() < 3) throw new Wrong("It needs a text");
        NotificationManager m = d.c.getSystemService(NotificationManager.class);
        if (!d.phone.allows("notify")) {
            s.asks("notify");       // says so once in the log
            if (SystemClock.uptimeMillis() - d.root.tapped > 3000) return;
            d.root.prefs.edit().putBoolean("asked notify", true).apply();
            d.open(new Intent(d.c, SettingsActivity.class).putExtra("permissions", true).putExtra("allow", "notify"));
            return;
        }
        String tag = tag(s, words.size() > 3 ? words.get(3) : ""), what = title + "\n" + text;
        long now = System.currentTimeMillis();
        List<StatusBarNotification> there = shown(m, s);
        boolean shows = false;
        for (StatusBarNotification n : there) if (n.getTag().equals(tag)) shows = true;
        // Android ends the app between the minutes of a widget, so it is kept
        SharedPreferences kept = d.c.getSharedPreferences("notices", android.content.Context.MODE_PRIVATE);
        Object[] was = SAID.computeIfAbsent(tag, k -> { String[] l = kept.getString(k, "").split("\n", 3); return l.length < 3 ? null : new Object[]{l[2], Long.parseLong(l[0]), Long.parseLong(l[1]), Long.parseLong(l[0])}; });
        boolean same = was != null && was[0].equals(what);
        // a widget may do its work only every few minutes
        if (same && (shows || Math.abs(now - (long) was[1]) < 300_000)) {
            was[1] = now;
            if (Math.abs(now - (long) was[3]) > 50_000) { was[3] = now; kept.edit().putString(tag, now + "\n" + was[2] + "\n" + what).apply(); }
            return;
        }
        boolean loud = !shows || was == null || Math.abs(now - (long) was[2]) > 30_000;
        SAID.put(tag, was = new Object[]{what, now, loud ? now : was[2], now});
        kept.edit().putString(tag, now + "\n" + was[2] + "\n" + what).apply();
        if (!shows && there.size() >= MOST) m.cancel(there.get(0).getTag(), NOTICE);
        m.createNotificationChannel(new NotificationChannel(CHANNEL, "From skins", NotificationManager.IMPORTANCE_DEFAULT));
        Notification.Builder b = new Notification.Builder(d.c, CHANNEL).setSmallIcon(app.drizzle.R.drawable.ic_notice).setContentTitle(title).setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text))
                .setAutoCancel(true).setOnlyAlertOnce(!loud)
                .setContentIntent(PendingIntent.getActivity(d.c, NOTICE, new Intent(d.c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE));
        if (!title.equals(own)) b.setSubText(own);
        m.notify(tag, NOTICE, b.build());
    }

    /** Takes back the one with a name, or all of the skin's. */
    private static void clear(Desktop d, app.drizzle.engine.Skin s, String name) {
        NotificationManager m = d.c.getSystemService(NotificationManager.class);
        for (StatusBarNotification n : shown(m, s)) if (name.isEmpty() || n.getTag().equals(tag(s, name))) m.cancel(n.getTag(), NOTICE);
        java.util.function.Predicate<String> its = t -> name.isEmpty() ? t.startsWith(tag(s, "")) : t.equals(tag(s, name));
        SAID.keySet().removeIf(its);
        SharedPreferences kept = d.c.getSharedPreferences("notices", android.content.Context.MODE_PRIVATE);
        SharedPreferences.Editor e = kept.edit();
        for (String t : kept.getAll().keySet()) if (its.test(t)) e.remove(t);
        e.apply();
    }

    private static void volume(Desktop d, String from, int stream, String arg) {
        AudioManager a = d.c.getSystemService(AudioManager.class);
        // below the ringer's quietest step is silence, which Android keeps for those that may disturb
        boolean ring = stream == AudioManager.STREAM_RING || stream == AudioManager.STREAM_NOTIFICATION;
        if (arg.equalsIgnoreCase("Mute") || arg.equalsIgnoreCase("Unmute") || arg.equalsIgnoreCase("Toggle")) {
            if (ring && !disturbs(d, from)) return;
            a.adjustStreamVolume(stream, arg.equalsIgnoreCase("Mute") ? AudioManager.ADJUST_MUTE : arg.equalsIgnoreCase("Unmute") ? AudioManager.ADJUST_UNMUTE : AudioManager.ADJUST_TOGGLE_MUTE, 0);
            return;
        }
        int low = a.getStreamMinVolume(stream), high = a.getStreamMaxVolume(stream), now = a.getStreamVolume(stream);
        double was = 100.0 * (now - low) / Math.max(1, high - low), to = limit(number(arg, was), 0, 100);
        int step = low + (int) Math.round(to * (high - low) / 100);
        // a small step still moves it
        if (step == now && (arg.startsWith("+") || arg.startsWith("-")) && to != was) step = (int) limit(now + (to > was ? 1 : -1), low, high);
        if (ring && step == 0 && !disturbs(d, from)) return;
        a.setStreamVolume(stream, step, 0);
    }

    private static void ringer(Desktop d, String from, String arg) {
        AudioManager a = d.c.getSystemService(AudioManager.class);
        int now = a.getRingerMode(), to;
        switch (arg.toLowerCase(Locale.ROOT)) {
            case "ring": case "normal": case "2": to = AudioManager.RINGER_MODE_NORMAL; break;
            case "vibrate": case "1": to = AudioManager.RINGER_MODE_VIBRATE; break;
            case "silent": case "0": to = AudioManager.RINGER_MODE_SILENT; break;
            case "": case "toggle": case "next": to = now == AudioManager.RINGER_MODE_NORMAL ? AudioManager.RINGER_MODE_VIBRATE : AudioManager.RINGER_MODE_NORMAL; break;
            default: throw new Wrong(arg + " isn't Ring, Vibrate, Silent or Toggle");
        }
        if ((to == AudioManager.RINGER_MODE_SILENT || now == AudioManager.RINGER_MODE_SILENT) && to != now && !disturbs(d, from)) return;
        a.setRingerMode(to);
    }

    private static void flashlight(Desktop d, String arg) throws CameraAccessException {
        CameraManager m = d.c.getSystemService(CameraManager.class);
        app.drizzle.engine.Phone.Fact f = d.phone.fact("flashlight");
        for (String id : m.getCameraIdList()) {
            CameraCharacteristics k = m.getCameraCharacteristics(id);
            if (!Boolean.TRUE.equals(k.get(CameraCharacteristics.FLASH_INFO_AVAILABLE)) || !Integer.valueOf(CameraCharacteristics.LENS_FACING_BACK).equals(k.get(CameraCharacteristics.LENS_FACING))) continue;
            if (arg.matches("\\d+%?") && !arg.matches("[01]")) {
                double v = limit(number(arg, 0), 0, 100);
                Integer most = Build.VERSION.SDK_INT >= 33 ? k.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) : null;
                if (Build.VERSION.SDK_INT >= 33 && v > 0 && most != null && most > 1) m.turnOnTorchWithStrengthLevel(id, (int) Math.max(1, Math.round(v * most / 100))); else m.setTorchMode(id, v > 0);
                lit = v > 0;
            } else m.setTorchMode(id, lit = on(arg, f == null ? lit : f.number == 1));
            return;
        }
        throw new Wrong("This device has no flashlight");
    }
    /** What was asked last, until Android tells. */
    private static boolean lit;

    private static TextToSpeech voice;
    private static boolean ready;
    private static String first;
    private static void speak(Desktop d, String s) {
        if (s.isEmpty()) { if (voice != null) voice.stop(); return; }
        if (voice != null && ready) { voice.speak(s, TextToSpeech.QUEUE_FLUSH, null, "skin"); return; }
        first = s;
        if (voice == null) voice = new TextToSpeech(d.c, status -> {
            ready = status == TextToSpeech.SUCCESS;
            if (ready && first != null) voice.speak(first, TextToSpeech.QUEUE_FLUSH, null, "skin");
            else if (!ready) { d.log.warning("", "!Android Speak: This device has no voice"); voice = null; }
            first = null;
        });
    }
}
