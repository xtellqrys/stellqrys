package com.tanlauncher.tansclient.util;

import com.tanlauncher.tansclient.ui.HtrTitleScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;
import java.lang.management.ThreadMXBean;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

public final class WorldLeaveDiagnostics {
    public static final String ENABLE_PROPERTY = "htr.debug.worldleave";
    private static final Logger LOGGER = LoggerFactory.getLogger("tansclient");
    private static final boolean ENABLED = Boolean.getBoolean(ENABLE_PROPERTY);
    private static final AtomicLong SEQUENCE = new AtomicLong();
    private static final AtomicLong RELOAD_SEQUENCE = new AtomicLong();
    private static final ScheduledExecutorService WATCHDOG =
            Executors.newSingleThreadScheduledExecutor(daemonThreadFactory());
    private static volatile long activeSession;
    private static volatile long activeReload;
    private static volatile long lastRenderFrameNanos;
    private static volatile String phase = "inactive";
    private static volatile String lastScreen = "none";
    private static volatile boolean titleScreenReady;
    private static volatile boolean clientLevelCleared;
    private static volatile ScheduledFuture<?> watchdogTask;
    private static volatile ScheduledFuture<?> reloadWatchdogTask;

    public static void beginDisconnect(Screen progressScreen) {
        if (!ENABLED) {
            return;
        }
        long session = SEQUENCE.incrementAndGet();
        activeSession = session;
        lastRenderFrameNanos = System.nanoTime();
        titleScreenReady = false;
        clientLevelCleared = false;
        mark("disconnect start; initial screen=" + screenDescription(progressScreen));
        watchdogTask = WATCHDOG.schedule(() -> dumpIfStillActive(session), 10, TimeUnit.SECONDS);
    }

    public static void screenShown(Screen screen) {
        if (!ENABLED) {
            return;
        }
        lastScreen = screenDescription(screen);
        if (activeSession == 0) {
            return;
        }
        String title = screen == null ? "" : screen.getTitle().getString();
        if (title.toLowerCase(java.util.Locale.ROOT).contains("saving world")) {
            mark("Saving world screen shown: " + lastScreen);
        } else {
            mark("screen shown: " + lastScreen);
        }
        if (screen instanceof TitleScreen || screen instanceof HtrTitleScreen) {
            titleScreenReady = true;
            if (clientLevelCleared) {
                finish("client level cleared and title screen is ready");
            }
        }
    }

    public static void clientLevelCleared(String point) {
        if (!ENABLED || activeSession == 0) {
            return;
        }
        mark("client level " + point);
        if ("finished".equals(point)) {
            clientLevelCleared = true;
            if (titleScreenReady) {
                finish("client level cleared and title screen is ready");
            }
        }
    }

    public static void titleScreenCreation(String point) {
        if (!ENABLED || activeSession == 0) {
            return;
        }
        mark("title screen creation " + point);
        if ("finished".equals(point)) {
            titleScreenReady = true;
            if (clientLevelCleared) {
                finish("client level cleared and title screen is ready");
            }
        }
    }

    public static void serverStage(String stage) {
        if (!ENABLED || activeSession == 0) {
            return;
        }
        mark(stage);
    }

    public static long resourceReloadStarted() {
        if (!ENABLED) {
            return 0;
        }
        long reload = RELOAD_SEQUENCE.incrementAndGet();
        activeReload = reload;
        mark("resource reload started");
        reloadWatchdogTask = WATCHDOG.schedule(() -> {
            if (activeReload == reload) {
                dumpThreadStacks("resource reload is still active after 10 seconds");
            }
        }, 10, TimeUnit.SECONDS);
        return reload;
    }

    public static void resourceReloadFinished(long reload) {
        if (!ENABLED || reload == 0 || activeReload != reload) {
            return;
        }
        mark("resource reload finished");
        activeReload = 0;
        ScheduledFuture<?> task = reloadWatchdogTask;
        if (task != null) {
            task.cancel(false);
        }
    }

    public static void renderFrame() {
        if (ENABLED && (activeSession != 0 || activeReload != 0)) {
            lastRenderFrameNanos = System.nanoTime();
        }
    }

    public static void shutdown() {
        if (ENABLED) {
            WATCHDOG.shutdownNow();
        }
    }

    private static void finish(String reason) {
        mark(reason);
        activeSession = 0;
        ScheduledFuture<?> task = watchdogTask;
        if (task != null) {
            task.cancel(false);
        }
    }

    private static void mark(String message) {
        phase = message;
        Thread current = Thread.currentThread();
        LOGGER.info("[world-leave {}] {} thread={} state={}",
                Instant.now(), message, current.getName(), current.getState());
    }

    private static void dumpIfStillActive(long session) {
        if (activeSession != session) {
            return;
        }
        dumpThreadStacks("disconnect is still active after 10 seconds");
    }

    private static void dumpThreadStacks(String reason) {
        long frameAgeMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - lastRenderFrameNanos);
        LOGGER.error("[HTR watchdog {}] {}; phase='{}', screen='{}', "
                        + "renderer={} (last frame {} ms ago)",
                Instant.now(), reason, phase, lastScreen,
                frameAgeMillis < 1000 ? "still producing frames" : "frame updates stalled",
                frameAgeMillis);

        ThreadMXBean threadBean = ManagementFactory.getThreadMXBean();
        for (Map.Entry<Thread, StackTraceElement[]> entry : Thread.getAllStackTraces().entrySet()) {
            Thread thread = entry.getKey();
            ThreadInfo info = threadBean.getThreadInfo(thread.threadId());
            String lock = info == null || info.getLockInfo() == null
                    ? "none"
                    : info.getLockInfo().toString();
            String owner = info == null || info.getLockOwnerName() == null
                    ? "none"
                    : info.getLockOwnerName();
            LOGGER.error("[HTR watchdog] thread='{}' state={} lock={} lockOwner={}",
                    thread.getName(), thread.getState(), lock, owner);
            for (StackTraceElement frame : entry.getValue()) {
                LOGGER.error("[HTR watchdog]     at {}", frame);
            }
        }
    }

    private static String screenDescription(Screen screen) {
        return screen == null
                ? "none"
                : screen.getClass().getName() + " [" + screen.getTitle().getString() + "]";
    }

    private static ThreadFactory daemonThreadFactory() {
        return task -> {
            Thread thread = new Thread(task, "HTR world-leave watchdog");
            thread.setDaemon(true);
            return thread;
        };
    }

    private WorldLeaveDiagnostics() {}
}
