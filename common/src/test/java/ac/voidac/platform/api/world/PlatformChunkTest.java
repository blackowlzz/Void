package ac.voidac.platform.api.world;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlatformChunkTest {

    @Test
    void acceptsOnlyBlocksInsideTheWorldHeight() {
        assertTrue(PlatformChunk.isOutsideHeight(-65, -64, 320));
        assertFalse(PlatformChunk.isOutsideHeight(-64, -64, 320));
        assertFalse(PlatformChunk.isOutsideHeight(319, -64, 320));
        assertTrue(PlatformChunk.isOutsideHeight(320, -64, 320));
        assertFalse(PlatformChunk.isOutsideHeight(255, 0, 256));
        assertTrue(PlatformChunk.isOutsideHeight(256, 0, 256));
    }
}
