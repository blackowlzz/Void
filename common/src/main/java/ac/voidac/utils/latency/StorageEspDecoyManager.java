package ac.voidac.utils.latency;

import ac.voidac.VoidAPI;
import ac.voidac.api.config.ConfigManager;
import ac.voidac.platform.api.player.PlatformPlayer;
import ac.voidac.player.VoidPlayer;
import ac.voidac.utils.collisions.CollisionData;
import ac.voidac.utils.collisions.datatypes.CollisionBox;
import ac.voidac.utils.math.VoidMath;
import ac.voidac.utils.nmsutil.Materials;
import com.github.retrooper.packetevents.protocol.world.states.WrappedBlockState;
import com.github.retrooper.packetevents.protocol.world.states.type.StateType;
import com.github.retrooper.packetevents.protocol.world.states.type.StateTypes;
import com.github.retrooper.packetevents.util.Vector3i;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerBlockChange;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;

public final class StorageEspDecoyManager {
    private static final String PERMISSION = "void.storageesp";
    private static final int MAX_OCCLUDING_COUNT = 2;
    private static final int ALWAYS_SHOW_RADIUS = 8;
    private static final int RAYCAST_RADIUS = 80;
    private static final int CHUNK_RADIUS = RAYCAST_RADIUS + 12;
    private static final int VISIBLE_RECHECK_INTERVAL_TICKS = 5;
    private static final int ATTEMPTS_PER_DECOY = 8;

    private final VoidPlayer player;
    private final long sessionSeed;
    private final Long2ObjectOpenHashMap<List<DecoyPlacement>> placements = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectOpenHashMap<List<DecoyPlacement>> shown = new Long2ObjectOpenHashMap<>();

    private volatile boolean active;
    private volatile boolean configEnabled;
    private volatile boolean bypassPermission;
    private StateType[] decoyStates = new StateType[0];
    private int decoysPerChunk;
    private int pendingRespawns;
    private int lastVisibilityTick = Integer.MIN_VALUE;

    public StorageEspDecoyManager(VoidPlayer player) {
        this.player = player;
        this.sessionSeed = mixSeed(player.uuid.getMostSignificantBits(), player.uuid.getLeastSignificantBits(), player.joinTime);
    }

    public void reload(ConfigManager config) {
        boolean enabled = config.getBooleanElse("storage-esp-decoys.enabled", false);
        if (!enabled && !configEnabled) return;

        boolean includeClientSideBlocks = config.getBooleanElse("storage-esp-decoys.include-client-side-blocks", false);
        int count = config.getIntElse("storage-esp-decoys.decoys-per-chunk", 1);
        player.runSafely(() -> {
            restoreShown();
            placements.clear();
            configEnabled = enabled;
            decoysPerChunk = count;
            decoyStates = enabled ? loadDecoyStates(includeClientSideBlocks) : new StateType[0];
            updateActive();
        });
    }

    public void syncFromPlatformPlayer(PlatformPlayer platformPlayer) {
        bypassPermission = platformPlayer != null && platformPlayer.hasPermission(PERMISSION);
        if (configEnabled) player.runSafely(this::updateActive);
    }

    public void syncFromCurrentPermissions() {
        syncFromPlatformPlayer(player.platformPlayer);
    }

    public void tickVisibility() {
        if (!active || pendingRespawns > 0) return;

        int currentTick = VoidAPI.INSTANCE.getTickManager().currentTick;
        if (lastVisibilityTick != Integer.MIN_VALUE && currentTick - lastVisibilityTick < VISIBLE_RECHECK_INTERVAL_TICKS) {
            return;
        }
        refreshVisibleDecoys();
    }

    public void forceVisibilityRefresh() {
        if (active && pendingRespawns == 0) refreshVisibleDecoys();
    }

    public int getDecoyBlockId(int x, int y, int z) {
        if (!active || pendingRespawns > 0) return -1;

        List<DecoyPlacement> decoys = shown.get(CompensatedWorld.chunkPositionToLong(x >> 4, z >> 4));
        if (decoys == null) return -1;
        for (DecoyPlacement decoy : decoys) {
            Vector3i position = decoy.position();
            if (position.getX() == x && position.getY() == y && position.getZ() == z) return decoy.blockId();
        }
        return -1;
    }

