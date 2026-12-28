package ac.voidac.checks;

import ac.voidac.utils.diagnostic.DiagnosticLogger;
import ac.voidac.VoidAPI;
import ac.voidac.api.AbstractCheck;
import ac.voidac.api.config.ConfigManager;
import ac.voidac.api.event.events.FlagEvent;
import ac.voidac.player.VoidPlayer;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.protocol.player.DiggingAction;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPluginMessage;
import lombok.Getter;
import lombok.Setter;
import org.jetbrains.annotations.NotNull;

import java.util.Locale;
import java.util.Objects;

import static com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerFlying.isFlying;

// Class from https://github.com/Tecnio/AntiCheatBase/blob/master/src/main/java/me/tecnio/anticheat/check/Check.java
@Getter
public class Check extends VoidProcessor implements AbstractCheck {
    private static final FlagEvent.Channel FLAG_CHANNEL = VoidAPI.INSTANCE.getEventBus().get(FlagEvent.class);

    protected @NotNull final VoidPlayer player;

    public double violations;
    private double decay;
    private double setbackVL;

    private String checkName;
    private String configName;
    private String alternativeName;
    private String displayName;
    private String description;
    private String stableKey = "";
    private double defaultDecay;
    private double defaultSetbackVL;
    private String defaultDescription;

    private boolean experimental;
    private boolean runsWhileDisabled;
    private boolean killauraDedicated;
    private boolean killauraDedicatedEnabled;
    private boolean attributeSwap;
    private boolean attributeSwapEnabled;
    private boolean attributeSwapExperimentalEnabled;
    private @Setter boolean isEnabled;

    private boolean exemptPermission;
    private boolean noSetbackPermission;
    private boolean noModifyPacketPermission;
    private long lastViolationTime;
    private long warmUpEnd;

    private static final long WARM_UP_MS = 2_000;

    public Check(final @NotNull VoidPlayer player) {
        this.player = Objects.requireNonNull(player);

        final CheckData checkData = this.getClass().getAnnotation(CheckData.class);
        if (checkData != null) {
            this.checkName = checkData.name();
            this.configName = checkData.configName();
            // Fall back to check name
            if (this.configName.equals("DEFAULT")) this.configName = this.checkName;
            this.defaultDecay = checkData.decay();
            this.defaultSetbackVL = checkData.setback();
            this.alternativeName = checkData.alternativeName();
            this.killauraDedicated = checkData.killauraDedicated();
            this.attributeSwap = checkData.attributeSwap();
            this.experimental = checkData.experimental() || killauraDedicated;
            this.runsWhileDisabled = checkData.runsWhileDisabled();
            this.defaultDescription = checkData.description();
            this.stableKey = checkData.stableKey();
            this.displayName = this.checkName;
        }

        reload();
    }

    public final boolean isFeatureEnabled() {
        if (killauraDedicated) return killauraDedicatedEnabled;
        if (attributeSwap) return experimental ? attributeSwapExperimentalEnabled : attributeSwapEnabled;
        return !experimental || player.isExperimentalChecks();
    }

    public final boolean needsListeners() {
        return runsWhileDisabled || isFeatureEnabled();
    }

    public final void startWarmUp() {
        warmUpEnd = System.currentTimeMillis() + WARM_UP_MS;
    }

    public final boolean isAlertOnly() {
        return killauraDedicated || attributeSwap && experimental;
    }

    public boolean shouldModifyPackets() {
        return isEnabled
                && !player.disableVoid
                && !player.noModifyPacketPermission
                && !noModifyPacketPermission
                && !exemptPermission;
    }

    public final void updatePermissions() {
        if (configName == null || player.platformPlayer == null) return;
        final String id = configName.toLowerCase(Locale.ROOT);
        exemptPermission = player.platformPlayer.hasPermission("void.exempt." + id);
        noSetbackPermission = player.platformPlayer.hasPermission("void.nosetback." + id);
        noModifyPacketPermission = player.platformPlayer.hasPermission("void.nomodifypacket." + id);
    }

    public final boolean flagAndAlert(String verbose) {
        if (flag(verbose)) {
            alert(verbose);
            return true;
        }
        return false;
    }

    public final boolean flagAndAlert() {
        return flagAndAlert("");
    }

    public final boolean flag() {
        return flag("");
    }

    public final boolean flag(String verbose) {
        if (player.disableVoid || !isFeatureEnabled() || exemptPermission)
            return false; // Avoid calling event if disabled
        if (System.currentTimeMillis() < warmUpEnd) return false;

        if (FLAG_CHANNEL.fire(player, this, verbose)) return false;

        player.punishmentManager.handleViolation(this);
        lastViolationTime = System.currentTimeMillis();
        double oldVl = violations;
        violations++;
        DiagnosticLogger diagnosticLogger = player.diagnosticLogger;
        if (diagnosticLogger != null) {
            diagnosticLogger.recordFlag(checkName, oldVl, violations, verbose);
        }
        player.punishmentManager.handleAutoPunish(this);
        return true;
    }

