package ac.voidac.player;

import ac.voidac.VoidAPI;
import ac.voidac.api.AbstractCheck;
import ac.voidac.api.VoidUser;
import ac.voidac.api.PacketWorld;
import ac.voidac.api.config.ConfigManager;
import ac.voidac.api.handler.ResyncHandler;
import ac.voidac.checks.Check;
import ac.voidac.checks.impl.aim.processor.AimProcessor;
import ac.voidac.checks.impl.misc.ClientBrand;
import ac.voidac.checks.impl.misc.TransactionOrder;
import ac.voidac.checks.impl.packetorder.PacketOrderProcessor;
import ac.voidac.events.packets.CheckManagerListener;
import ac.voidac.manager.*;
import ac.voidac.manager.player.features.FeatureManagerImpl;
import ac.voidac.manager.player.handlers.DefaultResyncHandler;
import ac.voidac.manager.player.handlers.NoOpResyncHandler;
import ac.voidac.platform.api.player.PlatformPlayer;
import ac.voidac.predictionengine.EntityFluidInteraction;
import ac.voidac.predictionengine.MovementCheckRunner;
import ac.voidac.predictionengine.PointThreeEstimator;
import ac.voidac.predictionengine.UncertaintyHandler;
import ac.voidac.predictionengine.blockeffects.CompensatedGeysers;
import ac.voidac.predictionengine.blockeffects.PotentSulfurGeyser;
import ac.voidac.manager.AttackCooldownHandler;
import ac.voidac.utils.anticheat.LogUtil;
import ac.voidac.utils.anticheat.MessageUtil;
import ac.voidac.utils.diagnostic.DiagnosticLogger;
import ac.voidac.utils.anticheat.update.BlockBreak;
import ac.voidac.utils.change.PlayerBlockHistory;
import ac.voidac.utils.collisions.datatypes.SimpleCollisionBox;
import ac.voidac.utils.data.*;
import ac.voidac.utils.data.packetentity.PacketEntity;
import ac.voidac.utils.data.packetentity.PacketEntityHappyGhast;
import ac.voidac.utils.data.packetentity.PacketEntityNautilus;
import ac.voidac.utils.data.packetentity.PacketEntitySelf;
import ac.voidac.utils.data.tags.SyncedTags;
import ac.voidac.utils.enums.FluidTag;
import ac.voidac.utils.enums.Pose;
import ac.voidac.utils.latency.*;
import ac.voidac.utils.math.VoidMath;
import ac.voidac.utils.math.Location;
import ac.voidac.utils.math.TrigHandler;
import ac.voidac.utils.math.Vector3dm;
import ac.voidac.utils.nmsutil.BlockProperties;
import ac.voidac.utils.nmsutil.Collisions;
import ac.voidac.utils.nmsutil.GetBoundingBox;
import ac.voidac.utils.nmsutil.Materials;
import ac.voidac.utils.viaversion.ViaVersionUtil;
import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.protocol.entity.EntityPositionData;
import com.github.retrooper.packetevents.netty.channel.ChannelHelper;
import com.github.retrooper.packetevents.protocol.ConnectionState;
import com.github.retrooper.packetevents.protocol.attribute.Attributes;
import com.github.retrooper.packetevents.protocol.component.ComponentTypes;
import com.github.retrooper.packetevents.protocol.component.builtin.item.ItemEquippable;
import com.github.retrooper.packetevents.protocol.entity.type.EntityType;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.item.type.ItemTypes;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.protocol.player.EquipmentSlot;
import com.github.retrooper.packetevents.protocol.player.GameMode;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.protocol.world.BlockFace;
import com.github.retrooper.packetevents.protocol.world.dimension.DimensionType;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.util.Vector3i;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.*;
import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.Protocol;
import com.viaversion.viaversion.api.protocol.ProtocolPathEntry;
import com.viaversion.viaversion.api.protocol.packet.PacketTracker;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import io.github.retrooper.packetevents.adventure.serializer.legacy.LegacyComponentSerializer;
import io.netty.channel.Channel;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.objects.Object2DoubleArrayMap;
import it.unimi.dsi.fastutil.objects.Object2DoubleMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import lombok.Getter;
import lombok.Setter;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TranslatableComponent;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

