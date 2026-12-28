package ac.voidac.bridge;

import org.junit.jupiter.api.Test;

import java.net.Socket;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BridgeClientSocketTest {
    private final BridgeClient client = new BridgeClient();

    @Test
    void refusesASocketFromAnOlderGeneration() {
        Socket current = new Socket();
        Socket stale = new Socket();
        assertTrue(client.adopt(current, 0));
        assertFalse(client.adopt(stale, -1));
        assertTrue(client.confirm(current));
    }

    @Test
    void aStaleSocketCannotReleaseTheCurrentOne() {
        Socket current = new Socket();
        Socket stale = new Socket();
        assertTrue(client.adopt(current, 0));
        client.release(stale);
        assertFalse(client.confirm(stale));
        assertTrue(client.confirm(current));
        client.release(current);
        assertFalse(client.confirm(current));
    }
}