    public boolean isActive() {
        return active;
    }

    public boolean isDecoyPosition(int x, int y, int z) {
        return getDecoyBlockId(x, y, z) != -1;
    }

    public void onChunkSent(int chunkX, int chunkZ) {
        forgetChunk(chunkX, chunkZ);
    }

    public void onChunkUnload(int chunkX, int chunkZ) {
        forgetChunk(chunkX, chunkZ);
    }

    public void onRespawnSent() {
        pendingRespawns++;
    }

    public void onRespawnReceived(boolean worldChanged) {
        pendingRespawns--;
        if (!worldChanged) return;
        placements.clear();
        shown.clear();
        lastVisibilityTick = Integer.MIN_VALUE;
    }

    public void restoreAllDecoys() {
        if (configEnabled) player.runSafely(this::restoreShown);
    }

    public void shutdown() {
        configEnabled = false;
        active = false;
    }

    private void updateActive() {
        boolean desired = configEnabled && !bypassPermission && decoysPerChunk > 0;
        if (active == desired) return;

        active = desired;
        lastVisibilityTick = Integer.MIN_VALUE;
        if (!desired) {
            restoreShown();
            placements.clear();
        }
    }

    private void forgetChunk(int chunkX, int chunkZ) {
        if (!active) return;
        long chunkKey = CompensatedWorld.chunkPositionToLong(chunkX, chunkZ);
        placements.remove(chunkKey);
        shown.remove(chunkKey);
    }

    private void restoreShown() {
        if (shown.isEmpty()) return;
        for (List<DecoyPlacement> decoys : shown.values()) {
            for (DecoyPlacement decoy : decoys) writeBlock(decoy.position(), realBlockId(decoy.position()));
        }
        shown.clear();
        player.user.flushPackets();
    }

    private void refreshVisibleDecoys() {
        lastVisibilityTick = VoidAPI.INSTANCE.getTickManager().currentTick;
        placements.keySet().removeIf(chunkKey -> !player.compensatedWorld.chunks.containsKey(chunkKey));
        shown.keySet().removeIf(chunkKey -> !player.compensatedWorld.chunks.containsKey(chunkKey));

        boolean changed = false;
        for (long chunkKey : player.compensatedWorld.chunks.keySet()) {
            changed |= refreshChunk(chunkKey, (int) (chunkKey >> 32), (int) chunkKey);
        }
        if (changed) player.user.flushPackets();
    }

    private boolean refreshChunk(long chunkKey, int chunkX, int chunkZ) {
        List<DecoyPlacement> previous = shown.getOrDefault(chunkKey, List.of());
        if (previous.isEmpty() && !isChunkInRange(chunkX, chunkZ)) return false;

        List<DecoyPlacement> candidates = placements.get(chunkKey);
        if (candidates == null) {
            candidates = buildDecoys(chunkX, chunkZ);
            placements.put(chunkKey, candidates);
        }

        List<DecoyPlacement> next = new ArrayList<>(candidates.size());
        for (DecoyPlacement decoy : candidates) {
            if (shouldShowDecoy(decoy.position())) next.add(decoy);
        }
        if (next.equals(previous)) return false;

        for (DecoyPlacement decoy : previous) {
            if (!next.contains(decoy)) writeBlock(decoy.position(), realBlockId(decoy.position()));
        }
        for (DecoyPlacement decoy : next) {
            if (!previous.contains(decoy)) writeBlock(decoy.position(), decoy.blockId());
        }

        if (next.isEmpty()) {
            shown.remove(chunkKey);
        } else {
            shown.put(chunkKey, next);
        }
        return true;
    }

    private boolean isChunkInRange(int chunkX, int chunkZ) {
        double deltaX = (chunkX << 4) + 8 - player.x;
        double deltaZ = (chunkZ << 4) + 8 - player.z;
        return deltaX * deltaX + deltaZ * deltaZ <= CHUNK_RADIUS * CHUNK_RADIUS;
    }