// Everything in this class should be sync'd to the anticheat thread.
// Put variables sync'd to the netty thread in PacketStateData
// Variables that need lag compensation should have their own class
// Soon there will be a generic class for lag compensation
public class VoidPlayer implements VoidUser {
    public final UUID uuid;
    public final User user;
    public int entityID;
    public @Nullable PlatformPlayer platformPlayer;
    // Start transaction handling stuff
    // Determining player ping
    // The difference between keepalive and transactions is that keepalive is async while transactions are sync
    public final Queue<Pair<Short, Long>> transactionsSent = new ConcurrentLinkedQueue<>();
    public final Set<Short> didWeSendThatTrans = ConcurrentHashMap.newKeySet();
    // Cheat clients fingerprint anticheats by the transaction ids they see: a constant
    // step from a known starting point names the plugin outright. Random start, random
    // step, per player. Stays negative and inside short range, which is all the rest of
    // the code cares about, and ids are matched by equality so the gaps mean nothing.
    private final AtomicInteger transactionIDCounter = new AtomicInteger(ThreadLocalRandom.current().nextInt(64, 2048));
    public final AtomicInteger lastTransactionSent = new AtomicInteger(0);
    public final AtomicInteger lastTransactionReceived = new AtomicInteger(0);
    public final TransactionDiagnostics transactionDiagnostics = new TransactionDiagnostics();
    // End transaction handling stuff
    // Manager like classes
    public final CheckManager checkManager;
    public final AttackCooldownHandler attackCooldown;
    public final PunishmentManager punishmentManager;
    public final MovementCheckRunner movementCheckRunner;
    public final SyncedTags tagManager;
    // End manager like classes
    public Vector3dm clientVelocity = new Vector3dm();
    private PacketTracker viaPacketTracker;
    public final PacketOrderProcessor packetOrderProcessor = new PacketOrderProcessor(this);
    private long transactionPing = 0;
    public long lastTransSent = 0;
    public long lastTransReceived = 0;
    private long playerClockAtLeast = System.nanoTime();
    public double lastWasClimbing = 0;
    public boolean canSwimHop = false;
    public int riptideSpinAttackTicks = 0;
    public int powderSnowFrozenTicks = 0;
    public boolean hasGravity = true;
    public final long joinTime = System.currentTimeMillis();
    public boolean playerEntityHasGravity = true;
    public VectorData predictedVelocity = new VectorData(new Vector3dm(), VectorData.VectorType.Normal);
    public Vector3dm actualMovement = new Vector3dm();
    public Vector3dm stuckSpeedMultiplier = new Vector3dm(1, 1, 1);
    public final UncertaintyHandler uncertaintyHandler;
    // Null unless diagnostic-logger.enabled=true in config
    public @Nullable DiagnosticLogger diagnosticLogger;
    public Vector3dm predictionStartVelocity = new Vector3dm();
    public double predictionStartY;
    public Vector3dm lastUncertaintyMin = new Vector3dm();
    public Vector3dm lastUncertaintyMax = new Vector3dm();
    public Vector3dm bestUncertaintyMin = new Vector3dm();
    public Vector3dm bestUncertaintyMax = new Vector3dm();
    public double gravity;
    public float friction;
    public double speed;
    public Vector3d filterMojangStupidityOnMojangStupidity = new Vector3d();
    public double x;
    public double y;
    public double z;
    public double lastX;
    public double lastY;
    public double lastZ;
    // mojang uses xRot pitch and yRot for yaw
    public float yaw;
    public float pitch;
    public float lastYaw;
    public float lastPitch;
    public boolean onGround;
    public boolean lastOnGround;
    public boolean isSneaking;
    public boolean wasSneaking;
    public boolean isSprinting;
    public boolean lastSprinting;
    // The client updates sprinting attribute at end of each tick
    // Don't false if the server update's the player's sprinting status
    public boolean lastSprintingForSpeed;
    public boolean isFlying;
    public boolean canFly;
    public boolean wasFlying;
    public boolean isSwimming;
    public boolean wasSwimming;
    public boolean isClimbing;
    public boolean isGliding;
    public boolean wasGliding;
    public boolean isRiptidePose = false;
    public double fallDistance;
    public SimpleCollisionBox boundingBox = GetBoundingBox.getBoundingBoxFromPosAndSizeRaw(x, y, z, 0.6f, 1.8f);
    public Pose pose = Pose.STANDING;
    public Pose lastPose = Pose.STANDING;
    // Determining slow movement has to be done before pose is updated
    public boolean isSlowMovement = false;
    public boolean isInBed = false;
    public boolean lastInBed = false;
    public int food = 20;
    public float depthStriderLevel;
    public float sneakingSpeedMultiplier = 0.3f;
    public float flySpeed;
    public final VehicleData vehicleData = new VehicleData();
    // The client claims this
    public boolean clientClaimsLastOnGround;
    // Set from base tick
    public boolean wasTouchingWater = false;
    public boolean wasWasTouchingWater = false;
    public boolean wasTouchingLava = false;
    public boolean wasEyeInWater = false;
    public FluidTag fluidOnEyes;
    public boolean softHorizontalCollision;
    public boolean horizontalCollision;
    public boolean verticalCollision;
    public boolean clientControlledVerticalCollision;
    // Okay, this is our 0.03 detection
    //
    // couldSkipTick determines if an input could have resulted in the player skipping a tick < 0.03
    //
    // skippedTickInActualMovement determines if, relative to actual movement, the player didn't move enough
    // and a 0.03 vector was "close enough" to be an accurate prediction
    public boolean couldSkipTick = false;
    // This determines if the
    public boolean skippedTickInActualMovement = false;
    // You cannot initialize everything here for some reason
    public final LastInstanceManager lastInstanceManager;
    public final CompensatedFireworks fireworks;
    public final CompensatedWorld compensatedWorld;
    public final CompensatedGeysers compensatedGeysers = new CompensatedGeysers();
    public final CompensatedEntities compensatedEntities;
    public final CompensatedDashableEntities dashableEntities;
    public final CompensatedInventory inventory;
    public final LatencyUtils latencyUtils = new LatencyUtils(this);
    public final PointThreeEstimator pointThreeEstimator;
    public final TrigHandler trigHandler = new TrigHandler(this);
    public final PacketStateData packetStateData = new PacketStateData();
    // Keep track of basetick stuff
    public Vector3dm baseTickAddition = new Vector3dm();
    public Vector3dm baseTickWaterPushing = new Vector3dm();
    public Vector3dm baseTickApplied = new Vector3dm();
    public Vector3dm startTickClientVel = new Vector3dm();
    public double preMoveY = Double.NaN;
    // For syncing the player's full swing in 1.9+
    public int movementPackets = 0;
    public VelocityData firstBreadKB = null;
    public VelocityData likelyKB = null;
    public VelocityData firstBreadExplosion = null;
    public VelocityData likelyExplosions = null;
    public int minAttackSlow = 0;
    public int maxAttackSlow = 0;
    public GameMode gamemode;
    public DimensionType dimensionType;
    public @Nullable String worldName;
    public Vector3d bedPosition;
    public final CoordinateShift coordinateShift = new CoordinateShift();
    public long lastBlockPlaceUseItem = 0;
    public final AtomicInteger cancelledPackets = new AtomicInteger(0);
    public MainSupportingBlockData mainSupportingBlockData = new MainSupportingBlockData(null, false);
    public final Object2DoubleMap<FluidTag> fluidHeight = new Object2DoubleArrayMap<>(2);
    // possibleEyeHeights[0] = Standing eye heights, [1] = Sneaking. [2] = Elytra, Swimming, and Riptide Trident which only exists in 1.9+
    public final double[][] possibleEyeHeights = new double[3][];
    public final Queue<BlockPlaceSnapshot> placeUseItemPackets = new LinkedBlockingQueue<>();
    public final Queue<BlockBreak> queuedBreaks = new LinkedBlockingQueue<>();
    public final PlayerBlockHistory blockHistory = new PlayerBlockHistory();
    public final ArrayDeque<RotationData> pendingRotations = new ArrayDeque<>();
    public final CompensatedCameraEntity cameraEntity;
    public final StorageEspDecoyManager storageEspDecoyManager;
    public final AntiEspManager antiEspManager;
    @Getter @Setter private ResyncHandler resyncHandler = VoidAPI.INSTANCE.getConfigManager().getConfig().getBooleanElse("disable-default-resync-handler", false) ? NoOpResyncHandler.INSTANCE : new DefaultResyncHandler(this);
    @Getter private final FeatureManagerImpl featureManager = new FeatureManagerImpl(this);
    public boolean serverOpenedInventoryThisTick;
    // start config
    private boolean debugPacketCancel = false;
    private int spamThreshold = 100;
    private int maxTransactionTime = 60;
    private int maxFrozenClientTime = 300;
    @Getter private boolean ignoreDuplicatePacketRotation = false;
    @Getter private boolean experimentalChecks = false;
    @Getter private boolean cancelDuplicatePacket = true;
    @Getter @Setter private boolean exemptElytra = false;
    @Getter @Setter private boolean forceStuckSpeed = true;
    @Getter @Setter private boolean forceSlowMovement = true;
    @Getter private boolean resetItemUsageOnAttack;
    @Getter private boolean resetItemUsageOnItemUpdate;
    @Getter private boolean resetItemUsageOnSlotChange;
    @Getter private boolean resetItemUsageOnItemUse;
    @Getter private boolean coordinateOffsetCompat;
    public boolean viaAttenuation, viaElytraAttenuation;
    // end config
    public boolean noModifyPacketPermission = false;
    public boolean noSetbackPermission = false;
    public boolean connectedThroughViaProxy = false;

