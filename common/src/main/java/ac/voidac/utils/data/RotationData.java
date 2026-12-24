package ac.voidac.utils.data;

import ac.voidac.utils.math.VoidMath;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import org.jetbrains.annotations.Contract;

@Getter
@EqualsAndHashCode
@ToString
public final class RotationData {
    private final float yaw;
    private final float pitch;
    private final boolean relativeYaw;
    private final boolean relativePitch;
    private final int transaction;
    private boolean isAccepted;

    public RotationData(float yaw, float pitch, int transaction) {
        this(yaw, pitch, false, false, transaction);
    }

    public RotationData(float yaw, float pitch, boolean relativeYaw, boolean relativePitch, int transaction) {
        this.yaw = yaw;
        this.pitch = pitch;
        this.relativeYaw = relativeYaw;
        this.relativePitch = relativePitch;
        this.transaction = transaction;
    }

    public static RotationData fromServer(ClientVersion version, float yaw, float pitch, boolean relativeYaw, boolean relativePitch, int transaction) {
        if (!relativePitch) {
            if (version.isOlderThan(ClientVersion.V_1_21_9)) pitch %= 360.0F;
            pitch = VoidMath.clamp(pitch, -90.0F, 90.0F);
        }

        return new RotationData(yaw, pitch, relativeYaw, relativePitch, transaction);
    }

    @Contract(mutates = "this")
    public void accept() {
        this.isAccepted = true;
    }
}
