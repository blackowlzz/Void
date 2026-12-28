package ac.voidac.manager;

import ac.voidac.checks.type.PacketCheck;
import ac.voidac.checks.type.SendsHandled;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

final class SendRoutes {
    private static final PacketType.Play.Server[] TYPES = PacketType.Play.Server.values();
    private static final Map<Class<?>, Set<PacketType.Play.Server>> HANDLED = new ConcurrentHashMap<>();

    private final PacketCheck[] all;
    private final PacketCheck[][] byType = new PacketCheck[TYPES.length][];

    SendRoutes(List<PacketCheck> listeners) {
        all = listeners.toArray(PacketCheck[]::new);
        PacketCheck[] previous = all;
        for (PacketType.Play.Server type : TYPES) {
            PacketCheck[] route = listeners.stream().filter(check -> handles(check, type)).toArray(PacketCheck[]::new);
            if (Arrays.equals(route, previous)) route = previous;
            byType[type.ordinal()] = previous = route;
        }
    }

    PacketCheck[] listenersFor(PacketTypeCommon type) {
        return type instanceof PacketType.Play.Server server ? byType[server.ordinal()] : all;
    }

    private static boolean handles(PacketCheck check, PacketType.Play.Server type) {
        return HANDLED.computeIfAbsent(check.getClass(), SendRoutes::handledTypes).contains(type);
    }

    static Set<PacketType.Play.Server> handledTypes(Class<?> check) {
        try {
            SendsHandled declared = check.getMethod("onPacketSend", PacketSendEvent.class).getAnnotation(SendsHandled.class);
            if (declared == null) return EnumSet.allOf(PacketType.Play.Server.class);
            Set<PacketType.Play.Server> types = EnumSet.noneOf(PacketType.Play.Server.class);
            types.addAll(List.of(declared.value()));
            return types;
        } catch (NoSuchMethodException e) {
            return EnumSet.allOf(PacketType.Play.Server.class);
        }
    }
}