    /** True if this player's packets are being translated by ViaVersion, either on a proxy
     *  (connectedThroughViaProxy) or because ViaVersion is installed on this server and the
     *  client version differs from the server version. */
    public boolean isVersionTranslated() {
        return connectedThroughViaProxy ||
               (ViaVersionUtil.isAvailable &&
                getClientVersion().getProtocolVersion() != PacketEvents.getAPI().getServerManager().getVersion().getProtocolVersion());
    }

    // This variable is for support with test servers that want to be able to disable void
    // Void disabler 2022 still working!
    public boolean disableVoid = false;
    public final ArrayDeque<Movement> movementThisTick = new ArrayDeque<>(8);
    public final List<Movement> finalMovementsThisTick = new ObjectArrayList<>();
    public final LongSet visitedBlocks = new LongOpenHashSet();
    private @Nullable UserConnection viaUserConnection;
    public boolean wasLastPredictionCompleteChecked;
    public boolean isJumping;
    public boolean lastJumping;
    public EntityFluidInteraction fluidInteraction = new EntityFluidInteraction(this, FluidTag.WATER, FluidTag.LAVA);
    public boolean canFloatWhileRidden = false;
    public boolean intersectedWithNetherPortal = false;

    public VoidPlayer(@NotNull User user) {
        this.user = user;
        this.uuid = user.getUUID();
        fireworks = new CompensatedFireworks(this); // Must be before checkmanager
        inventory = new CompensatedInventory(this);

        compensatedWorld = new CompensatedWorld(this);
        compensatedEntities = new CompensatedEntities(this);
        dashableEntities = new CompensatedDashableEntities();
        cameraEntity = new CompensatedCameraEntity(this);

        lastInstanceManager = new LastInstanceManager(this);
        attackCooldown = new AttackCooldownHandler(this);
        checkManager = new CheckManager(this);
        punishmentManager = new PunishmentManager(this);
        storageEspDecoyManager = new StorageEspDecoyManager(this);
        antiEspManager = new AntiEspManager(this);
        this.tagManager = new SyncedTags(this); // must be after this.user = user
        movementCheckRunner = new MovementCheckRunner(this);

        uncertaintyHandler = new UncertaintyHandler(this); // must be after checkmanager
        pointThreeEstimator = new PointThreeEstimator(this);

        ConfigManager diagConfig = VoidAPI.INSTANCE.getConfigManager().getConfig();
        if (diagConfig.getBooleanElse("diagnostic-logger.enabled", false)) {
            int queueCap = diagConfig.getIntElse("diagnostic-logger.queue-capacity", 4096);
            diagnosticLogger = new DiagnosticLogger(
                    VoidAPI.INSTANCE.getVoidPlugin().getDataFolder(), this, queueCap);
        }

        if (getClientVersion().isNewerThanOrEquals(ClientVersion.V_1_14)) {
            final float scale = (float) compensatedEntities.self.getAttributeValue(Attributes.SCALE);
            possibleEyeHeights[2] = new double[]{0.4 * scale, 1.62 * scale, 1.27 * scale}; // Elytra, standing, sneaking (1.14)
            possibleEyeHeights[1] = new double[]{1.27 * scale, 1.62 * scale, 0.4 * scale}; // sneaking (1.14), standing, Elytra
            possibleEyeHeights[0] = new double[]{1.62 * scale, 1.27 * scale, 0.4 * scale}; // standing, sneaking (1.14), Elytra
        } else if (getClientVersion().isNewerThanOrEquals(ClientVersion.V_1_9)) { // standing, sneaking Elytra
            possibleEyeHeights[2] = new double[]{0.4, 1.62, 1.54}; // Elytra, standing, sneaking (1.13)
            possibleEyeHeights[1] = new double[]{1.54, 1.62, 0.4}; // sneaking (1.9-1.13), standing, Elytra
            possibleEyeHeights[0] = new double[]{1.62, 1.54, 0.4}; // standing, sneaking (1.9-1.13), Elytra
        } else {
            possibleEyeHeights[1] = new double[]{(double) (1.62f - 0.08f), (double) (1.62f)}; // sneaking, standing
            possibleEyeHeights[0] = new double[]{(double) (1.62f), (double) (1.62f - 0.08f)}; // standing, sneaking
        }

        // reload last
        reload();
    }

    public void onPacketCancel() {
        if (spamThreshold != -1 && cancelledPackets.incrementAndGet() > spamThreshold) {
            LogUtil.info("Disconnecting " + getName() + " for spamming invalid packets, packets cancelled within a second " + cancelledPackets);
            disconnect(MessageUtil.miniMessage(MessageUtil.replacePlaceholders(this, VoidAPI.INSTANCE.getConfigManager().getDisconnectClosed())));
            cancelledPackets.set(0);

            if (debugPacketCancel) {
                try {
                    throw new Exception();
                } catch (Exception e) {
                    LogUtil.error("Stacktrace for onPacketCancel (debug-packet-cancel=true)", e);
                }
            }
        }
    }

    public Set<VectorData> getPossibleVelocities() {
        Set<VectorData> set = new HashSet<>();

        if (firstBreadKB != null) {
            set.add(new VectorData(firstBreadKB.vector.clone(), VectorData.VectorType.Knockback).returnNewModified(VectorData.VectorType.FirstBreadKnockback));
        }

        if (likelyKB != null) {
            // Allow water pushing to affect knockback
            set.add(new VectorData(likelyKB.vector.clone(), VectorData.VectorType.Knockback));
        }

        set.addAll(getPossibleVelocitiesMinusKnockback());
        return set;
    }

