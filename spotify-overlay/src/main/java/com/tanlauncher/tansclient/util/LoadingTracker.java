package com.tanlauncher.tansclient.util;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;

public final class LoadingTracker {
    private static final Logger LOGGER = LoggerFactory.getLogger("tansclient");
    private static volatile Snapshot snapshot =
            new Snapshot("Loading libraries", "Fabric Loader initialized", Instant.now());

    static {
        LOGGER.info("HTR loading stage '{}' started at {}: {}",
                snapshot.stage(), snapshot.startedAt(), snapshot.detail());
    }

    public static void mark(String stage, String detail) {
        Snapshot previous = snapshot;
        if (previous.stage().equals(stage) && previous.detail().equals(detail)) {
            return;
        }
        Snapshot next = new Snapshot(stage, detail, Instant.now());
        snapshot = next;
        LOGGER.info("HTR loading stage '{}' started at {}{}",
                stage, next.startedAt(), detail.isBlank() ? "" : ": " + detail);
    }

    public static void updateResourceReload(float progress) {
        if (progress >= 0.96F) {
            mark("Finishing up", "Completing Minecraft resource reload");
        } else {
            mark("Loading assets", "Minecraft resource reload");
        }
    }

    public static void record(String stage, String detail) {
        LOGGER.info("HTR loading event '{}' recorded at {}{}",
                stage, Instant.now(), detail.isBlank() ? "" : ": " + detail);
    }

    public static Snapshot snapshot() {
        return snapshot;
    }

    public record Snapshot(String stage, String detail, Instant startedAt) {}

    private LoadingTracker() {}
}
