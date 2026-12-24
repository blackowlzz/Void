package ac.voidac.utils.latency;

import ac.voidac.VoidAPI;
import ac.voidac.player.VoidPlayer;
import ac.voidac.utils.anticheat.LogUtil;
import ac.voidac.utils.anticheat.MessageUtil;
import ac.voidac.utils.common.arguments.CommonVoidArguments;

import java.util.ArrayList;

public class LatencyUtils {
    private final TransactionTaskQueue transactionMap = new TransactionTaskQueue();
    private final VoidPlayer player;

    // Built from transactionMap and cleared at start of every handleNettySyncTransaction() call
    // The actual usage scope of this variable's use is limited to within the synchronized block of handleNettySyncTransaction
    private final ArrayList<Runnable> tasksToRun = new ArrayList<>();

    public LatencyUtils(VoidPlayer player) {
        this.player = player;
    }

    public void addRealTimeTask(int transaction, Runnable runnable) {
        addRealTimeTask(transaction, false, runnable);
    }

    public void addRealTimeTaskAsync(int transaction, Runnable runnable) {
        addRealTimeTask(transaction, true, runnable);
    }

    public void addRealTimeTask(int transaction, boolean async, Runnable runnable) {
        if (player.lastTransactionReceived.get() >= transaction) { // If the player already responded to this transaction
            if (async) {
                player.runSafely(runnable);
            } else {
                runnable.run();
            }
            return;
        }
        synchronized (this) {
            transactionMap.add(transaction, runnable);
        }
    }

    public void handleNettySyncTransaction(int transaction) {
        /*
         * This code uses a two-pass approach within the synchronized block to prevent CMEs.
         * First we collect and remove the tasks, then execute all collected tasks.
         *
         * The issue:
         *     We cannot execute tasks during iteration because if a runnable modifies transactionMap
         *     or calls addRealTimeTask, it will cause a ConcurrentModificationException.
         *     While only seen on Folia servers, this is theoretically possible everywhere.
         *
         * Why this solution:
         *     Rather than documenting "don't modify transactionMap in runnables" and risking subtle
         *     bugs from future contributions or Check API usage, we prevent the issue entirely
         *     at a small performance cost.
         *
         * Future considerations:
         *     If this becomes a performance bottleneck, we may revisit using a single-pass approach
         *     on non-Folia servers. We could also explore concurrent data structures or parallel
         *     execution, but this would lose the guarantee that transactions are processed in order.
         */
        synchronized (this) {
            tasksToRun.clear();
            transactionMap.drainReady(transaction, tasksToRun);

            for (Runnable runnable : tasksToRun) {
                try {
                    runnable.run();
                } catch (Exception e) {
                    LogUtil.error("An error has occurred when running transactions for player: " + player.user.getName(), e);
                    // Kick the player SO PEOPLE ACTUALLY REPORT PROBLEMS AND KNOW WHEN THEY HAPPEN
                    if (CommonVoidArguments.KICK_ON_TRANSACTION_ERRORS.value()) {
                        player.disconnect(MessageUtil.miniMessage(MessageUtil.replacePlaceholders(player, VoidAPI.INSTANCE.getConfigManager().getDisconnectPacketError())));
                    }
                }
            }
        }
    }
}