    public Set<VectorData> getPossibleVelocitiesMinusKnockback() {
        Set<VectorData> possibleMovements = new HashSet<>();
        possibleMovements.add(new VectorData(clientVelocity, VectorData.VectorType.Normal));

        // A player cannot swim hop (> 0 y vel) and be on the ground
        // Fixes bug with underwater stepping movement being confused with swim hopping movement
        if (canSwimHop && !onGround) {
            Vector3dm vector = clientVelocity.clone().setY(0.30000001192092896 + (canFloatWhileRidden ? 0.03999999910593033 : 0.0));
            if (getClientVersion().isNewerThanOrEquals(ClientVersion.V_1_21_2)) {
                Collisions.resolveBlockEffects(this, vector, true, finalMovementsThisTick);
            }

            if (getClientVersion().isNewerThanOrEquals(ClientVersion.V_26_2)) {
                PotentSulfurGeyser.launchEntityTicker(this, vector, false);
            }

            vector.setY(vector.getY() + baseTickApplied.getY());
            possibleMovements.add(new VectorData(vector, VectorData.VectorType.Swimhop));
        }

        // If the player has that client sided riptide thing and has colliding with an entity
        // This was determined in the previous tick but whatever just include the 2 ticks around it
        // for a bit of safety as I doubt people will try to bypass this, it would be a very useless cheat
        if (riptideSpinAttackTicks >= 0 && Collections.max(uncertaintyHandler.riptideEntities) > 0) {
            possibleMovements.add(new VectorData(clientVelocity.clone().multiply(-0.2), VectorData.VectorType.Trident));
        }

        if (lastWasClimbing != 0) {
            Vector3dm vector = clientVelocity.clone().setY(lastWasClimbing);
            if (getClientVersion().isNewerThanOrEquals(ClientVersion.V_1_21_2)) {
                Collisions.resolveBlockEffects(this, vector, true, finalMovementsThisTick);
            }

            if (getClientVersion().isNewerThanOrEquals(ClientVersion.V_26_2)) {
                PotentSulfurGeyser.launchEntityTicker(this, vector, false);
            }

            vector.setY(vector.getY() + baseTickApplied.getY());
            possibleMovements.add(new VectorData(vector, VectorData.VectorType.Climbable));
        }

        // Knockback takes precedence over piston pushing in my testing
        // It's very difficult to test precedence so if there's issues with this bouncy implementation let me know
        for (VectorData data : new HashSet<>(possibleMovements)) {
            for (BlockFace direction : uncertaintyHandler.slimePistonBounces) {
                if (direction.getModX() != 0) {
                    possibleMovements.add(data.returnNewModified(data.vector.clone().setX(direction.getModX()), VectorData.VectorType.SlimePistonBounce));
                } else if (direction.getModY() != 0) {
                    possibleMovements.add(data.returnNewModified(data.vector.clone().setY(direction.getModY()), VectorData.VectorType.SlimePistonBounce));
                } else if (direction.getModZ() != 0) {
                    possibleMovements.add(data.returnNewModified(data.vector.clone().setZ(direction.getModZ()), VectorData.VectorType.SlimePistonBounce));
                }
            }
        }

        return possibleMovements;
    }

    // Players can get 0 ping by repeatedly sending invalid transaction packets, but that will only hurt them
    // The design is allowing players to miss transaction packets, which shouldn't be possible
    // But if some error made a client miss a packet, then it won't hurt them too bad.
    // Also it forces players to take knockback
    public boolean addTransactionResponse(short id) {
        Pair<Short, Long> data = null;
        boolean hasID = false;
        int skipped = 0;
        for (Pair<Short, Long> iterator : transactionsSent) {
            if (iterator.first() == id) {
                hasID = true;
                break;
            }
            skipped++;
        }

        if (hasID) {
            // Transactions that we send don't count towards total limit
            if (viaPacketTracker != null) viaPacketTracker.setIntervalPackets(viaPacketTracker.getIntervalPackets() - 1);

            if (skipped > 0 && System.currentTimeMillis() - joinTime > 5000)
                checkManager.getCheck(TransactionOrder.class).flagAndAlert("skipped=" + skipped);

            do {
                data = transactionsSent.poll();
                if (data == null)
                    break;

                lastTransactionReceived.incrementAndGet();
                lastTransReceived = System.currentTimeMillis();
                transactionPing = (System.nanoTime() - data.second());
                playerClockAtLeast = data.second();
            } while (data.first() != id);

            // A transaction means a new tick, so handle any block interactions
            CheckManagerListener.handleQueuedPlaces(this, false, 0, 0, System.currentTimeMillis());
            CheckManagerListener.handleQueuedBreaks(this, false, 0, 0);
            latencyUtils.handleNettySyncTransaction(lastTransactionReceived.get());
        }

        // Were we the ones who sent the packet?
        return data != null;
    }

    public void baseTickAddWaterPushing(Vector3dm vector) {
        baseTickWaterPushing.add(vector);
    }

    public void baseTickAddVector(Vector3dm vector) {
        clientVelocity.add(vector);
        baseTickApplied.add(vector);
    }

    public void trackBaseTickAddition(Vector3dm vector) {
        baseTickAddition.add(vector);
    }

    public float getMaxUpStep() {
        final PacketEntitySelf self = compensatedEntities.self;
        final PacketEntity riding = self.getRiding();
        if (riding == null) return (float) self.getAttributeValue(Attributes.STEP_HEIGHT);

        if (riding.isBoat) {
            return 0f;
        }

        float value = (float) riding.getAttributeValue(Attributes.STEP_HEIGHT);
        if (riding.isHappyGhast) {
            return ((PacketEntityHappyGhast) riding).isControllingPassenger() ? Math.max(value, 1.0F) : value;
        }

        // Pigs, horses, striders, and other vehicles all have 1 stepping height by default
        return value;
    }

    public void sendTransaction() {
        sendTransaction(false);
    }

    public void sendTransaction(boolean async) {
        sendTransaction(async, false);
    }

    void sendTransaction(boolean async, boolean flush) {
        // don't send transactions outside PLAY phase
        // Sending in non-play corrupts the pipeline, don't waste bandwidth when anticheat disabled
        if (user.getEncoderState() != ConnectionState.PLAY) return;

        // Send a packet once every 15 seconds to avoid any memory leaks
        if (disableVoid && (System.nanoTime() - getPlayerClockAtLeast()) > 15e9) {
            return;
        }

        lastTransSent = System.currentTimeMillis();
        short transactionID = (short) (-1 * (transactionIDCounter.getAndAdd(ThreadLocalRandom.current().nextInt(1, 3)) & 0x7FFF));
        try {

            PacketWrapper<?> packet;
            if (PacketEvents.getAPI().getServerManager().getVersion().isNewerThanOrEquals(ServerVersion.V_1_17)) {
                packet = new WrapperPlayServerPing(transactionID);
            } else {
                packet = new WrapperPlayServerWindowConfirmation((byte) 0, transactionID, false);
            }

            if (async) {
                runSafely(() -> {
                    addTransactionSend(transactionID);
                    if (flush) user.sendPacket(packet);
                    else user.writePacket(packet);
                });
            } else {
                addTransactionSend(transactionID);
                if (flush) user.sendPacket(packet);
                else user.writePacket(packet);
            }
        } catch (Exception ignored) {
            // Packet write may fail if the channel is closed mid-send (e.g. ProtocolLib/ViaVersion pipeline teardown)
        }
    }

    public void addTransactionSend(short id) {
        didWeSendThatTrans.add(id);
    }

