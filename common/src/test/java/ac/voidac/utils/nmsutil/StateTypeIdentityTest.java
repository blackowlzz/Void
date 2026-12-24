package ac.voidac.utils.nmsutil;

import com.github.retrooper.packetevents.protocol.world.states.type.StateType;
import com.github.retrooper.packetevents.protocol.world.states.type.StateTypes;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StateTypeIdentityTest {
    @Test
    void everyStateTypeHasOneInstance() {
        Set<StateType> seen = new HashSet<>();
        for (StateType type : StateTypes.values()) {
            assertTrue(seen.add(type), type::getName);
            assertSame(type, StateTypes.getByName(type.getName()));
        }
    }
}
