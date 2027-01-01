package dev.simulated_team.simulated.client;

import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;
import java.lang.management.ThreadMXBean;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Turns "the game froze without any log output" into locatable evidence.
 *
 * <p>When a freeze happens, the client log quietly stops at its last line - whether the render thread
 * is stuck in a loop, blocked on a lock, or the integrated server is dragging the whole client down,
 * log4j writes nothing. This watchdog uses a heartbeat counter (incremented by client ticks) to
 * check whether the render thread still advances. After {@link #STALL_SECONDS} seconds without a tick,
 * the game is considered frozen and all thread stacks plus state are written to
 * {@code logs/render-stall-<timestamp>.txt}, with a WARN in the log pointing at that file.
 *
 * <p>IO happens only on a real stall; during normal play every {@link #POLL_MILLIS} seconds just reads one
 * {@code AtomicLong}, so it is safe to keep enabled.
 */
public final class RenderStallWatchdog {

    private static final Logger LOGGER = LoggerFactory.getLogger("Simulated");

    private static final long POLL_MILLIS = 5_000L;
    /**
     * Stall duration before declaring a freeze. Generous margin for resource reloads and terrain loading.
     * Shorten with {@code -Dsimulated.renderStallSeconds=N} to grab thread stacks faster while reproducing.
     */
    private static final long STALL_SECONDS = Long.getLong("simulated.renderStallSeconds", 90L);
    /**
     * Warm-up window after startup, skipping the normal busyness of world loading and mod init.
     * Shorten with {@code -Dsimulated.renderStallWarmupSeconds=N}.
     */
    private static final long WARMUP_SECONDS = Long.getLong("simulated.renderStallWarmupSeconds", 60L);
    /** Dump only once per freeze so thread dumps cannot flood the disk. */
    private static final long DUMP_COOLDOWN_MILLIS = 300_000L;

    private static final AtomicLong TICKS = new AtomicLong();
    /** The render thread, recorded by the client init thread - in MC that is the render thread itself. */
    private static volatile Thread renderThread;
    private static volatile boolean started;

    private RenderStallWatchdog() {
    }

    /** Invoked by {@code ClientTickEvents.END_CLIENT_TICK}; ticks stopping means the render thread stopped advancing. */
    public static void onClientTick() {
        TICKS.incrementAndGet();
    }

    public static void start() {
        if (started) {
            return;
        }
        started = true;
        renderThread = Thread.currentThread();

        final Thread watchdog = new Thread(RenderStallWatchdog::watch, "Simulated-RenderStallWatchdog");
        watchdog.setDaemon(true);
        watchdog.setPriority(Thread.MIN_PRIORITY);
        watchdog.start();
    }

    private static void watch() {
        final long startNanos = System.nanoTime();
        long lastTicks = -1L;
        long lastChangeNanos = startNanos;
        long lastDumpNanos = 0L;

        while (true) {
            try {
                Thread.sleep(POLL_MILLIS);
            } catch (final InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }

            final long now = System.nanoTime();
            final long ticks = TICKS.get();
            if (ticks != lastTicks) {
                lastTicks = ticks;
                lastChangeNanos = now;
                continue;
            }

            final long stalledForMillis = (now - lastChangeNanos) / 1_000_000L;
            if (stalledForMillis < STALL_SECONDS * 1000L) {
                continue;
            }
            if (now - startNanos < WARMUP_SECONDS * 1_000_000_000L) {
                continue;
            }
            if (now - lastDumpNanos < DUMP_COOLDOWN_MILLIS * 1_000_000L) {
                continue;
            }
            lastDumpNanos = now;

            dump(stalledForMillis / 1000L);
        }
    }

    private static void dump(final long stalledSeconds) {
        final Thread render = renderThread;
        final String renderState = render == null ? "unknown" : render.getState().name();
        final Path directory = FabricLoader.getInstance().getGameDir().resolve("logs");
        final Path target = directory.resolve("render-stall-" + Instant.now().toString().replace(':', '-') + ".txt");

        try {
            Files.createDirectories(directory);

            final ThreadMXBean threads = ManagementFactory.getThreadMXBean();
            final ThreadInfo[] infos = threads.dumpAllThreads(true, true);

            final StringBuilder report = new StringBuilder(16_384);
            report.append("Simulated render stall report\n")
                    .append("=============================\n")
                    .append("The render thread has advanced no client tick for ").append(stalledSeconds).append(" seconds.\n")
                    .append("Render thread: ").append(render == null ? "?" : render.getName())
                    .append(" (").append(renderState).append(")\n")
                    .append("Generated: ").append(Instant.now()).append('\n')
                    .append("Please provide this file together with logs/latest.log.\n\n");

            report.append("---- Render thread stack ----\n");
            appendThread(report, render, infos);

            report.append("\n---- All threads ----\n");
            for (final ThreadInfo info : infos) {
                if (info == null || (render != null && info.getThreadId() == render.threadId())) {
                    continue;
                }
                appendThread(report, null, new ThreadInfo[]{info});
            }

            Files.writeString(target, report.toString());

            // WARN, not ERROR: a freeze is not a mod exception and the production smoke test must not treat
            // an ERROR in the log as failure (that check only whitelists Realms / user properties).
            // The full path is logged so players can send it along with latest.log without browsing folders.
            LOGGER.warn("Render thread stalled for {}s; thread dump written to {}",
                    stalledSeconds, target.toAbsolutePath());
        } catch (final Throwable t) {
            LOGGER.warn("Render thread stalled for {}s, but writing the thread dump failed", stalledSeconds, t);
        }
    }

    private static void appendThread(final StringBuilder report, final Thread render, final ThreadInfo[] infos) {
        for (final ThreadInfo info : infos) {
            if (info == null) {
                continue;
            }
            // With render != null only the render thread dump is printed; null means "dump all".
            if (render != null && info.getThreadId() != render.threadId()) {
                continue;
            }
            report.append(info.toString()).append('\n');
        }
    }
}
