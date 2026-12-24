package ac.voidac.checks.impl.combat;

import ac.voidac.api.config.ConfigManager;
import ac.voidac.checks.Check;
import ac.voidac.checks.CheckData;
import ac.voidac.checks.type.PacketCheck;
import ac.voidac.player.VoidPlayer;
import ac.voidac.utils.anticheat.BedrockPlayers;
import ac.voidac.utils.combat.SwapRoundTripDetector;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientHeldItemChange;

@CheckData(
        name = "AttributeSwapB",
        stableKey = "void.combat.attribute_swap_round_trip",
        description = "Swapped to a weapon, attacked and swapped back with identical timing every time",
        attributeSwap = true,
        experimental = true,
        decay = 0.05
)
public class AttributeSwapB extends Check implements PacketCheck {
    private SwapRoundTripDetector detector = new SwapRoundTripDetector(3, 2);
    private long tick;
    private int minStreak;

    public AttributeSwapB(VoidPlayer player) {
        super(player);
    }

    @Override
    public void onReload(ConfigManager config) {
        minStreak = config.getIntElse(getConfigName() + ".min-streak", 12);
        detector = new SwapRoundTripDetector(
                config.getIntElse(getConfigName() + ".max-attack-delay-ticks", 3),
                config.getIntElse(getConfigName() + ".max-return-delay-ticks", 2));
    }

    @Override
    public void onPacketReceive(PacketReceiveEvent event) {
        if (endsTick(event.getPacketType())) {
            tick++;
            return;
        }

        if (AttackPackets.isAttack(event) || AttackPackets.isStab(event)) {
            detector.onAttack(tick);
            return;
        }

        if (event.getPacketType() != PacketType.Play.Client.HELD_ITEM_CHANGE) return;

        boolean completed = detector.onSlot(tick, new WrapperPlayClientHeldItemChange(event).getSlot());
        if (!isFeatureEnabled() || AttackPackets.isExempt(player) || BedrockPlayers.isFloodgate(player.uuid)
                || !player.isTickingReliablyFor(3)) {
            detector.clearStreak();
            return;
        }

        if (!completed) return;

        if (detector.streak() >= minStreak) {
            flagAndAlert("trips=" + detector.streak() + ", attack=" + detector.attackDelay() + "t, return=" + detector.returnDelay() + "t");
            detector.clearStreak();
        } else {
            reward();
        }
    }

    private boolean endsTick(PacketTypeCommon type) {
        return player.supportsEndTick() ? type == PacketType.Play.Client.CLIENT_TICK_END : isTickPacket(type);
    }
}
