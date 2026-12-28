package ac.voidac.manager;

import ac.voidac.checks.Check;
import ac.voidac.VoidAPI;
import ac.voidac.api.AbstractCheck;
import ac.voidac.checks.impl.aim.AimDuplicateLook;
import ac.voidac.checks.impl.aim.AimGcd;
import ac.voidac.checks.impl.aim.AimSnapReturn;
import ac.voidac.checks.impl.aim.AimModulo360;
import ac.voidac.checks.impl.aim.processor.AimProcessor;
import ac.voidac.checks.impl.badpackets.*;
import ac.voidac.checks.impl.breaking.*;
import ac.voidac.checks.impl.chat.ChatA;
import ac.voidac.checks.impl.chat.ChatB;
import ac.voidac.checks.impl.chat.ChatC;
import ac.voidac.checks.impl.chat.ChatD;
import ac.voidac.checks.impl.combat.*;
import ac.voidac.checks.impl.crash.*;
import ac.voidac.checks.impl.elytra.*;
import ac.voidac.checks.impl.exploit.AutoTotem;
import ac.voidac.checks.impl.exploit.ExploitA;
import ac.voidac.checks.impl.exploit.ExploitB;
import ac.voidac.checks.impl.freecam.AntiSpoofA;
import ac.voidac.checks.impl.groundspoof.NoFall;
import ac.voidac.checks.impl.misc.ClientBrand;
import ac.voidac.checks.impl.misc.GhostBlockMitigation;
import ac.voidac.checks.impl.misc.Post;
import ac.voidac.checks.impl.misc.TransactionOrder;
import ac.voidac.checks.impl.movement.NoSlow;
import ac.voidac.checks.impl.movement.PredictionRunner;
import ac.voidac.checks.impl.movement.SetbackBlocker;
import ac.voidac.checks.impl.movement.VehiclePredictionRunner;
import ac.voidac.checks.impl.multiactions.*;
import ac.voidac.checks.impl.packetorder.*;
import ac.voidac.checks.impl.prediction.DebugHandler;
import ac.voidac.checks.impl.prediction.GroundSpoof;
import ac.voidac.checks.impl.prediction.OffsetHandler;
import ac.voidac.checks.impl.prediction.Phase;
import ac.voidac.checks.impl.inventory.InventoryA;
import ac.voidac.checks.impl.inventory.InventoryB;
import ac.voidac.checks.impl.inventory.InventoryC;
import ac.voidac.checks.impl.inventory.InventoryE;
import ac.voidac.checks.impl.inventory.InventoryG;
import ac.voidac.checks.impl.scaffolding.*;
import ac.voidac.checks.impl.sprint.*;
import ac.voidac.checks.impl.timer.*;
import ac.voidac.checks.impl.vehicle.*;
import ac.voidac.checks.impl.velocity.ExplosionHandler;
import ac.voidac.checks.impl.velocity.KnockbackHandler;
import ac.voidac.checks.type.*;
import ac.voidac.events.packets.PacketChangeGameState;
import ac.voidac.events.packets.PacketEntityReplication;
import ac.voidac.events.packets.PacketPlayerAbilities;
import ac.voidac.events.packets.PacketWorldBorder;
import ac.voidac.manager.init.start.SuperDebug;
import ac.voidac.platform.api.permissions.PermissionDefaultValue;
import ac.voidac.player.VoidPlayer;
import ac.voidac.predictionengine.GhostBlockDetector;
import ac.voidac.predictionengine.SneakingEstimator;
import ac.voidac.utils.anticheat.update.*;
import ac.voidac.utils.latency.CompensatedCameraEntity;
import ac.voidac.utils.latency.CompensatedCooldown;
import ac.voidac.utils.latency.CompensatedFireworks;
import ac.voidac.utils.latency.CompensatedInventory;
import ac.voidac.utils.team.TeamHandler;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.google.common.collect.ClassToInstanceMap;
import com.google.common.collect.ImmutableClassToInstanceMap;
import lombok.Getter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

