package ac.voidac.utils.latency;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TransactionTaskQueueTest {
    private static List<Runnable> drainLinkedList(LinkedList<Map.Entry<Integer, Runnable>> tasks, int transaction) {
        List<Runnable> ready = new ArrayList<>();
        Iterator<Map.Entry<Integer, Runnable>> iterator = tasks.iterator();
        while (iterator.hasNext()) {
            Map.Entry<Integer, Runnable> task = iterator.next();
            if (transaction + 1 < task.getKey()) break;
            if (transaction == task.getKey() - 1) continue;
            ready.add(task.getValue());
            iterator.remove();
        }
        return ready;
    }

    @Test
    void drainsLikeAnOrderedScanForAnyInsertionOrder() {
        for (int seed = 0; seed < 500; seed++) {
            Random random = new Random(seed);
            TransactionTaskQueue queue = new TransactionTaskQueue();
            LinkedList<Map.Entry<Integer, Runnable>> reference = new LinkedList<>();
            int sent = 0;
            int received = 0;
            for (int step = 0; step < 300; step++) {
                if (random.nextInt(3) > 0) {
                    int transaction = sent + random.nextInt(3) - (random.nextInt(10) == 0 ? 2 : 0);
                    Runnable runnable = new Object()::hashCode;
                    queue.add(transaction, runnable);
                    reference.add(Map.entry(transaction, runnable));
                } else if (random.nextBoolean()) {
                    sent++;
                } else if (received < sent) {
                    received++;
                    List<Runnable> ready = new ArrayList<>();
                    queue.drainReady(received, ready);
                    assertEquals(drainLinkedList(reference, received), ready, "seed " + seed + " step " + step);
                }
            }
        }
    }
}
