package ac.voidac.manager;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CheckListenersTest {
    private interface Listener {
        default void onReceive(String event) {
        }

        default void onSend(String event) {
        }
    }

    private static class Idle implements Listener {
    }

    private static class Receiving implements Listener {
        @Override
        public void onReceive(String event) {
        }
    }

    private static class InheritedReceiving extends Receiving {
    }

    @Test
    void keepsOverridingListenersInGroupOrder() {
        Listener receiving = new Receiving();
        Listener inherited = new InheritedReceiving();
        List<Listener> listeners = CheckListeners.implementing("onReceive", String.class,
                List.of(new Idle(), inherited), List.of(receiving, new Idle()));
        assertEquals(List.of(inherited, receiving), listeners);
    }

    @Test
    void separatesListenerMethods() {
        List<Listener> listeners = CheckListeners.implementing("onSend", String.class, List.of(new Receiving()));
        assertEquals(List.of(), listeners);
    }
}