public class CheckManager {
    private static final AtomicBoolean initedAtomic = new AtomicBoolean(false);
    private static boolean inited;
    public final ClassToInstanceMap<AbstractCheck> allChecks;
    private final ClassToInstanceMap<PacketCheck> packetChecks;
    private final ClassToInstanceMap<PositionCheck> positionChecks;
    private final ClassToInstanceMap<RotationCheck> rotationChecks;
    private final ClassToInstanceMap<VehicleCheck> vehicleChecks;
    private final ClassToInstanceMap<PacketCheck> prePredictionChecks;
    private final ClassToInstanceMap<BlockBreakCheck> blockBreakChecks;
    private final ClassToInstanceMap<BlockPlaceCheck> blockPlaceChecks;
    private final ClassToInstanceMap<PostPredictionCheck> postPredictionChecks;
    @Getter
    private final PacketEntityReplication packetEntityReplication;

    private final Set<AbstractCheck> listening = Collections.newSetFromMap(new IdentityHashMap<>());
    private volatile Listeners listeners;

    private record Listeners(
            PacketCheck[] prePredictionReceive,
            PacketCheck[] receive,
            SendRoutes send,
            PostPredictionCheck[] prediction,
            RotationCheck[] rotation,
            List<PositionCheck> position,
            List<VehicleCheck> vehicle,
            List<BlockBreakCheck> blockBreak,
            List<BlockPlaceCheck> blockPlace
    ) {
    }