    private boolean shouldShowDecoy(Vector3i position) {
        int x = position.getX();
        int y = position.getY();
        int z = position.getZ();

        double eyeX = player.x;
        double eyeY = player.y + player.getEyeHeight();
        double eyeZ = player.z;
        double targetX = x + 0.5D;
        double targetY = y + 0.5D;
        double targetZ = z + 0.5D;

        double distanceSquared = VoidMath.square(targetX - eyeX) + VoidMath.square(targetY - eyeY) + VoidMath.square(targetZ - eyeZ);
        return distanceSquared > VoidMath.square(ALWAYS_SHOW_RADIUS)
                && distanceSquared <= VoidMath.square(RAYCAST_RADIUS)
                && !player.antiEspManager.shouldMaskBlock(x, y, z)
                && isBuried(x, y, z)
                && countOccludingBlocks(eyeX, eyeY, eyeZ, targetX, targetY, targetZ, position) > MAX_OCCLUDING_COUNT;
    }

    private boolean isBuried(int x, int y, int z) {
        return isSolidAndOpaque(x, y, z) && isSurroundedBySolidOpaqueBlocks(x, y, z);
    }

    private int countOccludingBlocks(double startX, double startY, double startZ, double endX, double endY, double endZ, Vector3i targetPosition) {
        double deltaX = endX - startX;
        double deltaY = endY - startY;
        double deltaZ = endZ - startZ;

        if (deltaX == 0.0D && deltaY == 0.0D && deltaZ == 0.0D) {
            return 0;
        }

        int currentX = VoidMath.floor(startX);
        int currentY = VoidMath.floor(startY);
        int currentZ = VoidMath.floor(startZ);
        int targetX = targetPosition.getX();
        int targetY = targetPosition.getY();
        int targetZ = targetPosition.getZ();

        int stepX = deltaX > 0.0D ? 1 : deltaX < 0.0D ? -1 : 0;
        int stepY = deltaY > 0.0D ? 1 : deltaY < 0.0D ? -1 : 0;
        int stepZ = deltaZ > 0.0D ? 1 : deltaZ < 0.0D ? -1 : 0;

        double nextBoundaryX = stepX > 0 ? currentX + 1.0D : currentX;
        double nextBoundaryY = stepY > 0 ? currentY + 1.0D : currentY;
        double nextBoundaryZ = stepZ > 0 ? currentZ + 1.0D : currentZ;

        double tDeltaX = stepX == 0 ? Double.POSITIVE_INFINITY : 1.0D / Math.abs(deltaX);
        double tDeltaY = stepY == 0 ? Double.POSITIVE_INFINITY : 1.0D / Math.abs(deltaY);
        double tDeltaZ = stepZ == 0 ? Double.POSITIVE_INFINITY : 1.0D / Math.abs(deltaZ);

        double tMaxX = stepX == 0 ? Double.POSITIVE_INFINITY : Math.abs((nextBoundaryX - startX) / deltaX);
        double tMaxY = stepY == 0 ? Double.POSITIVE_INFINITY : Math.abs((nextBoundaryY - startY) / deltaY);
        double tMaxZ = stepZ == 0 ? Double.POSITIVE_INFINITY : Math.abs((nextBoundaryZ - startZ) / deltaZ);

        int occludingCount = 0;
        while (occludingCount <= MAX_OCCLUDING_COUNT && (currentX != targetX || currentY != targetY || currentZ != targetZ)) {
            if (tMaxX < tMaxY) {
                if (tMaxX < tMaxZ) {
                    currentX += stepX;
                    tMaxX += tDeltaX;
                } else {
                    currentZ += stepZ;
                    tMaxZ += tDeltaZ;
                }
            } else if (tMaxY < tMaxZ) {
                currentY += stepY;
                tMaxY += tDeltaY;
            } else {
                currentZ += stepZ;
                tMaxZ += tDeltaZ;
            }

            if (currentX == targetX && currentY == targetY && currentZ == targetZ) {
                break;
            }

            if (isOccludingBlock(currentX, currentY, currentZ)) {
                occludingCount++;
            }
        }

        return occludingCount;
    }

