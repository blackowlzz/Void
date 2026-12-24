package ac.voidac.utils.latency;

import java.util.ArrayDeque;
import java.util.Collection;

final class TransactionTaskQueue {
    private final ArrayDeque<Task> tasks = new ArrayDeque<>();
    private final ArrayDeque<Task> postponed = new ArrayDeque<>();

    void add(int transaction, Runnable runnable) {
        tasks.add(new Task(transaction, runnable));
    }

    void drainReady(int transaction, Collection<Runnable> ready) {
        Task task;
        while ((task = tasks.peekFirst()) != null && task.transaction <= transaction + 1) {
            tasks.pollFirst();
            if (task.transaction == transaction + 1) {
                postponed.addFirst(task);
            } else {
                ready.add(task.runnable);
            }
        }
        while ((task = postponed.pollFirst()) != null) {
            tasks.addFirst(task);
        }
    }

    private record Task(int transaction, Runnable runnable) {
    }
}