    public double getEyeHeight() {
        // scale moves your eyes too, and forgetting it throws reach off
        return getClientVersion().isNewerThanOrEquals(ClientVersion.V_1_9)
                ? compensatedEntities.self.getAttributeValue(Attributes.SCALE) * pose.eyeHeight
                : isSneaking ? 1.54f : 1.62f;
    }

    private final AtomicBoolean hasDisconnected = new AtomicBoolean(false);

    public long getPlayerClockAtLeast() {
        if (lastTransactionSent.get() == 0) {
            playerClockAtLeast = System.nanoTime();
        }
        return playerClockAtLeast;
    }

    public boolean isTransactionClockExpired(long now) {
        return now - getPlayerClockAtLeast() > maxTransactionTime * 1e9;
    }

    public void timedOut() {
        if (hasDisconnected.get()) return;
        long now = System.currentTimeMillis();
        LogUtil.warn("Transaction timeout for " + user.getProfile().getName()
                + ": sent=" + lastTransactionSent.get()
                + ", received=" + lastTransactionReceived.get()
                + ", pending=" + transactionsSent.size()
                + ", lastSendMs=" + (lastTransSent == 0 ? -1 : now - lastTransSent)
                + ", lastResponseMs=" + (lastTransReceived == 0 ? -1 : now - lastTransReceived)
                + ", clockAgeMs=" + (System.nanoTime() - getPlayerClockAtLeast()) / 1_000_000L
                + ", " + transactionDiagnostics.describe(System.nanoTime()));
        disconnect(MessageUtil.miniMessage(MessageUtil.replacePlaceholders(this, VoidAPI.INSTANCE.getConfigManager().getDisconnectTimeout())));
    }

    public void disconnect(Component reason) {
        if (!hasDisconnected.compareAndSet(false, true)) {
            return;
        }

        String textReason;
        if (reason instanceof TranslatableComponent translatableComponent) {
            textReason = translatableComponent.key();
        } else {
            textReason = LegacyComponentSerializer.legacySection().serialize(reason);
        }
        LogUtil.info("Disconnecting " + user.getProfile().getName() + " for " + MessageUtil.stripColor(textReason));
        try {
            user.sendPacket(new WrapperPlayServerDisconnect(reason));
        } catch (Exception ignored) { // There may (?) be an exception if the player is in the wrong state...
            LogUtil.warn("Failed to send disconnect packet to disconnect " + user.getProfile().getName() + "! Disconnecting anyways.");
        }
        user.closeConnection();
        if (platformPlayer != null) {
            VoidAPI.INSTANCE.getScheduler().getEntityScheduler().execute(platformPlayer, VoidAPI.INSTANCE.getVoidPlugin(),
                    () -> platformPlayer.kickPlayer(textReason), null, 1);
        }
    }

    public void pollData() {
        // Send a transaction at least once a tick, for timer and post check purposes
        // Don't be the first to send the transaction, or we will stack overflow
        //
        // This will only really activate if there's no entities around the player being tracked
        // 80 is a magic value that is roughly every other tick, we don't want to spam too many packets.
        long now = System.nanoTime();
        boolean clientFrozen = transactionDiagnostics.isClientFrozen(now)
                && now - getPlayerClockAtLeast() < maxFrozenClientTime * 1e9;
        long heartbeatIntervalMs = clientFrozen ? 1000 : 80;
        if (lastTransSent != 0 && lastTransSent + heartbeatIntervalMs < System.currentTimeMillis()) {
            sendTransaction(true, true);
        }
        if (!clientFrozen && isTransactionClockExpired(now)) {
            timedOut();
        }

        if (!VoidAPI.INSTANCE.getPlayerDataManager().shouldCheck(user)) {
            VoidAPI.INSTANCE.getPlayerDataManager().remove(user);
        }

        if (viaPacketTracker == null && ViaVersionUtil.isAvailable && uuid != null) {
            final UserConnection connection = getViaUserConnection();
            viaPacketTracker = connection != null ? connection.getPacketTracker() : null;
        }

        if (uuid != null && this.platformPlayer == null) {
            this.platformPlayer = VoidAPI.INSTANCE.getPlatformPlayerFactory().getFromUUID(uuid);
            updatePermissions();
        }

        // Datastore session heartbeat: throttled internally to once per
        // `database.session.heartbeat-interval-ms`, so this runs every tick
        // but only emits a row upsert every N seconds. Bounds how stale
        // last_activity_epoch_ms can be when the server crashes.
        if (uuid != null) {
            VoidAPI.INSTANCE.getDataStoreLifecycle().sessionTracker()
                    .pollHeartbeat(uuid, System.currentTimeMillis());
        }
    }

    public void updateVelocityMovementSkipping() {
        if (!couldSkipTick) {
            couldSkipTick = pointThreeEstimator.determineCanSkipTick(BlockProperties.getFrictionInfluencedSpeed((float) (speed * (isSprinting ? 1.3 : 1)), this), getPossibleVelocitiesMinusKnockback());
        }

        Set<VectorData> knockback = new HashSet<>();
        if (firstBreadKB != null) knockback.add(new VectorData(firstBreadKB.vector, VectorData.VectorType.Knockback));
        if (likelyKB != null) knockback.add(new VectorData(likelyKB.vector, VectorData.VectorType.Knockback));

        boolean kbPointThree = pointThreeEstimator.determineCanSkipTick(BlockProperties.getFrictionInfluencedSpeed((float) (speed * (isSprinting ? 1.3 : 1)), this), knockback);
        checkManager.getKnockbackHandler().setPointThree(kbPointThree);

        Set<VectorData> explosion = new HashSet<>();
        if (firstBreadExplosion != null)
            explosion.add(new VectorData(firstBreadExplosion.vector, VectorData.VectorType.Explosion));
        if (likelyExplosions != null)
            explosion.add(new VectorData(likelyExplosions.vector, VectorData.VectorType.Explosion));

        boolean explosionPointThree = pointThreeEstimator.determineCanSkipTick(BlockProperties.getFrictionInfluencedSpeed((float) (speed * (isSprinting ? 1.3 : 1)), this), explosion);
        checkManager.getExplosionHandler().setPointThree(explosionPointThree);

        if (kbPointThree || explosionPointThree) {
            uncertaintyHandler.lastPointThree.reset();
        }
    }

    // TODO: Create a configurable timer for this
    @Override
    public void updatePermissions() {
        if (platformPlayer == null) return;
        try {
            VoidAPI.INSTANCE.getScheduler().getEntityScheduler().execute(platformPlayer, VoidAPI.INSTANCE.getVoidPlugin(), () -> {
                this.noModifyPacketPermission = platformPlayer.hasPermission("void.nomodifypacket");
                this.noSetbackPermission = platformPlayer.hasPermission("void.nosetback");
                storageEspDecoyManager.syncFromCurrentPermissions();
                for (AbstractCheck check : checkManager.allChecks.values()) {
                    if (check instanceof Check c) {
                        c.updatePermissions();
                    }
                }
            }, null, 0);
        } catch (Exception e) {
            LogUtil.error("Failed to update permissions for " + getName() + "!", e);
        }
    }