    public CheckManager(VoidPlayer player) {
        packetEntityReplication = new PacketEntityReplication(player);

        packetChecks = new ImmutableClassToInstanceMap.Builder<PacketCheck>()
                .put(CompensatedCameraEntity.class, player.cameraEntity)
                .put(PacketOrderProcessor.class, player.packetOrderProcessor)
                .put(CombatTracker.class, new CombatTracker(player))
                .put(AttributeSwapB.class, new AttributeSwapB(player))
                .put(Reach.class, new Reach(player))
                .put(PacketEntityReplication.class, packetEntityReplication)
                .put(PacketChangeGameState.class, new PacketChangeGameState(player))
                .put(CrashF.class, new CrashF(player))
                .put(CompensatedInventory.class, player.inventory)
                .put(AutoTotem.class, new AutoTotem(player))
                .put(PacketPlayerAbilities.class, new PacketPlayerAbilities(player))
                .put(PacketWorldBorder.class, new PacketWorldBorder(player))
                .put(AttackCooldownHandler.class, player.attackCooldown)
                .put(TeamHandler.class, new TeamHandler(player))
                .put(ClientBrand.class, new ClientBrand(player))
                .put(NoFall.class, new NoFall(player))
                .put(ChatA.class, new ChatA(player))
                .put(ChatB.class, new ChatB(player))
                .put(ChatC.class, new ChatC(player))
                .put(ChatD.class, new ChatD(player))
                .put(ExploitA.class, new ExploitA(player))
                .put(ExploitB.class, new ExploitB(player))
                .put(BadPacketsA.class, new BadPacketsA(player))
                .put(BadPacketsB.class, new BadPacketsB(player))
                .put(BadPacketsC.class, new BadPacketsC(player))
                .put(BadPacketsE.class, new BadPacketsE(player))
                .put(BadPacketsF.class, new BadPacketsF(player))
                .put(BadPacketsG.class, new BadPacketsG(player))
                .put(BadPacketsI.class, new BadPacketsI(player))
                .put(BadPacketsJ.class, new BadPacketsJ(player))
                .put(BadPacketsK.class, new BadPacketsK(player))
                .put(BadPacketsL.class, new BadPacketsL(player))
                .put(BadPacketsM.class, new BadPacketsM(player))
                .put(BadPacketsO.class, new BadPacketsO(player))
                .put(BadPacketsP.class, new BadPacketsP(player))
                .put(BadPacketsQ.class, new BadPacketsQ(player))
                .put(BadPacketsR.class, new BadPacketsR(player))
                .put(BadPacketsS.class, new BadPacketsS(player))
                .put(BadPacketsT.class, new BadPacketsT(player))
                .put(BadPacketsU.class, new BadPacketsU(player))
                .put(BadPacketsV.class, new BadPacketsV(player))
                .put(BadPacketsY.class, new BadPacketsY(player))
                .put(BadPacketsZ.class, new BadPacketsZ(player))
                .put(SelfInteract.class, new SelfInteract(player))
                .put(MultiActionsA.class, new MultiActionsA(player))
                .put(MultiActionsC.class, new MultiActionsC(player))
                .put(MultiActionsD.class, new MultiActionsD(player))
                .put(MultiActionsE.class, new MultiActionsE(player))
                .put(PacketOrderB.class, new PacketOrderB(player))
                .put(PacketOrderC.class, new PacketOrderC(player))
                .put(PacketOrderD.class, new PacketOrderD(player))
                .put(PacketOrderO.class, new PacketOrderO(player))
//                .put(PacketOrderP.class, new PacketOrderP(player))
                .put(VehicleA.class, new VehicleA(player))
                .put(VehicleB.class, new VehicleB(player))
                .put(VehicleD.class, new VehicleD(player))
                .put(VehicleE.class, new VehicleE(player))
                .put(VehicleF.class, new VehicleF(player))
                .put(CrashB.class, new CrashB(player))
                .put(CrashD.class, new CrashD(player))
                .put(CrashE.class, new CrashE(player))
                .put(CrashH.class, new CrashH(player))
                .put(CrashI.class, new CrashI(player))
                .put(AntiSpoofA.class, new AntiSpoofA(player))
                .put(InventoryA.class, new InventoryA(player))
                .put(InventoryB.class, new InventoryB(player))
                .put(InventoryE.class, new InventoryE(player))
                .put(InventoryG.class, new InventoryG(player))
                .put(SetbackBlocker.class, new SetbackBlocker(player)) // Must be last class otherwise we can't check while blocking packets
                .build();

        positionChecks = new ImmutableClassToInstanceMap.Builder<PositionCheck>()
                .put(PredictionRunner.class, new PredictionRunner(player))
                .put(CompensatedCooldown.class, new CompensatedCooldown(player))
                .build();
        rotationChecks = new ImmutableClassToInstanceMap.Builder<RotationCheck>()
                .put(AimProcessor.class, new AimProcessor(player))
                .put(AimModulo360.class, new AimModulo360(player))
                .put(AimDuplicateLook.class, new AimDuplicateLook(player))
                .put(AimGcd.class, new AimGcd(player))
                .put(AimSnapReturn.class, new AimSnapReturn(player))
                .build();
        vehicleChecks = new ImmutableClassToInstanceMap.Builder<VehicleCheck>()
                .put(VehiclePredictionRunner.class, new VehiclePredictionRunner(player))
                .build();

        postPredictionChecks = new ImmutableClassToInstanceMap.Builder<PostPredictionCheck>()
                .put(NegativeTimer.class, new NegativeTimer(player))
                .put(ExplosionHandler.class, new ExplosionHandler(player))
                .put(KnockbackHandler.class, new KnockbackHandler(player))
                .put(GhostBlockDetector.class, new GhostBlockDetector(player))
                .put(Phase.class, new Phase(player))
                .put(Post.class, new Post(player))
                .put(PacketOrderA.class, new PacketOrderA(player))
                .put(PacketOrderE.class, new PacketOrderE(player))
                .put(PacketOrderF.class, new PacketOrderF(player))
                .put(PacketOrderG.class, new PacketOrderG(player))
                .put(PacketOrderH.class, new PacketOrderH(player))
                .put(PacketOrderI.class, new PacketOrderI(player))
                .put(PacketOrderJ.class, new PacketOrderJ(player))
                .put(PacketOrderK.class, new PacketOrderK(player))
                .put(PacketOrderL.class, new PacketOrderL(player))
                .put(PacketOrderM.class, new PacketOrderM(player))
                .put(GroundSpoof.class, new GroundSpoof(player))
                .put(OffsetHandler.class, new OffsetHandler(player))
                .put(SuperDebug.class, new SuperDebug(player))
                .put(DebugHandler.class, new DebugHandler(player))
                .put(BadPacketsX.class, new BadPacketsX(player))
                .put(NoSlow.class, new NoSlow(player))
                .put(SprintA.class, new SprintA(player))
                .put(SprintB.class, new SprintB(player))
                .put(SprintC.class, new SprintC(player))
                .put(SprintD.class, new SprintD(player))
                .put(SprintE.class, new SprintE(player))
                .put(SprintF.class, new SprintF(player))
                .put(SprintG.class, new SprintG(player))
                .put(AutoClickerA.class, new AutoClickerA(player))
                .put(AutoClickerB.class, new AutoClickerB(player))
                .put(AutoClickerC.class, new AutoClickerC(player))
                .put(AutoClickerD.class, new AutoClickerD(player))
                .put(AttributeSwapA.class, new AttributeSwapA(player))
                .put(MultiInteractA.class, new MultiInteractA(player))
                .put(MultiInteractB.class, new MultiInteractB(player))
                .put(ElytraA.class, new ElytraA(player))
                .put(ElytraB.class, new ElytraB(player))
                .put(ElytraC.class, new ElytraC(player))
                .put(ElytraD.class, new ElytraD(player))
                .put(ElytraE.class, new ElytraE(player))
                .put(ElytraF.class, new ElytraF(player))
                .put(ElytraG.class, new ElytraG(player))
                .put(ElytraH.class, new ElytraH(player))
                .put(ElytraI.class, new ElytraI(player))
                .put(SetbackTeleportUtil.class, new SetbackTeleportUtil(player)) // Avoid teleporting to new position, update safe pos last
                .put(CompensatedFireworks.class, player.fireworks)
                .put(SneakingEstimator.class, new SneakingEstimator(player))
                .put(LastInstanceManager.class, player.lastInstanceManager)
                .build();

        blockPlaceChecks = new ImmutableClassToInstanceMap.Builder<BlockPlaceCheck>()
                .put(InvalidPlaceA.class, new InvalidPlaceA(player))
                .put(InvalidPlaceB.class, new InvalidPlaceB(player))
                .put(AirLiquidPlace.class, new AirLiquidPlace(player))
                .put(MultiPlace.class, new MultiPlace(player))
                .put(MultiActionsF.class, new MultiActionsF(player))
                .put(MultiActionsG.class, new MultiActionsG(player))
                .put(BadPacketsH.class, new BadPacketsH(player))
                .put(CrashG.class, new CrashG(player))
                .put(FarPlace.class, new FarPlace(player))
                .put(FabricatedPlace.class, new FabricatedPlace(player))
                .put(PositionPlace.class, new PositionPlace(player))
                .put(RotationPlace.class, new RotationPlace(player))
                .put(PacketOrderN.class, new PacketOrderN(player))
                .put(DuplicateRotPlace.class, new DuplicateRotPlace(player))
                .put(GhostBlockMitigation.class, new GhostBlockMitigation(player))
                .put(InventoryC.class, new InventoryC(player))
                .build();

        prePredictionChecks = new ImmutableClassToInstanceMap.Builder<PacketCheck>()
                .put(Timer.class, new Timer(player))
                .put(TickTimer.class, new TickTimer(player))
                .put(TimerLimit.class, new TimerLimit(player))
                .put(CrashA.class, new CrashA(player))
                .put(CrashC.class, new CrashC(player))
                .put(VehicleTimer.class, new VehicleTimer(player))
                .put(BadPacketsD.class, new BadPacketsD(player))
                .build();

        blockBreakChecks = new ImmutableClassToInstanceMap.Builder<BlockBreakCheck>()
                .put(AirLiquidBreak.class, new AirLiquidBreak(player))
                .put(WrongBreak.class, new WrongBreak(player))
                .put(RotationBreak.class, new RotationBreak(player))
                .put(FastBreak.class, new FastBreak(player))
                .put(MultiBreak.class, new MultiBreak(player))
                .put(NoSwingBreak.class, new NoSwingBreak(player))
                .put(FarBreak.class, new FarBreak(player))
                .put(InvalidBreak.class, new InvalidBreak(player))
                .put(PositionBreakA.class, new PositionBreakA(player))
                .put(PositionBreakB.class, new PositionBreakB(player))
                .put(MultiActionsB.class, new MultiActionsB(player))
                .build();

        // All checks that have no listeners, generally invoked by other code to flag
        // TODO migrate more checks to here
        ClassToInstanceMap<AbstractCheck> noneModules = new ImmutableClassToInstanceMap.Builder<AbstractCheck>()
                // BadPacketsN/W + VehicleC + TransactionOrder are packet checks with no listener
                .put(BadPacketsN.class, new BadPacketsN(player))
                .put(BadPacketsW.class, new BadPacketsW(player))
                .put(TransactionOrder.class, new TransactionOrder(player))
                .put(VehicleC.class, new VehicleC(player))
                .put(Hitboxes.class, new Hitboxes(player)) // Hitboxes is invoked by Reach
                .put(WallHit.class, new WallHit(player))         // WallHit is invoked by Reach
                .build();

        allChecks = new ImmutableClassToInstanceMap.Builder<AbstractCheck>()
                .putAll(packetChecks)
                .putAll(positionChecks)
                .putAll(rotationChecks)
                .putAll(vehicleChecks)
                .putAll(postPredictionChecks)
                .putAll(blockPlaceChecks)
                .putAll(prePredictionChecks)
                .putAll(blockBreakChecks)
                .putAll(noneModules)
                .build();

        startListening();
        listeners = buildListeners();

        init();
    }

