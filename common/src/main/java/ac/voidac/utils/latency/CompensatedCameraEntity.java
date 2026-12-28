package ac.voidac.utils.latency;

import ac.voidac.checks.Check;
import ac.voidac.checks.type.PacketCheck;
import ac.voidac.checks.type.SendsHandled;
import ac.voidac.player.VoidPlayer;
import ac.voidac.utils.data.packetentity.PacketEntity;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerCamera;
import lombok.Getter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class CompensatedCameraEntity extends Check implements PacketCheck {
    private @NotNull PacketEntity camera;
    private @Nullable PacketEntity previousCamera;
    @Getter
    private boolean isSelf;

    public CompensatedCameraEntity(VoidPlayer player) {
        super(player);
        reset();
    }

    @Override
    @SendsHandled(PacketType.Play.Server.CAMERA)
    public void onPacketSend(PacketSendEvent event) {
        if (event.getPacketType() != PacketType.Play.Server.CAMERA) return;
        int cameraId = new WrapperPlayServerCamera(event).getCameraId();
        player.sendTransaction();

        player.addRealTimeTaskNow(() -> {
            PacketEntity entity = player.compensatedEntities.getEntity(cameraId);
            if (entity == null || entity == camera) return;
            previousCamera = camera;
            camera = entity;
            update();
        });

        player.addRealTimeTaskNext(() -> {
            if (previousCamera == null) return;
            previousCamera = null;
            update();
        });
    }

    public void reset() {
        camera = player.compensatedEntities.self;
        previousCamera = null;
        update();
    }

    private void update() {
        isSelf = camera == player.compensatedEntities.self && previousCamera == null;
    }
}
