package ac.voidac.utils.anticheat;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BedrockPlayersTest {
    @Test
    void floodgateUuidsHaveAZeroMostSignificantHalf() {
        assertTrue(BedrockPlayers.isFloodgate(new UUID(0L, 2535412345678901L)));
    }

    @Test
    void javaUuidsAreNotBedrock() {
        assertFalse(BedrockPlayers.isFloodgate(UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5")));
        assertFalse(BedrockPlayers.isFloodgate(UUID.nameUUIDFromBytes("OfflinePlayer:Steve".getBytes())));
    }

    @Test
    void missingUuidIsNotBedrock() {
        assertFalse(BedrockPlayers.isFloodgate(null));
    }

    @Test
    void geyserPrefixMatchesTheTextualUuidPrefix() {
        long[] mostSignificant = {0L, 1L, Long.MIN_VALUE};
        long[] leastSignificant = {0L, 0x0008_FFFF_FFFF_FFFFL, 0x0009_0000_0000_0000L, 0x0009_01F2_ABCD_1234L,
                0x0009_FFFF_FFFF_FFFFL, 0x000A_0000_0000_0000L, 0x8009_0000_0000_0000L, -1L};
        for (long most : mostSignificant) {
            for (long least : leastSignificant) {
                UUID uuid = new UUID(most, least);
                assertEquals(uuid.toString().startsWith("00000000-0000-0000-0009"), BedrockPlayers.hasGeyserPrefix(uuid));
            }
        }
    }
}
