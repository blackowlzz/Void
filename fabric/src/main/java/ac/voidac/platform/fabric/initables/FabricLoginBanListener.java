package ac.voidac.platform.fabric.initables;

import ac.voidac.VoidAPI;
import ac.voidac.manager.init.start.StartableInitable;
import ac.voidac.manager.punishment.ActiveBanRecord;
import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.UserProfile;
import com.github.retrooper.packetevents.wrapper.login.server.WrapperLoginServerDisconnect;
import com.github.retrooper.packetevents.wrapper.login.server.WrapperLoginServerLoginSuccess;
import io.github.retrooper.packetevents.adventure.serializer.legacy.LegacyComponentSerializer;

public class FabricLoginBanListener extends PacketListenerAbstract implements StartableInitable {

    public FabricLoginBanListener() {
        super(PacketListenerPriority.LOWEST);
    }

    @Override
    public void start() {
        PacketEvents.getAPI().getEventManager().registerListener(this);
    }

    @Override
    public void onPacketSend(PacketSendEvent event) {
        if (event.getPacketType() != PacketType.Login.Server.LOGIN_SUCCESS) return;

        UserProfile profile = new WrapperLoginServerLoginSuccess(event).getUserProfile();
        ActiveBanRecord ban = VoidAPI.INSTANCE.getVoidBanManager().getLoginBan(profile.getUUID(), profile.getName());
        if (ban == null) return;

        event.setCancelled(true);
        event.getUser().sendPacket(new WrapperLoginServerDisconnect(LegacyComponentSerializer.legacySection().deserialize(ban.reason())));
        event.getUser().closeConnection();
    }
}