    public synchronized void refreshListeners() {
        List<AbstractCheck> started = startListening();
        if (started.isEmpty()) return;
        for (AbstractCheck check : started) {
            if (check instanceof Check feature) feature.startWarmUp();
        }
        listeners = buildListeners();
    }

    private List<AbstractCheck> startListening() {
        List<AbstractCheck> started = new ArrayList<>();
        for (AbstractCheck check : allChecks.values()) {
            if (check instanceof Check feature && !feature.needsListeners()) continue;
            if (listening.add(check)) started.add(check);
        }
        return started;
    }

    private <T extends AbstractCheck> List<T> listening(ClassToInstanceMap<T> checks) {
        return checks.values().stream().filter(listening::contains).toList();
    }

    private Listeners buildListeners() {
        List<PacketCheck> packet = listening(packetChecks);
        List<PacketCheck> prePrediction = listening(prePredictionChecks);
        List<PostPredictionCheck> postPrediction = listening(postPredictionChecks);
        List<RotationCheck> rotation = listening(rotationChecks);
        List<BlockPlaceCheck> blockPlace = listening(blockPlaceChecks);
        List<BlockBreakCheck> blockBreak = listening(blockBreakChecks);

        return new Listeners(
                CheckListeners.<PacketCheck>implementing("onPacketReceive", PacketReceiveEvent.class,
                        prePrediction).toArray(PacketCheck[]::new),
                CheckListeners.<PacketCheck>implementing("onPacketReceive", PacketReceiveEvent.class,
                        packet, postPrediction, blockPlace, blockBreak).toArray(PacketCheck[]::new),
                new SendRoutes(CheckListeners.<PacketCheck>implementing("onPacketSend", PacketSendEvent.class,
                        prePrediction, packet, postPrediction, blockPlace, blockBreak)),
                CheckListeners.<PostPredictionCheck>implementing("onPredictionComplete", PredictionComplete.class,
                        postPrediction, blockPlace, blockBreak).toArray(PostPredictionCheck[]::new),
                CheckListeners.<RotationCheck>implementing("process", RotationUpdate.class,
                        rotation, blockPlace).toArray(RotationCheck[]::new),
                listening(positionChecks),
                listening(vehicleChecks),
                blockBreak,
                blockPlace);
    }