    public boolean isPointThree() {
        return getClientVersion().isOlderThan(ClientVersion.V_1_18_2);
    }

    public double getMovementThreshold() {
        return isPointThree() ? 0.03 : 0.0002;
    }

    public ClientVersion getClientVersion() {
        // If temporarily null, assume server version...
        return Objects.requireNonNullElseGet(user.getClientVersion(), () -> ClientVersion.getById(PacketEvents.getAPI().getServerManager().getVersion().getProtocolVersion()));
    }

    // Alright, someone at mojang decided to not send a flying packet every tick with 1.9
    // Thanks for wasting my time to save 1 MB an hour
    //
    // MEANING, to get an "acceptable" 1.9+ reach check, we must only treat it like a 1.8 clients
    // when it is acting like one and sending a packet every tick.
    //
    // There are two predictable scenarios where this happens:
    // 1. The player moves more than 0.03/0.0002 blocks every tick
    //     - This code runs after the prediction engine to prevent a false when immediately switching back to 1.9-like movements
    //     - 3 ticks is a magic value, but it should buffer out incorrect predictions somewhat.
    // 2. The player is in a vehicle
    public boolean isTickingReliablyFor(int ticks) {
        if (!cameraEntity.isSelf()) return false;

        // 1.21.2+: Tick end packet, on servers 1.21.2+
        // 1.8-: Flying packet
        return !canSkipTicks() || (inVehicle()
                || !uncertaintyHandler.lastPointThree.hasOccurredSince(ticks))
                && !uncertaintyHandler.lastVehicleSwitch.hasOccurredSince(1);
    }

    public boolean inVehicle() {
        return compensatedEntities.self.inVehicle();
    }

    public PacketEntity getVehicle() {
        return compensatedEntities.self.riding;
    }

    public EntityType getVehicleType() {
        return inVehicle() ? getVehicle().type : null;
    }

    public double[] getPossibleEyeHeights() { // We don't return sleeping eye height
        // 1.8 Players once again ruin my clean switch-case
        if (this.getClientVersion().isOlderThan(ClientVersion.V_1_9)) {
            return this.isSneaking ? this.possibleEyeHeights[1] : this.possibleEyeHeights[0];
        } else {
            // 1.8 players just have their pose set to standing all the time
            return switch (pose) {
                case FALL_FLYING, // Elytra gliding
                     SPIN_ATTACK, // Riptide trident
                     SWIMMING -> // Swimming (includes crawling in 1.14+)
                        this.possibleEyeHeights[2]; // [swimming/gliding/riptide height, standing height, sneaking height]
                case NINE_CROUCHING, CROUCHING -> this.possibleEyeHeights[1]; // [sneaking height, standing height, swimming/gliding/riptide height]
                default -> this.possibleEyeHeights[0]; // [standing height, sneaking height, swimming/gliding/riptide height]
            };
        }
    }

    @Override
    public PacketWorld getPacketWorld() {
        return compensatedWorld;
    }

    @Override
    public int getTransactionPing() {
        return VoidMath.floor(transactionPing / 1e6);
    }

    @Override
    public int getKeepAlivePing() {
        if (platformPlayer == null) return -1;
        return PacketEvents.getAPI().getPlayerManager().getPing(platformPlayer.getNative());
    }

    public SetbackTeleportUtil getSetbackTeleportUtil() {
        return checkManager.getSetbackUtil();
    }

    public boolean wouldCollisionResultFlagGroundSpoof(double inputY, double collisionY) {
        boolean verticalCollision = inputY != collisionY;
        boolean calculatedOnGround = verticalCollision && inputY < 0.0D;

        // We don't care about ground results here
        if (exemptOnGround()) return false;

        // If the player is on the ground with a y velocity of 0, let the player decide (too close to call)
        if (inputY == -SimpleCollisionBox.COLLISION_EPSILON && collisionY > -SimpleCollisionBox.COLLISION_EPSILON && collisionY <= 0)
            return false;

        return calculatedOnGround != onGround;
    }

    public boolean exemptOnGround() {
        return inVehicle()
                || Collections.max(uncertaintyHandler.pistonX) != 0 || Collections.max(uncertaintyHandler.pistonY) != 0
                || Collections.max(uncertaintyHandler.pistonZ) != 0 || uncertaintyHandler.isStepMovement
                || isFlying || compensatedEntities.self.isDead || isInBed || lastInBed || uncertaintyHandler.lastFlyingStatusChange.hasOccurredSince(30)
                || uncertaintyHandler.lastHardCollidingLerpingEntity.hasOccurredSince(3) || uncertaintyHandler.isOrWasNearGlitchyBlock;
    }

    public void handleMountVehicle(int vehicleID) {
        compensatedEntities.serverPlayerVehicle = vehicleID;
        TrackerData data = compensatedEntities.getTrackedEntity(vehicleID);

        if (data != null) {
            // If we actually need to check vehicle movement
            if (resetsVehicleVelocityOnMount(data.getEntityType())) {
                // We need to set its velocity otherwise it will jump a bit on us, flagging the anticheat
                // The server does override this with some vehicles. This is intentional.
                user.writePacket(new WrapperPlayServerEntityVelocity(vehicleID, new Vector3d()));
            }
        }

        // Help prevent transaction split
        sendTransaction();

        latencyUtils.addRealTimeTask(lastTransactionSent.get(), () -> this.vehicleData.wasVehicleSwitch = true);
    }

    public boolean resetsVehicleVelocityOnMount(EntityType type) {
        return PacketEvents.getAPI().getServerManager().getVersion().isNewerThanOrEquals(ServerVersion.V_1_9)
                && getClientVersion().isNewerThanOrEquals(ClientVersion.V_1_9)
                && (EntityTypes.isTypeInstanceOf(type, EntityTypes.BOAT)
                || EntityTypes.isTypeInstanceOf(type, EntityTypes.ABSTRACT_HORSE)
                || type == EntityTypes.PIG
                || type == EntityTypes.STRIDER
                || EntityTypes.isTypeInstanceOf(type, EntityTypes.CAMEL)
                || type == EntityTypes.HAPPY_GHAST
                || EntityTypes.isTypeInstanceOf(type, EntityTypes.ABSTRACT_NAUTILUS));
    }

    public int getRidingVehicleId() {
        return compensatedEntities.getPacketEntityID(compensatedEntities.self.getRiding());
    }

