// Drizzle, GPL v2.
package app.drizzle.phone;

import android.media.AudioManager;
import android.media.audiofx.Visualizer;
import android.os.SystemClock;

import app.drizzle.engine.Phone;

/** What the phone plays, for the AudioLevel plugin. It is Android's own way for music visualizers, and not the microphone. */
final class Listener {
    private final AudioManager audio;
    private Visualizer v;
    private long failed;
    private byte[] piece;
    private double loudest;
    private long last;

    Listener(AudioManager a) { audio = a; }

    void stop() { if (v != null) { try { v.release(); } catch (RuntimeException e) { /* gone already */ } v = null; } }

    private void start() {
        long now = SystemClock.elapsedRealtime();
        if (failed != 0 && now - failed < 5000) return;
        try {
            v = new Visualizer(0);
            v.setCaptureSize(Visualizer.getCaptureSizeRange()[1]);
            v.setScalingMode(Visualizer.SCALING_MODE_NORMALIZED);
            v.setMeasurementMode(Visualizer.MEASUREMENT_MODE_PEAK_RMS);
            v.setEnabled(true);
            piece = new byte[v.getCaptureSize()];
            failed = 0;
        } catch (RuntimeException | UnsatisfiedLinkError e) { stop(); failed = now; }
    }

    /** Null when this phone doesn't give it. */
    Phone.Sound get() {
        boolean on = audio.isMusicActive();
        if (v == null) start();
        if (v == null) return null;
        try {
            if (v.getWaveForm(piece) != Visualizer.SUCCESS) return null;
            float[] w = new float[piece.length];
            float top = 0;
            for (int i = 0; i < w.length; i++) { w[i] = ((piece[i] & 255) - 128) / 128f; top = Math.max(top, Math.abs(w[i])); }
            Visualizer.MeasurementPeakRms m = new Visualizer.MeasurementPeakRms();
            if (top > 0 && v.getMeasurementPeakRms(m) == Visualizer.SUCCESS) {
                // the piece is as loud as it can be, so quiet moments get their place back next to the loudest one of the last seconds, whatever the volume is
                double peak = m.mPeak <= -9600 ? 0 : Math.pow(10, m.mPeak / 2000.0);
                long now = SystemClock.elapsedRealtime();
                loudest = Math.max(Math.max(peak, 0.002), loudest * Math.pow(0.5, Math.min(now - last, 10000) / 10000.0));
                last = now;
                float k = (float) (peak / loudest / top);
                for (int i = 0; i < w.length; i++) w[i] *= k;
            }
            return new Phone.Sound(w, v.getSamplingRate() / 1000, on);
        } catch (IllegalStateException e) { stop(); failed = SystemClock.elapsedRealtime(); return null; }
    }
}
