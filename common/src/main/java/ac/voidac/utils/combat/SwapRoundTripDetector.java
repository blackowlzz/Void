package ac.voidac.utils.combat;

public final class SwapRoundTripDetector {
    private final int maxAttackDelay;
    private final int maxReturnDelay;
    private int slot = -1;
    private int originSlot = -1;
    private long swapTick;
    private long firstAttackTick = -1;
    private long lastAttackTick;
    private int streak;
    private int attackDelay = -1;
    private int returnDelay = -1;

    public SwapRoundTripDetector(int maxAttackDelay, int maxReturnDelay) {
        this.maxAttackDelay = maxAttackDelay;
        this.maxReturnDelay = maxReturnDelay;
    }

    public boolean onSlot(long tick, int newSlot) {
        if (newSlot == slot) return false;

        boolean completed = false;
        if (newSlot == originSlot && firstAttackTick >= 0) {
            completed = record((int) (firstAttackTick - swapTick), (int) (tick - lastAttackTick));
            originSlot = -1;
        } else {
            originSlot = slot;
            swapTick = tick;
        }

        firstAttackTick = -1;
        slot = newSlot;
        return completed;
    }

    public void onAttack(long tick) {
        if (originSlot < 0) return;
        if (firstAttackTick < 0) firstAttackTick = tick;
        lastAttackTick = tick;
    }

    public int streak() {
        return streak;
    }

    public int attackDelay() {
        return attackDelay;
    }

    public int returnDelay() {
        return returnDelay;
    }

    public void clearStreak() {
        streak = 0;
        attackDelay = -1;
        returnDelay = -1;
    }

    public void reset() {
        clearStreak();
        originSlot = -1;
        firstAttackTick = -1;
    }

    private boolean record(int attack, int back) {
        if (back == 0) return false;

        if (attack > maxAttackDelay || back > maxReturnDelay) {
            clearStreak();
            return false;
        }

        if (attack == attackDelay && back == returnDelay) {
            streak++;
        } else {
            streak = 1;
            attackDelay = attack;
            returnDelay = back;
        }
        return true;
    }
}
