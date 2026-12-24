package ac.voidac.checks.impl.crash;

import ac.voidac.checks.Check;
import ac.voidac.checks.CheckData;
import ac.voidac.checks.type.PacketCheck;
import ac.voidac.player.VoidPlayer;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.world.Location;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerFlying;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientVehicleMove;

@CheckData(name = "CrashC", stableKey = "void.crash.nan_position", description = "Sent non-finite position or rotation")
public class CrashC extends Check implements PacketCheck {
    public CrashC(VoidPlayer playerData) {
        super(playerData);
    }

    @Override
    public void onPacketReceive(PacketReceiveEvent event) {
        if (WrapperPlayClientPlayerFlying.isFlying(event.getPacketType())) {
            WrapperPlayClientPlayerFlying flying = new WrapperPlayClientPlayerFlying(event);
            Location pos = flying.getLocation();

            boolean invalidPosition = flying.hasPositionChanged() && (!Double.isFinite(pos.getX()) || !Double.isFinite(pos.getY()) || !Double.isFinite(pos.getZ()));
            boolean invalidRotation = flying.hasRotationChanged() && (!Float.isFinite(pos.getYaw()) || !Float.isFinite(pos.getPitch()));
            if (invalidPosition || invalidRotation) {
                flagAndCancel(event, pos.getX(), pos.getY(), pos.getZ(), pos.getYaw(), pos.getPitch());
            }
        } else if (event.getPacketType() == PacketType.Play.Client.VEHICLE_MOVE) {
            WrapperPlayClientVehicleMove move = new WrapperPlayClientVehicleMove(event);
            if (!Double.isFinite(move.getPosition().getX()) || !Double.isFinite(move.getPosition().getY()) || !Double.isFinite(move.getPosition().getZ())
                    || !Float.isFinite(move.getYaw()) || !Float.isFinite(move.getPitch())) {
                flagAndCancel(event, move.getPosition().getX(), move.getPosition().getY(), move.getPosition().getZ(), move.getYaw(), move.getPitch());
            }
        }
    }

    private void flagAndCancel(PacketReceiveEvent event, double x, double y, double z, float yaw, float pitch) {
        flagAndAlert("xyzYP=" + x + ", " + y + ", " + z + ", " + yaw + ", " + pitch);
        player.getSetbackTeleportUtil().executeViolationSetback();
        event.setCancelled(true);
        player.onPacketCancel();
    }
}