    public void handleDismountVehicle(PacketSendEvent event) {
        EntityType entityType = getVehicleType();

        // Help prevent transaction split
        sendTransaction();

        compensatedEntities.serverPlayerVehicle = null;
        event.getTasksAfterSend().add(() -> {
            if (inVehicle()) {
                int ridingId = getRidingVehicleId();
                TrackerData data = compensatedEntities.serverPositionsMap.get(ridingId);
                if (data != null) {
                    final Vector3d pos = new Vector3d(data.getX(), data.getY(), data.getZ());
                    // EntityTeleport still exists on 1.21.2+ but means something else now,
                    // using it here just makes the entity behave strangely
                    if (PacketEvents.getAPI().getServerManager().getVersion().isNewerThanOrEquals(ServerVersion.V_1_21_2)) {
                        user.writePacket(new WrapperPlayServerEntityPositionSync(ridingId,
                                new EntityPositionData(pos, new Vector3d(), data.getXRot(), data.getYRot()), false));
                    } else {
                        user.writePacket(new WrapperPlayServerEntityTeleport(ridingId, pos, data.getXRot(), data.getYRot(), false));
                    }
                }
            }
        });

        latencyUtils.addRealTimeTask(lastTransactionSent.get(), () -> {
            this.vehicleData.wasVehicleSwitch = true;
            // Pre-1.14 players desync sprinting attribute when in vehicle to be false, sprinting itself doesn't change
            // 1.21.5 introduced this again! (only in dummy vehicles?)
            if (getClientVersion().isOlderThanOrEquals(ClientVersion.V_1_14)) {
                compensatedEntities.hasSprintingAttributeEnabled = false;
            }
        });
    }

    public boolean canGlide() {
        // don't check the client/server version, this is relevant for all
        final ItemStack chestPlate = inventory.getChestplate();
        if (chestPlate.getType() == ItemTypes.ELYTRA && chestPlate.getDamageValue() < chestPlate.getMaxDamage() - 1)
            return true;

        // if the server or client doesn't support glider components return false
        if (getClientVersion().isOlderThan(ClientVersion.V_1_21_2)
                || PacketEvents.getAPI().getServerManager().getVersion().isOlderThan(ServerVersion.V_1_21_2)) return false;

        return isGlider(inventory.getHelmet(), EquipmentSlot.HELMET)
                || isGlider(inventory.getChestplate(), EquipmentSlot.CHEST_PLATE)
                || isGlider(inventory.getLeggings(), EquipmentSlot.LEGGINGS)
                || isGlider(inventory.getBoots(), EquipmentSlot.BOOTS)
                || isGlider(inventory.getOffHand(), EquipmentSlot.OFF_HAND);
    }

    private static boolean isGlider(ItemStack stack, EquipmentSlot slot) {
        if (!stack.hasComponent(ComponentTypes.GLIDER) || (stack.canBeDepleted() && stack.getDamageValue() >= (stack.getMaxDamage() - 1))) {
            return false;
        }

        Optional<ItemEquippable> equippable = stack.getComponent(ComponentTypes.EQUIPPABLE);
        return equippable.isPresent() && equippable.get().getSlot() == slot;
    }

    public void resyncGlidingState() {
        if (platformPlayer != null) platformPlayer.resyncSharedFlags();
    }

    public boolean canPlaceGameMasterBlocks() {
        // This check was added in 1.11
        // 1.11+ players must be in creative and have a permission level at or above 2
        return getClientVersion().isOlderThanOrEquals(ClientVersion.V_1_10) || canUseGameMasterBlocks();
    }

    public boolean canUseGameMasterBlocks() {
        return (gamemode == GameMode.CREATIVE && compensatedEntities.self.opLevel >= 2);
    }

    public boolean isInWaterOrRain() {
        return compensatedWorld.isRaining || Collisions.hasMaterial(this, boundingBox.copy().expand(0.1f), (block, x, y, z) -> Materials.isWater(CompensatedWorld.blockVersion, block));
    }

    @Contract(pure = true)
    public boolean supportsEndTick() {
        return getClientVersion().isNewerThanOrEquals(ClientVersion.V_1_21_2) && PacketEvents.getAPI().getServerManager().getVersion().isNewerThanOrEquals(ServerVersion.V_1_21_2);
    }

    @Contract(pure = true)
    public boolean canSkipTicks() {
        return getClientVersion().isNewerThanOrEquals(ClientVersion.V_1_9) && !supportsEndTick();
    }

    @Override
    public void runSafely(Runnable runnable) {
        ChannelHelper.runInEventLoop(this.user.getChannel(), runnable);
    }

    @Override
    public int getLastTransactionReceived() {
        return lastTransactionReceived.get();
    }

    @Override
    public int getLastTransactionSent() {
        return lastTransactionSent.get();
    }

    @Override
    public void addRealTimeTask(int transaction, Runnable runnable) {
        latencyUtils.addRealTimeTask(transaction, runnable);
    }

    @Override
    public String getName() {
        return user.getName();
    }

    @Override
    public UUID getUniqueId() {
        return user.getProfile().getUUID();
    }

    @Override
    public String getBrand() {
        return checkManager.getPacketCheck(ClientBrand.class).getBrand();
    }

    @Override
    public @Nullable String getWorldName() {
        return platformPlayer != null ? platformPlayer.getWorld().getName() : null;
    }

    @Override
    public @Nullable UUID getWorldUID() {
        return platformPlayer != null ? platformPlayer.getWorld().getUID() : null;
    }

    @Override
    public String getVersionName() {
        return getClientVersion().getReleaseName();
    }

    @Override
    public double getHorizontalSensitivity() {
        return checkManager.getRotationCheck(AimProcessor.class).sensitivityX;
    }

    @Override
    public double getVerticalSensitivity() {
        return checkManager.getRotationCheck(AimProcessor.class).sensitivityY;
    }

    @Override
    public boolean isVanillaMath() {
        return trigHandler.isVanillaMath();
    }

    @Override
    public Collection<? extends AbstractCheck> getChecks() {
        return checkManager.allChecks.values();
    }

    public void runNettyTaskInMs(Runnable runnable, int ms) {
        ((Channel) user.getChannel()).eventLoop().schedule(runnable, ms, TimeUnit.MILLISECONDS);
    }

