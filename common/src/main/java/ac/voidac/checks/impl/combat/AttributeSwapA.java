package ac.voidac.checks.impl.combat;

import ac.voidac.checks.Check;
import ac.voidac.checks.CheckData;
import ac.voidac.checks.type.PostPredictionCheck;
import ac.voidac.player.VoidPlayer;
import ac.voidac.utils.anticheat.BedrockPlayers;
import ac.voidac.utils.anticheat.update.PredictionComplete;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientHeldItemChange;

import java.util.ArrayDeque;

@CheckData(
        name = "AttributeSwapA",
        stableKey = "void.combat.attribute_swap_post",
        description = "Switched the held item after attacking, in the same tick",
        attributeSwap = true
)
public class AttributeSwapA extends Check implements PostPredictionCheck {
    private final ArrayDeque<String> pending = new ArrayDeque<>();
    private String attackItem = "";
    private int attackSlot;
    private boolean attacked;
    private boolean reported;

    public AttributeSwapA(VoidPlayer player) {
        super(player);
    }

    @Override
    public void onPacketReceive(PacketReceiveEvent event) {
        if (endsTick(event.getPacketType())) {
            attacked = false;
            reported = false;
            return;
        }

        if (AttackPackets.isAttack(event) || AttackPackets.isStab(event)) {
            attacked = true;
            attackItem = player.inventory.getHeldItem().getType().getName().getKey();
            attackSlot = player.packetStateData.lastSlotSelected;
            return;
        }

        if (event.getPacketType() != PacketType.Play.Client.HELD_ITEM_CHANGE || reported
                || !attackedThisTick()
                || AttackPackets.isExempt(player) || BedrockPlayers.isFloodgate(player.uuid)) {
            return;
        }

        reported = true;
        String verbose = "item=" + attackItem + ", slot=" + attackSlot + "->" + new WrapperPlayClientHeldItemChange(event).getSlot();
        if (player.canSkipTicks()) {
            pending.add(verbose);
        } else {
            flagAndAlert(verbose);
        }
    }

    @Override
    public void onPredictionComplete(PredictionComplete predictionComplete) {
        if (pending.isEmpty()) return;

        if (player.isTickingReliablyFor(3)) {
            for (String verbose : pending) {
                flagAndAlert(verbose);
            }
        }

        pending.clear();
    }

    private boolean endsTick(PacketTypeCommon type) {
        return player.supportsEndTick() ? type == PacketType.Play.Client.CLIENT_TICK_END : isTickPacket(type);
    }

    private boolean attackedThisTick() {
        return player.supportsEndTick() ? attacked : player.packetOrderProcessor.isAttackingOrStabbing();
    }
}