    @SuppressWarnings("unchecked")
    public <T extends AbstractCheck> T getCheck(Class<T> check) {
        return (T) allChecks.get(check);
    }

    @SuppressWarnings("unchecked")
    public <T extends PositionCheck> T getPositionCheck(Class<T> check) {
        return (T) positionChecks.get(check);
    }

    @SuppressWarnings("unchecked")
    public <T extends RotationCheck> T getRotationCheck(Class<T> check) {
        return (T) rotationChecks.get(check);
    }

    @SuppressWarnings("unchecked")
    public <T extends BlockPlaceCheck> T getBlockPlaceCheck(Class<T> check) {
        return (T) blockPlaceChecks.get(check);
    }

    @SuppressWarnings("unchecked")
    public <T extends PacketCheck> T getPacketCheck(Class<T> check) {
        return (T) packetChecks.get(check);
    }

    @SuppressWarnings("unchecked")
    public <T extends PacketCheck> T getPrePredictionCheck(Class<T> check) {
        return (T) prePredictionChecks.get(check);
    }

    @SuppressWarnings("unchecked")
    public <T extends PostPredictionCheck> T getPostPredictionCheck(Class<T> check) {
        return (T) postPredictionChecks.get(check);
    }

    public void onPrePredictionReceivePacket(final PacketReceiveEvent packet) {
        for (PacketCheck check : listeners.prePredictionReceive()) {
            check.onPacketReceive(packet);
        }
    }

