package ac.voidac.manager;

import ac.voidac.manager.init.start.StartableInitable;
import ac.voidac.manager.init.stop.StoppableInitable;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class ServerStall implements StartableInitable, StoppableInitable {
    private static final long BEAT_MILLIS = 50;
    private static final long THRESHOLD_NANOS = TimeUnit.MILLISECONDS.toNanos(250);

    private ScheduledExecutorService executor;
    private volatile Beat beat = new Beat(System.nanoTime());

    @Override
    public void start() {
        Beat current = new Beat(System.nanoTime());
        beat = current;
        executor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "void-server-stall");
            thread.setDaemon(true);
            return thread;
        });
        executor.scheduleWithFixedDelay(() -> current.tick(System.nanoTime()), 0, BEAT_MILLIS, TimeUnit.MILLISECONDS);
    }

    @Override
    public void stop() {
        if (executor != null) executor.shutdownNow();
    }

    public boolean hasStalledSince(long time) {
        return beat.hasStalledSince(time, System.nanoTime());
    }

    static final class Beat {
        private volatile long last;
        private volatile long endedAt;

        Beat(long now) {
            last = now;
            endedAt = now - TimeUnit.MINUTES.toNanos(1);
        }

        void tick(long now) {
            if (now - last >= THRESHOLD_NANOS) endedAt = now;
            last = now;
        }

        boolean hasStalledSince(long time, long now) {
            return now - last >= THRESHOLD_NANOS || endedAt - time > 0;
        }
    }
}
