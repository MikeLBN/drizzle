// Drizzle, GPL v2.
package app.drizzle.engine;

import java.util.Arrays;

/**
 * The AudioLevel plugin: how loud the sound is that the phone plays, and how much of each pitch is in it. Android gives a short piece of the mix
 * many times a second, in one channel, so left and right are alike. The filters and the bands are Rainmeter's.
 */
final class AudioLevel extends Measure {
    private static final String[] TYPES = {"rms", "peak", "fft", "band", "fftfreq", "bandfreq", "format", "devicestatus", "devicename", "deviceid", "devicelist"};
    private static final java.util.List<String> CHANNELS = Arrays.asList("l", "fl", "0", "r", "fr", "1", "c", "2", "lfe", "sub", "3", "bl", "4", "br", "5", "sl", "6", "sr", "7", "sum", "avg", "");

    private AudioLevel parent;
    private String type = "rms", onStart = "", onEnd = "";
    private boolean input;
    private int size, bands, bin, band;
    private double from = 20, to = 20000, gainRms = 1, gainPeak = 1, sensitivity = 35;
    private final double[] rmsTimes = {300, 300}, peakTimes = {50, 2500}, fftTimes = {300, 300};

    private double rms, peak;
    private double[] fft = {}, levels = {}, edges = {};
    private int rate = 48000;
    private long last;
    private Boolean playing;
    /** Whether the phone lets the sound be heard. */
    private boolean there;

    AudioLevel(Skin s, String n) { super(s, n); }

    @Override void read(Reader r) {
        super.read(r);
        if (!started) {
            String p = r.text("Parent", "");
            Measure m = p.isEmpty() ? null : skin.measure(p);
            parent = m instanceof AudioLevel && m != this && ((AudioLevel) m).parent == null ? (AudioLevel) m : null;
            if (!p.isEmpty() && parent == null) skin.error(name, "Couldn't find Parent measure '" + p + "'.");
            if (parent == null) {
                onStart = r.action("OnAudioStartAction");
                onEnd = r.action("OnAudioEndAction");
                input = r.text("Port", "Output").equalsIgnoreCase("Input");
                if (input) skin.error(name, "Port=Input: Drizzle doesn't listen to the microphone");
                size = r.whole("FFTSize", 0);
                if (size < 0 || (size & 1) != 0) { skin.error(name, "Invalid FFTSize " + size + ": must be an even integer >= 0. (powers of 2 work best)"); size = 0; }
                size = Math.min(size, 65536);
                bands = Math.max(0, Math.min(r.whole("Bands", 0), 2000));
                from = Math.max(1, r.number("FreqMin", 20));
                to = Math.max(from + 1, r.number("FreqMax", 20000));
                fft = new double[size / 2 + 1];
                levels = new double[bands];
                edges = new double[bands];
                double step = bands == 0 ? 0 : Math.log(to / from) / bands;
                for (int i = 0; i < bands; i++) edges[i] = from * Math.exp(step * (i + 0.5));
                skin.asks("sound");
            }
        }
        String c = Text.low(r.text("Channel", "")).trim();
        if (!CHANNELS.contains(c)) skin.error(name, "Invalid Channel: '" + c + "', must be a number between 0 and 7, or one of: L, R, C, LFE, BL, BR, SL, SR, Sum");
        String t = Text.low(r.text("Type", "")).trim();
        if (Arrays.asList(TYPES).contains(t)) type = t;
        else if (!t.isEmpty()) skin.error(name, "Invalid Type: '" + t + "', must be one of: RMS, Peak, FFT, Band, FFTFreq, BandFreq, Format, DeviceStatus, DeviceName, DeviceID, DeviceList");
        AudioLevel p = parent == null ? this : parent;
        bin = Math.max(0, Math.min(r.whole("FFTIdx", 0), p.size / 2));
        band = Math.max(0, Math.min(r.whole("BandIdx", 0), p.bands));
        if (parent != null) return;
        times(r, "RMS", rmsTimes);
        times(r, "Peak", peakTimes);
        times(r, "FFT", fftTimes);
        gainRms = Math.max(0, r.number("RMSGain", gainRms));
        gainPeak = Math.max(0, r.number("PeakGain", gainPeak));
        sensitivity = Math.max(1, r.number("Sensitivity", sensitivity));
    }
    private static void times(Reader r, String what, double[] t) {
        t[0] = Math.max(0, r.whole(what + "Attack", (int) t[0]));
        t[1] = Math.max(0, r.whole(what + "Decay", (int) t[1]));
    }

    /** What stays of the old value after so many milliseconds: a hundredth of the way is left after the time that the skin gives. */
    private static double keep(double ms, double[] times, boolean falling) { double t = times[falling ? 1 : 0]; return t <= 0 ? 0 : Math.exp(-2 * ms / t); }

