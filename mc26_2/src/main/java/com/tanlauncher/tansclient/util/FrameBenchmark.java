package com.tanlauncher.tansclient.util;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class FrameBenchmark {
    public record Snapshot(
            long completedAtEpochMillis,
            String context,
            long measuredMillis,
            double averageFps,
            double onePercentLowFps,
            int frameCount
    ) {
        public Snapshot {
            if (completedAtEpochMillis <= 0
                    || context == null
                    || context.isBlank()
                    || measuredMillis <= 0
                    || !Double.isFinite(averageFps)
                    || averageFps <= 0
                    || !Double.isFinite(onePercentLowFps)
                    || onePercentLowFps <= 0
                    || frameCount <= 0) {
                throw new IllegalArgumentException("Invalid FPS benchmark result.");
            }
        }
    }

    private static final long MAX_FRAME_GAP_NANOS = 1_000_000_000L;
    private final long targetDurationNanos;
    private final List<Long> frameDurations = new ArrayList<>();
    private boolean armed;
    private boolean running;
    private boolean cancelled;
    private long previousFrameNanos;
    private long measuredNanos;
    private String contextIdentity;
    private String contextLabel;

    public FrameBenchmark() {
        this(30_000_000_000L);
    }

    FrameBenchmark(long targetDurationNanos) {
        if (targetDurationNanos <= 0) {
            throw new IllegalArgumentException("Benchmark duration must be positive.");
        }
        this.targetDurationNanos = targetDurationNanos;
    }

    public void start(String contextIdentity, String contextLabel) {
        if (contextIdentity == null || contextIdentity.isBlank()
                || contextLabel == null || contextLabel.isBlank()) {
            throw new IllegalArgumentException("A world and dimension are required to start a benchmark.");
        }
        frameDurations.clear();
        this.contextIdentity = contextIdentity;
        this.contextLabel = contextLabel;
        previousFrameNanos = 0;
        measuredNanos = 0;
        running = false;
        cancelled = false;
        armed = true;
    }

    public Snapshot recordFrame(long nowNanos, String currentContextIdentity) {
        if (!armed || currentContextIdentity == null || currentContextIdentity.isBlank()) {
            return null;
        }
        if (!contextIdentity.equals(currentContextIdentity)) {
            cancelForContextChange();
            return null;
        }
        if (!running) {
            running = true;
            previousFrameNanos = nowNanos;
            return null;
        }

        long frameDuration = nowNanos - previousFrameNanos;
        previousFrameNanos = nowNanos;
        if (frameDuration <= 0 || frameDuration > MAX_FRAME_GAP_NANOS) {
            return null;
        }
        frameDurations.add(frameDuration);
        measuredNanos += frameDuration;
        if (measuredNanos < targetDurationNanos) {
            return null;
        }

        armed = false;
        return summarize();
    }

    private void cancelForContextChange() {
        armed = false;
        running = false;
        cancelled = true;
        frameDurations.clear();
        measuredNanos = 0;
    }

    public void cancel() {
        armed = false;
        running = false;
        cancelled = false;
        frameDurations.clear();
        measuredNanos = 0;
    }

    public boolean isArmed() {
        return armed;
    }

    public boolean isRunning() {
        return running;
    }

    public boolean consumeCancellation() {
        boolean wasCancelled = cancelled;
        cancelled = false;
        return wasCancelled;
    }

    public double progress() {
        return Math.min(1.0, measuredNanos / (double) targetDurationNanos);
    }

    private Snapshot summarize() {
        if (frameDurations.isEmpty() || measuredNanos <= 0) {
            throw new IllegalStateException("The FPS benchmark collected no usable frame samples.");
        }
        double averageFps = frameDurations.size() * 1_000_000_000.0 / measuredNanos;
        List<Long> slowestFrames = frameDurations.stream()
                .sorted(Comparator.reverseOrder())
                .toList();
        int lowFrameCount = Math.max(1, (int) Math.ceil(slowestFrames.size() * 0.01));
        double slowestDurationAverage = slowestFrames.stream()
                .limit(lowFrameCount)
                .mapToLong(Long::longValue)
                .average()
                .orElseThrow();
        double onePercentLowFps = 1_000_000_000.0 / slowestDurationAverage;
        return new Snapshot(
                System.currentTimeMillis(),
                contextLabel,
                measuredNanos / 1_000_000L,
                averageFps,
                onePercentLowFps,
                frameDurations.size()
        );
    }
}