    public void onPacketReceive(final PacketReceiveEvent packet) {
        for (PacketCheck check : listeners.receive()) {
            check.onPacketReceive(packet);
        }
    }

    public void onPacketSend(final PacketSendEvent packet) {
        for (PacketCheck check : listeners.send().listenersFor(packet.getPacketType())) {
            check.onPacketSend(packet);
        }
    }

    public void onPositionUpdate(final PositionUpdate position) {
        for (PositionCheck check : listeners.position()) {
            check.onPositionUpdate(position);
        }
    }

    public void onRotationUpdate(final RotationUpdate rotation) {
        for (RotationCheck check : listeners.rotation()) {
            check.process(rotation);
        }
    }

    public void onVehiclePositionUpdate(final VehiclePositionUpdate update) {
        for (VehicleCheck check : listeners.vehicle()) {
            check.process(update);
        }
    }

    public void onPredictionFinish(final PredictionComplete complete) {
        for (PostPredictionCheck check : listeners.prediction()) {
            check.onPredictionComplete(complete);
        }
    }

    public void onBlockPlace(final BlockPlace place) {
        for (BlockPlaceCheck check : listeners.blockPlace()) {
            check.onBlockPlace(place);
        }
    }

    public void onPostFlyingBlockPlace(final BlockPlace place) {
        for (BlockPlaceCheck check : listeners.blockPlace()) {
            check.onPostFlyingBlockPlace(place);
        }
    }

    public void onBlockBreak(final BlockBreak blockBreak) {
        for (BlockBreakCheck check : listeners.blockBreak()) {
            check.onBlockBreak(blockBreak);
        }
        for (BlockPlaceCheck check : listeners.blockPlace()) {
            check.onBlockBreak(blockBreak);
        }
    }

    public void onPostFlyingBlockBreak(final BlockBreak blockBreak) {
        for (BlockBreakCheck check : listeners.blockBreak()) {
            check.onPostFlyingBlockBreak(blockBreak);
        }
        for (BlockPlaceCheck check : listeners.blockPlace()) {
            check.onPostFlyingBlockBreak(blockBreak);
        }
    }

    public ExplosionHandler getExplosionHandler() {
        return getPostPredictionCheck(ExplosionHandler.class);
    }

    public NoFall getNoFall() {
        return getPacketCheck(NoFall.class);
    }

    public KnockbackHandler getKnockbackHandler() {
        return getPostPredictionCheck(KnockbackHandler.class);
    }

    public CompensatedCooldown getCompensatedCooldown() {
        return getPositionCheck(CompensatedCooldown.class);
    }

    public NoSlow getNoSlow() {
        return getPostPredictionCheck(NoSlow.class);
    }

    public SetbackTeleportUtil getSetbackUtil() {
        return getPostPredictionCheck(SetbackTeleportUtil.class);
    }

    public DebugHandler getDebugHandler() {
        return getPostPredictionCheck(DebugHandler.class);
    }

    private void init() {
        if (inited || initedAtomic.getAndSet(true)) return;
        inited = true;

        final String[] permissions = {
                "void.exempt.",
                "void.nosetback.",
                "void.nomodifypacket.",
        };

        for (final AbstractCheck check : allChecks.values()) {
            if (check.getConfigName() == null) continue;
            final String id = check.getConfigName().toLowerCase(Locale.ROOT);
            for (String permissionName : permissions) {
                permissionName += id;
                VoidAPI.INSTANCE.getPermissionManager().registerPermission(permissionName, PermissionDefaultValue.FALSE);
            }
        }
    }
}