    private boolean isOccludingBlock(int x, int y, int z) {
        WrappedBlockState block = player.compensatedWorld.getBlock(x, y, z);
        if (block == null || block.getType().isAir()) {
            return false;
        }

        CollisionBox box = CollisionData.getData(block.getType()).getMovementCollisionBox(player, player.getClientVersion(), block, x, y, z);
        return box != null && box.isFullBlock();
    }

    private boolean isSolidAndOpaque(int x, int y, int z) {
        WrappedBlockState block = player.compensatedWorld.getBlock(x, y, z);
        if (block == null || block.getType().isAir()) return false;
        StateType type = block.getType();
        if (Materials.isGlassBlock(type) || Materials.isGlassPane(type)) return false;
        if (type == StateTypes.WATER || type == StateTypes.LAVA) return false;
        CollisionBox box = CollisionData.getData(type).getMovementCollisionBox(player, player.getClientVersion(), block, x, y, z);
        return box != null && box.isFullBlock();
    }

    private boolean isSurroundedBySolidOpaqueBlocks(int x, int y, int z) {
        return isSolidAndOpaque(x + 1, y, z)
            && isSolidAndOpaque(x - 1, y, z)
            && isSolidAndOpaque(x, y + 1, z)
            && isSolidAndOpaque(x, y - 1, z)
            && isSolidAndOpaque(x, y, z + 1)
            && isSolidAndOpaque(x, y, z - 1);
    }

    private List<DecoyPlacement> buildDecoys(int chunkX, int chunkZ) {
        Random random = new Random(mixSeed(sessionSeed, chunkX, chunkZ));
        int lowerY = player.compensatedWorld.getMinHeight() + 4;
        int upperY = Math.max(lowerY + 1, player.compensatedWorld.getMaxHeight() - 5);
        int bandHeight = Math.max(1, (upperY - lowerY + 1) / decoysPerChunk);
        List<DecoyPlacement> built = new ArrayList<>();

        for (int band = 0, bandY = lowerY; band < decoysPerChunk && bandY + bandHeight - 1 <= upperY; band++, bandY += bandHeight) {
            for (int attempt = 0; attempt < ATTEMPTS_PER_DECOY; attempt++) {
                int x = (chunkX << 4) + random.nextInt(16);
                int y = bandY + random.nextInt(bandHeight);
                int z = (chunkZ << 4) + random.nextInt(16);
                if (!isBuried(x, y, z)) continue;

                StateType type = decoyStates[random.nextInt(decoyStates.length)];
                built.add(new DecoyPlacement(new Vector3i(x, y, z), type.createBlockState(CompensatedWorld.blockVersion).getGlobalId()));
                break;
            }
        }
        return built;
    }

    private int realBlockId(Vector3i position) {
        if (player.antiEspManager.shouldMaskBlock(position.getX(), position.getY(), position.getZ())) {
            return player.antiEspManager.getReplacementBlockId();
        }
        return player.compensatedWorld.getBlock(position).getGlobalId();
    }

    private void writeBlock(Vector3i position, int blockId) {
        player.user.writePacketSilently(new WrapperPlayServerBlockChange(position, blockId));
    }

    private StateType[] loadDecoyStates(boolean includeClientSideBlocks) {
        Set<StateType> decoys = Materials.getAntiEspBlocks(includeClientSideBlocks);
        if (decoys.isEmpty()) {
            return new StateType[]{StateTypes.CHEST};
        }

        return decoys.toArray(new StateType[0]);
    }

    private static long mixSeed(long seed, long chunkX, long chunkZ) {
        long value = seed ^ (chunkX * 0x9E3779B97F4A7C15L) ^ (chunkZ * 0xC2B2AE3D27D4EB4FL);
        value ^= value >>> 33;
        value *= 0xff51afd7ed558ccdL;
        value ^= value >>> 33;
        value *= 0xc4ceb9fe1a85ec53L;
        value ^= value >>> 33;
        return value;
    }

    private record DecoyPlacement(Vector3i position, int blockId) {
    }
}
