package com.tanlauncher.tansclient.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FrameBenchmarkTest {
    @TempDir
    Path tempDirectory;

    @Test
    void measuresAverageAndOnePercentLowFromRenderedFrameDurations() {
        FrameBenchmark benchmark = new FrameBenchmark(100_000_000L);
        benchmark.start("world:Test|minecraft:overworld", "Test world · Overworld");

        assertNull(benchmark.recordFrame(0, "world:Test|minecraft:overworld"));
        long time = 0;
        for (int frame = 0; frame < 4; frame++) {
            time += 10_000_000L;
            assertNull(benchmark.recordFrame(time, "world:Test|minecraft:overworld"));
        }
        time += 60_000_000L;
        FrameBenchmark.Snapshot result =
                benchmark.recordFrame(time, "world:Test|minecraft:overworld");

        assertEquals(5, result.frameCount());
        assertEquals(50.0, result.averageFps(), 0.001);
        assertEquals(1000.0 / 60.0, result.onePercentLowFps(), 0.001);
        assertEquals(100, result.measuredMillis());
        assertFalse(benchmark.isArmed());
    }

    @Test
    void cancelsWhenThePlayerChangesWorldDuringTheRun() {
        FrameBenchmark benchmark = new FrameBenchmark(100_000_000L);
        benchmark.start("world:first|minecraft:overworld", "First world");
        benchmark.recordFrame(1, "world:first|minecraft:overworld");

        assertNull(benchmark.recordFrame(10_000_001, "world:second|minecraft:overworld"));

        assertFalse(benchmark.isArmed());
        assertTrue(benchmark.consumeCancellation());
    }

    @Test
    void persistsAndReloadsRecentResults() throws Exception {
        Path historyPath = tempDirectory.resolve("config/performance-history.json");
        List<FrameBenchmark.Snapshot> expected = List.of(
                new FrameBenchmark.Snapshot(1_750_000_000_000L, "Test world · Overworld",
                        30_000, 120.5, 65.2, 3615),
                new FrameBenchmark.Snapshot(1_749_000_000_000L, "Test world · Overworld",
                        30_000, 118.0, 62.0, 3540)
        );

        PerformanceHistoryStore.save(historyPath, expected);

        assertEquals(expected, PerformanceHistoryStore.load(
                historyPath, LoggerFactory.getLogger(FrameBenchmarkTest.class)));
    }
}