    public final boolean flagWithSetback() {
        return flagWithSetback("");
    }

    public final boolean flagWithSetback(String verbose) {
        if (flag(verbose)) {
            setbackIfAboveSetbackVL();
            return true;
        }
        return false;
    }

    public final boolean flagAndAlertWithSetback() {
        return flagAndAlertWithSetback("");
    }

    public final boolean flagAndAlertWithSetback(String verbose) {
        if (flagAndAlert(verbose)) {
            setbackIfAboveSetbackVL();
            return true;
        }
        return false;
    }

    public final void reward() {
        violations = Math.max(0, violations - decay);
    }

    @Override
    public final void reload(ConfigManager configuration) {
        decay = configuration.getDoubleElse(configName + ".decay", defaultDecay);
        setbackVL = configuration.getDoubleElse(configName + ".setbackvl", defaultSetbackVL);
        displayName = configuration.getStringElse(configName + ".displayname", checkName);
        killauraDedicatedEnabled = configuration.getBooleanElse("killaura-dedicated-experimental-checks", false);
        attributeSwapEnabled = configuration.getBooleanElse("attribute-swap-checks", true);
        attributeSwapExperimentalEnabled = configuration.getBooleanElse("attribute-swap-experimental-checks", false);
        description = configuration.getStringElse(configName + ".description", defaultDescription);

        if (setbackVL == -1) setbackVL = Double.MAX_VALUE;
        onReload(configuration);
    }

    @Override
    public void onReload(ConfigManager config) {

    }

    public boolean alert(String verbose) {
        return player.punishmentManager.handleAlert(player, verbose, this);
    }

    public boolean setbackIfAboveSetbackVL() {
        if (shouldSetback()) {
            return player.getSetbackTeleportUtil().executeViolationSetback();
        }
        return false;
    }

    public boolean shouldSetback() {
        return !noSetbackPermission && violations > setbackVL;
    }

    public String formatOffset(double offset) {
        return offset > 0.001 ? String.format("%.5f", offset) : String.format("%.2E", offset);
    }

    public static boolean isTransaction(PacketTypeCommon packetType) {
        return packetType == PacketType.Play.Client.PONG ||
                packetType == PacketType.Play.Client.WINDOW_CONFIRMATION;
    }

    public static boolean isAsync(PacketTypeCommon packetType) {
        return packetType == PacketType.Play.Client.KEEP_ALIVE
                || packetType == PacketType.Play.Client.CHUNK_BATCH_ACK
                || packetType == PacketType.Play.Client.RESOURCE_PACK_STATUS;
    }

    public static boolean isAsync(PacketReceiveEvent event) {
        if (isAsync(event.getPacketType())) return true;
        if (event.getPacketType() != PacketType.Play.Client.PLUGIN_MESSAGE) return false;
        String channel = new WrapperPlayClientPluginMessage(event).getChannelName();
        return !channel.startsWith("minecraft:") && !channel.startsWith("MC|");
    }

    public static boolean isAnimation(PacketTypeCommon packetType) {
        return packetType == PacketType.Play.Client.ANIMATION || packetType == PacketType.Play.Client.PUNCH;
    }

    public boolean isUpdate(PacketTypeCommon packetType) {
        return isFlying(packetType)
                || packetType == PacketType.Play.Client.CLIENT_TICK_END && player.getClientVersion().isNewerThanOrEquals(ClientVersion.V_1_21_2)
                || isTransaction(packetType);
    }

    public boolean isTickPacket(PacketTypeCommon packetType) {
        if (isTickPacketIncludingNonMovement(packetType)) {
            if (isFlying(packetType)) {
                return !player.packetStateData.lastPacketWasTeleport && !player.packetStateData.lastPacketWasOnePointSeventeenDuplicate;
            }
            return true;
        }
        return false;
    }

    public boolean isTickPacketIncludingNonMovement(PacketTypeCommon packetType) {
        // On 1.21.2+ fall back to the TICK_END packet IF the player did not send a movement packet for their tick
        // TickTimer checks to see if player did not send a tick end packet before new flying packet is sent
        if (player.getClientVersion().isNewerThanOrEquals(ClientVersion.V_1_21_2)
                && !player.packetStateData.didSendMovementBeforeTickEnd) {
            if (packetType == PacketType.Play.Client.CLIENT_TICK_END) {
                return true;
            }
        }

        return isFlying(packetType);
    }

    // prevent causing exploits with packet cancelling (ie noslow)
    public boolean canCancel(DiggingAction action) {
        return action != DiggingAction.RELEASE_USE_ITEM
                // we check client version here because 1.8- doesn't predict dropping items, so we can cancel them. (see CompensatedInventory)
                && (action != DiggingAction.DROP_ITEM && action != DiggingAction.DROP_ITEM_STACK || player.getClientVersion().isOlderThanOrEquals(ClientVersion.V_1_8));
    }
}
