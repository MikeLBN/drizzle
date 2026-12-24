package app.drizzle.phone;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.file.Files;

/** A made-up /sys with four cores. */
public class CpuMeterTest {
    private final File dir, none = new File("/does/not/exist");
    public CpuMeterTest() throws Exception { dir = Files.createTempDirectory("cpu").toFile(); }

    private void put(String name, long v) throws Exception { File f = new File(dir, name); f.getParentFile().mkdirs(); Files.write(f.toPath(), (v + "\n").getBytes()); }
    private void core(int i, long idle, long sleeps, long khz) throws Exception {
        put("cpu" + i + "/cpuidle/state0/time", idle);
        put("cpu" + i + "/cpuidle/state0/usage", sleeps);
        speed(i, khz);
    }
    private void speed(int i, long khz) throws Exception {
        put("cpu" + i + "/cpufreq/scaling_cur_freq", khz);
        put("cpu" + i + "/cpufreq/cpuinfo_max_freq", 2000000);
        put("cpu" + i + "/cpufreq/cpuinfo_min_freq", 400000);
    }

    @Test public void fromIdleTime() throws Exception {
        for (int i = 0; i < 4; i++) core(i, 1000, 10, 1000000);
        CpuMeter m = new CpuMeter(dir, none);
        m.sample(0);
        assertTrue(Double.isNaN(m.load()));
        assertEquals(1000, m.mhz(), 0.1);
        core(0, 1000 + 250000, 50, 1500000);     // rested a quarter of the second: 75% busy
        core(1, 1000 + 1000000, 50, 400000);     // rested all of it
        core(2, 1000, 10, 2000000);              // never rested, at top speed: 100% busy
        core(3, 1000, 10, 400000);               // slept through, at the lowest speed: 0%
        m.sample(1_000_000_000L);
        assertEquals((75 + 0 + 100 + 0) / 4.0, m.load(), 0.01);
        assertEquals(75, m.load(1), 0.01);
        assertEquals(100, m.load(3), 0.01);
        assertTrue(Double.isNaN(m.load(5)));
        assertFalse(m.estimated());
    }

    @Test public void aSleepThatEndsLaterIsNotLoad() throws Exception {
        for (int i = 0; i < 4; i++) core(i, 0, 10, 400000);
        CpuMeter m = new CpuMeter(dir, none);
        m.sample(0);
        for (int i = 0; i < 4; i++) core(i, 1000000, 20, 400000);
        m.sample(1_000_000_000L);
        for (int i = 0; i < 4; i++) core(i, 1100000, 21, 400000);     // awake for a moment, then a long sleep begins
        m.sample(2_000_000_000L);
        for (int i = 0; i < 4; i++) core(i, 2950000, 22, 400000);     // it ends: 1.85 of these 2 seconds were rest
        m.sample(3_000_000_000L);
        assertEquals(5, m.load(), 0.01);
        core(0, 2950000, 22, 2000000);                                // one core works
        for (int i = 1; i < 4; i++) core(i, 3950000, 23, 400000);
        m.sample(4_000_000_000L);
        core(0, 2950000, 22, 2000000);
        for (int i = 1; i < 4; i++) core(i, 4950000, 24, 400000);
        m.sample(5_000_000_000L);
        assertEquals(25, m.load(), 0.01);
    }

    @Test public void nothingToGoBy() throws Exception {
        for (String[] k : new String[][]{{"1", "1", "1"}, {"3000000", "3000000", "3000000"}}) {
            put("cpu0/cpufreq/scaling_cur_freq", Long.parseLong(k[0]));
            put("cpu0/cpufreq/cpuinfo_max_freq", Long.parseLong(k[1]));
            put("cpu0/cpufreq/cpuinfo_min_freq", Long.parseLong(k[2]));
            CpuMeter m = new CpuMeter(dir, none);
            m.sample(0);
            m.sample(1_000_000_000L);
            assertTrue("no made-up 0%", Double.isNaN(m.load()));
        }
    }

    @Test public void fromClockSpeed() throws Exception {
        speed(0, 400000);
        speed(1, 1200000);
        CpuMeter m = new CpuMeter(dir, none);
        m.sample(0);
        assertEquals(25, m.load(), 0.01);
        assertTrue(m.estimated());
        assertEquals(800, m.mhz(), 0.01);
    }

    @Test public void fromProcStat() throws Exception {
        File s = new File(dir, "stat");
        Files.write(s.toPath(), "cpu  100 0 100 700 100 0 0 0 0 0\n".getBytes());
        CpuMeter m = new CpuMeter(dir, s);
        m.sample(0);
        Files.write(s.toPath(), "cpu  150 0 110 830 110 0 0 0 0 0\n".getBytes());
        m.sample(1_000_000_000L);
        assertEquals(30, m.load(), 0.01);
        assertFalse(m.estimated());
    }

    @Test public void nothingToRead() {
        CpuMeter m = new CpuMeter(none, none);
        m.sample(0);
        m.sample(1_000_000_000L);
        assertTrue(Double.isNaN(m.load()));
        assertTrue(Double.isNaN(m.mhz()));
    }
}