    @Override
    public final void reload(ConfigManager config) {
        updatePermissions();
        featureManager.onReload(config);
        storageEspDecoyManager.reload(config);
        antiEspManager.reload(config);
        debugPacketCancel = config.getBooleanElse("debug-packet-cancel", false);
        spamThreshold = config.getIntElse("packet-spam-threshold", 100);
        maxTransactionTime = VoidMath.clamp(config.getIntElse("max-transaction-time", 60), 1, 180);
        maxFrozenClientTime = VoidMath.clamp(config.getIntElse("max-frozen-client-time", 300), 0, 600);
        ignoreDuplicatePacketRotation = config.getBooleanElse("ignore-duplicate-packet-rotation", false);
        cancelDuplicatePacket = config.getBooleanElse("cancel-duplicate-packet", true);

        boolean shouldDisableResync = config.getBooleanElse("disable-default-resync-handler", false);
        Class<?> currentHandlerClass = this.resyncHandler.getClass();

        // Check if the current handler is EXACTLY one of our internal types.
        // If someone extended DefaultResyncHandler, .getClass() will not match,
        // so we will skip this block and preserve their custom handler.
        boolean isInternalHandler = currentHandlerClass == DefaultResyncHandler.class
                || currentHandlerClass == NoOpResyncHandler.class;

        if (isInternalHandler) {
            if (shouldDisableResync) {
                // Config says disable, but we aren't using NoOp yet? Switch to NoOp.
                if (currentHandlerClass != NoOpResyncHandler.class) {
                    this.resyncHandler = NoOpResyncHandler.INSTANCE;
                }
            } else {
                // Config says enable, but we are using NoOp? Switch to Default.
                if (currentHandlerClass != DefaultResyncHandler.class) {
                    this.resyncHandler = new DefaultResyncHandler(this);
                }
            }
        }

        resetItemUsageOnAttack = config.getBooleanElse("reset-item-usage-on-attack", true);
        resetItemUsageOnItemUpdate = config.getBooleanElse("reset-item-usage-on-item-update", true);
        resetItemUsageOnSlotChange = config.getBooleanElse("reset-item-usage-on-slot-change", true);
        resetItemUsageOnItemUse = config.getBooleanElse("reset-item-usage-on-item-use", true);
        coordinateOffsetCompat = config.getBooleanElse("coordinate-offset-compat", false);
        viaAttenuation = config.getBooleanElse("viaversion-attenuation", false);
        viaElytraAttenuation = config.getBooleanElse("viaversion-elytra-attenuation", false);
        // reload all checks
        for (AbstractCheck value : checkManager.allChecks.values()) value.reload();
        // reload punishment manager
        punishmentManager.reload(config);
        checkManager.refreshListeners();
        movementCheckRunner.reload(config);
    }

    public void setExperimentalChecks(boolean experimentalChecks) {
        if (this.experimentalChecks == experimentalChecks) return;
        this.experimentalChecks = experimentalChecks;
        checkManager.refreshListeners();
    }

    @Override
    public void reload() {
        reload(VoidAPI.INSTANCE.getConfigManager().getConfig());
    }

    @Override
    public void sendMessage(String message) {
        if (platformPlayer != null) platformPlayer.sendMessage(message);
    }

    @Override
    public boolean hasPermission(String s) {
        return platformPlayer != null && platformPlayer.hasPermission(s);
    }

    public boolean hasPermission(String s, boolean defaultIfUnset) {
        return platformPlayer != null && platformPlayer.hasPermission(s, defaultIfUnset);
    }

    public void sendMessage(Component message) {
        if (platformPlayer != null) platformPlayer.sendMessage(message);
    }

    public void resyncPosition(Vector3i pos) {
        this.resyncHandler.resync(pos.getX(), pos.getY(), pos.getZ(), pos.getX(), pos.getY(), pos.getZ());
    }

    public void resyncPosition(Vector3i pos, int sequenceID) {
        this.resyncHandler.resyncPosition(pos.x, pos.y, pos.z, sequenceID);
    }

    public void resyncPositions(SimpleCollisionBox box) {
        this.resyncHandler.resync(VoidMath.floor(box.minX), VoidMath.floor(box.minY), VoidMath.floor(box.minZ),
                VoidMath.ceil(box.maxX), VoidMath.ceil(box.maxY), VoidMath.ceil(box.maxZ));
    }

    public void addMovementThisTick(VoidPlayer.Movement movement) {
        if (this.movementThisTick.size() >= 100) {
            VoidPlayer.Movement movement1 = this.movementThisTick.removeFirst();
            VoidPlayer.Movement movement2 = this.movementThisTick.removeFirst();
            VoidPlayer.Movement movement3 = new VoidPlayer.Movement(movement1.from(), movement2.to());
            this.movementThisTick.addFirst(movement3);
        }

        this.movementThisTick.add(movement);
    }

    public record Movement(Vector3d from, Vector3d to, Vector3d axisDependentOriginalMovement) {

        public Movement(Vector3d from, Vector3d to) {
            this(from, to, null);
        }

        public boolean axisIndependant() {
            return axisDependentOriginalMovement != null;
        }

    }

    // TODO (Cross-platform) keep track of world at packet level; do not rely on potentially non-lag-compensated platformPlayer.getWorld()
    public Location getLocation() {
        return new Location(platformPlayer.getWorld(), this.x, this.y, this.z, this.yaw, this.pitch);
    }

    public @Nullable UserConnection getViaUserConnection() {
        if (this.viaUserConnection == null && ViaVersionUtil.isAvailable && uuid != null) {
            this.viaUserConnection = Via.getManager().getConnectionManager().getConnectedClient(uuid);
        }
        return this.viaUserConnection;
    }

    public int getViaTranslatedClientBlockID(int blockStateId) {
        final UserConnection connection = getViaUserConnection();
        if (connection == null) {
            return blockStateId;
        }

        final ProtocolVersion clientVersion = connection.getProtocolInfo().protocolVersion();
        final ProtocolVersion serverVersion = connection.getProtocolInfo().serverProtocolVersion();

        final List<ProtocolPathEntry> protocolPath = Via.getManager().getProtocolManager().getProtocolPath(clientVersion, serverVersion);
        if (protocolPath == null) {
            return blockStateId;
        }

        for (int i = protocolPath.size() - 1; i >= 0; i--) {
            final Protocol<?, ?, ?, ?> protocol = protocolPath.get(i).protocol();
            if (protocol.getMappingData() != null && protocol.getMappingData().getBlockStateMappings() != null) {
                blockStateId = protocol.getMappingData().getNewBlockStateId(blockStateId);
            }
        }

        return blockStateId;
    }

    public double getFluidHeight(FluidTag fluidTag) {
        if (getClientVersion().isOlderThanOrEquals(ClientVersion.V_1_21_11)) return this.fluidHeight.getDouble(fluidTag);
        return this.fluidInteraction.getFluidHeight(fluidTag);
    }

    public boolean isEyeInFluid(FluidTag fluidTag) {
        if (getClientVersion().isOlderThanOrEquals(ClientVersion.V_1_21_11)) return this.fluidOnEyes == fluidTag;
        return this.fluidInteraction.isEyeInFluid(fluidTag);
    }

    public boolean isPushedByFluid() {
        if (!this.inVehicle()) return !this.isFlying;
        PacketEntity vehicle = getVehicle();
        return !(vehicle instanceof PacketEntityNautilus);
    }

}
