// Drizzle, GPL v2.
package app.drizzle.phone;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * How busy the processor is. Android 8 and newer keep /proc/stat to themselves, but every app may read under
 * /sys/devices/system/cpu, where each core counts the time it spent idle. Phones that don't have those counters
 * only leave the clock speed to go by, which makes the result an estimate.
 */
public final class CpuMeter {
    private static final class Core {
        File dir;
        final List<File> time = new ArrayList<>(), usage = new ArrayList<>();
        double idle, sleeps, busy = Double.NaN;    // busy: microseconds in the last stretch, as far as it's known yet
        long maxKhz, minKhz;
        double load = Double.NaN, statIdle, statTotal;      // in percent; and what /proc/stat said last
    }

    private final File stat;
    private final List<Core> cores = new ArrayList<>();
    private long last = Long.MIN_VALUE;
    private double stretch, statIdle, statTotal, load = Double.NaN, mhz = Double.NaN;
    private boolean estimated, statWorks = true, idleWorks;

    public CpuMeter() { this(new File("/sys/devices/system/cpu"), new File("/proc/stat")); }

    CpuMeter(File cpu, File stat) {
        this.stat = stat;
        for (int i = 0; i < 64; i++) {
            Core c = new Core();
            c.dir = new File(cpu, "cpu" + i);
            if (!c.dir.isDirectory()) break;
            for (int s = 0; s < 16; s++) {
                File t = new File(c.dir, "cpuidle/state" + s + "/time");
                if (read(t) < 0) break;
                c.time.add(t);
                c.usage.add(new File(c.dir, "cpuidle/state" + s + "/usage"));
            }
            c.maxKhz = read(new File(c.dir, "cpufreq/cpuinfo_max_freq"));
            c.minKhz = read(new File(c.dir, "cpufreq/cpuinfo_min_freq"));
            cores.add(c);
        }
        idleWorks = !cores.isEmpty();
        for (Core c : cores) if (c.time.isEmpty()) idleWorks = false;
    }

    public double load() { return load; }
    /** One core, counted from 1; NaN when there is no such core. */
    public double load(int core) { return core < 1 || core > cores.size() ? Double.NaN : cores.get(core - 1).load; }
    public double mhz() { return mhz; }
    public boolean estimated() { return estimated; }

    /** Call about once a second. */
    public void sample(long nanos) {
        double micros = last == Long.MIN_VALUE ? 0 : (nanos - last) / 1000.0;
        if (micros > 0 && micros < 200000) return;       // too soon for a fair reading
        last = nanos;

        double sum = 0, position = 0;
        int n = 0, ranges = 0;
        long[] khz = new long[cores.size()];
        for (int i = 0; i < khz.length; i++) {
            Core c = cores.get(i);
            khz[i] = read(new File(c.dir, "cpufreq/scaling_cur_freq"));
            if (khz[i] < 1000) continue;        // below 1 MHz it is no clock speed, only a virtual phone that has none
            sum += khz[i];
            if (c.maxKhz > c.minKhz && c.minKhz > 0) { double p = Math.max(0, Math.min(1, (khz[i] - c.minKhz) / (double) (c.maxKhz - c.minKhz))); position += p; ranges++; if (!idleWorks) c.load = 100 * p; }
            n++;
        }
        mhz = n == 0 ? Double.NaN : sum / n / 1000;

        if (statWorks && fromStat(micros > 0)) return;
        if (idleWorks) { fromIdle(micros, khz); return; }
        estimated = true;
        load = ranges == 0 ? Double.NaN : position / ranges * 100;
    }

    private boolean fromStat(boolean second) {
        try (BufferedReader r = new BufferedReader(new FileReader(stat))) {
            String[] f = r.readLine().trim().split("\\s+");
            double total = 0;
            for (int i = 1; i < Math.min(f.length, 9); i++) total += Double.parseDouble(f[i]);
            double idle = Double.parseDouble(f[4]) + Double.parseDouble(f[5]);
            if (second && total > statTotal) load = Math.max(0, Math.min(100, 100 * (1 - (idle - statIdle) / (total - statTotal))));
            statIdle = idle;
            statTotal = total;
            for (String line; (line = r.readLine()) != null && line.startsWith("cpu"); ) {
                f = line.trim().split("\\s+");
                int n = Integer.parseInt(f[0].substring(3));
                if (n >= cores.size()) continue;
                Core c = cores.get(n);
                total = 0;
                for (int i = 1; i < Math.min(f.length, 9); i++) total += Double.parseDouble(f[i]);
                idle = Double.parseDouble(f[4]) + Double.parseDouble(f[5]);
                if (second && total > c.statTotal) c.load = Math.max(0, Math.min(100, 100 * (1 - (idle - c.statIdle) / (total - c.statTotal))));
                c.statIdle = idle;
                c.statTotal = total;
            }
            return true;
        } catch (IOException | RuntimeException e) { statWorks = false; return false; }
    }

    /**
     * The counters only move when a core wakes up, so a sleep that began in one stretch may be counted in the next.
     * That is why a stretch is settled one sample later, when what was missing has turned up.
     */
    private void fromIdle(double micros, long[] khz) {
        double settled = 0, now = 0;
        boolean ready = true;
        int i = 0;
        for (Core c : cores) {
            double idle = 0, sleeps = 0;
            for (File f : c.time) idle += Math.max(0, read(f));
            for (File f : c.usage) sleeps += Math.max(0, read(f));
            if (micros > 0) {
                double rested = idle - c.idle, busy = Math.max(0, micros - rested), before = c.busy;
                // A core that never woke up looks the same as one that never rested, but only the second runs near its top speed.
                if (rested == 0 && sleeps == c.sleeps && (khz[i] < top(c) * 0.9 || read(new File(c.dir, "online")) == 0)) busy = before = 0;
                else before = Math.max(0, before - Math.max(0, rested - micros));
                if (Double.isNaN(c.busy)) ready = false;
                settled += before;
                now += busy;
                boolean known = !Double.isNaN(c.busy) && micros < 5e6 && stretch > 0 && stretch < 5e6;
                c.load = Math.max(0, Math.min(100, known ? 100 * before / stretch : 100 * busy / micros));
                c.busy = busy;
            }
            c.idle = idle;
            c.sleeps = sleeps;
            i++;
        }
        if (micros <= 0) return;
        load = 100 * (ready && micros < 5e6 && stretch < 5e6 ? settled / stretch : now / micros) / cores.size();
        stretch = micros;
    }

    /** The top speed the phone allows right now: it lowers it when it's hot. */
    private static long top(Core c) {
        long now = read(new File(c.dir, "cpufreq/scaling_max_freq"));
        return now > 0 && now < c.maxKhz ? now : c.maxKhz;
    }

    private static long read(File f) {
        try (BufferedReader r = new BufferedReader(new FileReader(f))) {
            String s = r.readLine();
            return s == null ? -1 : Long.parseLong(s.trim());
        } catch (IOException | RuntimeException e) { return -1; }
    }
}
