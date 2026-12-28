package ac.voidac.utils.combat;

public final class TotemReactionDetector {
    private static final int NONE = -1;
    private static final int REACTION_GRACE = 2;
    private static final int UNPROVOKED_GRACE = 10;

    private int popTransaction = NONE;
    private int graceEnd = NONE;

    public void onPop(int sentTransaction) {
        popTransaction = sentTransaction <= graceEnd ? NONE : sentTransaction;
    }

    public boolean onSwap(int receivedTransaction, int sentTransaction) {
        boolean popPending = popTransaction != NONE;
        boolean instant = popPending && receivedTransaction == popTransaction;
        graceEnd = sentTransaction + (popPending ? REACTION_GRACE : UNPROVOKED_GRACE);
        popTransaction = NONE;
        return instant;
    }
}