    private void listen() {
        long now = android.os.SystemClock.elapsedRealtime();
        double ms = last == 0 ? 50 : Math.max(1, Math.min(now - last, 1000));
        last = now;
        Phone.Sound s = input ? null : skin.phone().sound();
        boolean on = s != null && s.playing;
        there = s != null;
        if (playing == null ? on : playing != on) skin.run(on ? onStart : onEnd, null);
        playing = on;
        float[] w = s == null ? new float[0] : s.wave;
        if (s != null) rate = s.rate;
        if (w.length < 16) {
            rms *= keep(ms, rmsTimes, true);
            peak *= keep(ms, peakTimes, true);
            for (int i = 0; i < fft.length; i++) fft[i] *= keep(ms, fftTimes, true);
        } else {
            double one = ms / w.length;
            double[] kr = {keep(one, rmsTimes, false), keep(one, rmsTimes, true)}, kp = {keep(one, peakTimes, false), keep(one, peakTimes, true)};
            for (float x : w) {
                double q = x * x, a = Math.abs(x);
                rms = q + kr[q < rms ? 1 : 0] * (rms - q);
                peak = a + kp[a < peak ? 1 : 0] * (peak - a);
            }
            if (size > 0) {
                double[] now1 = power(w);
                int n = (now1.length - 1) * 2;
                // a longer piece, as the skin asks for, has the same sound in narrower steps
                double scale = Math.pow((double) size / n, 1.5) / Math.sqrt(size), up = keep(ms, fftTimes, false), down = keep(ms, fftTimes, true);
                for (int i = 0; i < fft.length; i++) {
                    double at = (double) i * n / size;
                    int k = Math.min((int) at, now1.length - 1), k2 = Math.min(k + 1, now1.length - 1);
                    double x = (now1[k] + (now1[k2] - now1[k]) * (at - k)) * scale;
                    fft[i] = x + (x < fft[i] ? down : up) * (fft[i] - x);
                }
            }
        }
        if (size > 0 && bands > 0) bands();
    }

    private void bands() {
        Arrays.fill(levels, 0);
        double df = (double) rate / size, f0 = from;
        for (int i = (int) Math.round(from / df), b = 0; i <= size / 2 && b < bands; ) {
            double line = (i + 0.5) * df, end = Math.min(line, edges[b]);
            levels[b] += (end - f0) * fft[i] * 2 / rate;
            f0 = end;
            if (line <= edges[b]) i++; else b++;
        }
    }

    /** The strength of each frequency, up to half of what comes in, which is cut to a power of two. */
    static double[] power(float[] w) {
        int n = Integer.highestOneBit(w.length), bits = Integer.numberOfTrailingZeros(n);
        double[] re = new double[n], im = new double[n];
        for (int i = 0; i < n; i++) re[Integer.reverse(i) >>> (32 - bits)] = w[i] * 0.5 * (1 - Math.cos(2 * Math.PI * i / (n - 1)));
        for (int len = 2; len <= n; len <<= 1) for (int k = 0; k < len / 2; k++) {
            double c = Math.cos(-2 * Math.PI * k / len), s = Math.sin(-2 * Math.PI * k / len);
            for (int a = k; a < n; a += len) {
                int b = a + len / 2;
                double x = re[b] * c - im[b] * s, y = re[b] * s + im[b] * c;
                re[b] = re[a] - x;
                im[b] = im[a] - y;
                re[a] += x;
                im[a] += y;
            }
        }
        double[] p = new double[n / 2 + 1];
        for (int i = 0; i < p.length; i++) p[i] = re[i] * re[i] + im[i] * im[i];
        return p;
    }

    @Override void measure() {
        if (parent == null) listen();
        AudioLevel p = parent == null ? this : parent;
        switch (type) {
            case "rms": value = Math.min(1, Math.sqrt(p.rms) * p.gainRms); break;
            case "peak": value = Math.min(1, p.peak * p.gainPeak); break;
            case "fft": value = p.size == 0 ? 0 : p.level(p.fft[Math.min(bin, p.fft.length - 1)]); break;
            case "band": value = band < p.levels.length ? p.level(p.levels[band]) : 0; break;
            case "fftfreq": value = p.size == 0 ? 0 : Math.floor((double) bin * p.rate / p.size); break;
            case "bandfreq": value = band < p.edges.length ? p.edges[band] : 0; break;
            case "devicestatus": value = p.there ? 1 : 0; break;
            default: value = 0;
        }
    }
    private double level(double x) { return x <= 0 ? 0 : Math.max(0, 10 / sensitivity * Math.log10(Math.min(1, x)) + 1); }

    @Override String ownString() {
        switch (type) {
            case "format": return substitute((parent == null ? rate : parent.rate) + "Hz PCM 8b 1ch");
            case "devicename": case "deviceid": case "devicelist": return substitute(String.valueOf(skin.phone().audioDevice()));
            default: return null;
        }
    }
}
