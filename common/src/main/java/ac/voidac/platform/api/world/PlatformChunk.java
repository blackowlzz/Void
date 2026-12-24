package ac.voidac.platform.api.world;

public interface PlatformChunk {
    int getBlockID(int x, int y, int z);

    static boolean isOutsideHeight(int y, int minHeight, int maxHeight) {
        return y < minHeight || y >= maxHeight;
    }
}
