package ac.voidac.manager;

import lombok.experimental.UtilityClass;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@UtilityClass
class CheckListeners {
    private static final Map<Listener, Boolean> IMPLEMENTED = new ConcurrentHashMap<>();

    private record Listener(Class<?> type, String method, Class<?> event) {
        private boolean isImplemented() {
            try {
                return !type.getMethod(method, event).getDeclaringClass().isInterface();
            } catch (NoSuchMethodException e) {
                return true;
            }
        }
    }

    @SafeVarargs
    static <T> List<T> implementing(String method, Class<?> event, Collection<? extends T>... groups) {
        List<T> listeners = new ArrayList<>();
        for (Collection<? extends T> group : groups) {
            for (T check : group) {
                if (IMPLEMENTED.computeIfAbsent(new Listener(check.getClass(), method, event), Listener::isImplemented)) {
                    listeners.add(check);
                }
            }
        }
        return listeners;
    }
}
