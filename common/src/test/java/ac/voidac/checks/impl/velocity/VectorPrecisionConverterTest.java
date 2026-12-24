package ac.voidac.checks.impl.velocity;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.PacketEventsAPI;
import com.github.retrooper.packetevents.injector.ChannelInjector;
import com.github.retrooper.packetevents.manager.player.PlayerManager;
import com.github.retrooper.packetevents.manager.protocol.ProtocolManager;
import com.github.retrooper.packetevents.manager.server.ServerManager;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.netty.NettyManager;
import com.github.retrooper.packetevents.util.Vector3d;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VectorPrecisionConverterTest {
    private static PacketEventsAPI<?> originalApi;

    @BeforeAll
    static void installServerVersion() {
        originalApi = PacketEvents.getAPI();
        ServerManager manager = (ServerManager) Proxy.newProxyInstance(ServerManager.class.getClassLoader(), new Class<?>[]{ServerManager.class},
                (proxy, method, args) -> method.getName().equals("getVersion") ? ServerVersion.V_1_21_11 : null);
        PacketEvents.setAPI(new PacketEventsAPI<>() {
            public boolean isLoaded() { return true; }
            public void init() { }
            public boolean isInitialized() { return true; }
            public boolean isTerminated() { return false; }
            public Object getPlugin() { return null; }
            public ServerManager getServerManager() { return manager; }
            public ProtocolManager getProtocolManager() { return null; }
            public PlayerManager getPlayerManager() { return null; }
            public NettyManager getNettyManager() { return null; }
            public ChannelInjector getInjector() { return null; }
        });
    }

    @AfterAll
    static void restoreApi() {
        PacketEvents.setAPI(originalApi);
    }

    @Test
    void roundsToTheNearestLegacyUnitLikeViaBackwards() {
        Vector3d legacy = VectorPrecisionConverter.lpToLegacy(new Vector3d(0.49109, 0.3332, -0.49109));

        assertEquals(3929 / 8000d, legacy.getX());
        assertEquals(2666 / 8000d, legacy.getY());
        assertEquals(-3929 / 8000d, legacy.getZ());
    }

    @Test
    void keepsExactLegacyValues() {
        Vector3d legacy = VectorPrecisionConverter.lpToLegacy(new Vector3d(0.490875, -0.0784, 0));

        assertEquals(3927 / 8000d, legacy.getX());
        assertEquals(-627 / 8000d, legacy.getY());
        assertEquals(0, legacy.getZ());
    }

    @Test
    void clampsToTheShortRange() {
        Vector3d legacy = VectorPrecisionConverter.lpToLegacy(new Vector3d(5, -5, 4.095875));

        assertEquals(Short.MAX_VALUE / 8000d, legacy.getX());
        assertEquals(Short.MIN_VALUE / 8000d, legacy.getY());
        assertEquals(Short.MAX_VALUE / 8000d, legacy.getZ());
    }
}
