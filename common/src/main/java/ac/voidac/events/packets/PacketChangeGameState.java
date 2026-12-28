package ac.voidac.events.packets;

import ac.voidac.VoidAPI;
import ac.voidac.checks.Check;
import ac.voidac.checks.type.PacketCheck;
import ac.voidac.checks.type.SendsHandled;
import ac.voidac.player.VoidPlayer;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.protocol.player.GameMode;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerChangeGameState;

public class PacketChangeGameState extends Check implements PacketCheck {
    public PacketChangeGameState(VoidPlayer playerData) {
        super(playerData);
    }

    @Override
    @SendsHandled(PacketType.Play.Server.CHANGE_GAME_STATE)
    public void onPacketSend(final PacketSendEvent event) {
        if (event.getPacketType() == PacketType.Play.Server.CHANGE_GAME_STATE) {
            WrapperPlayServerChangeGameState packet = new WrapperPlayServerChangeGameState(event);

            if (packet.getReason() == WrapperPlayServerChangeGameState.Reason.CHANGE_GAME_MODE) {
                player.sendTransaction();

                player.latencyUtils.addRealTimeTask(player.lastTransactionSent.get(), () -> {
                    // Bukkit's gamemode order is unreliable, so go from int -> packetevents -> bukkit
                    GameMode previous = player.gamemode;
                    int gamemode = (int) packet.getValue();

                    // Some plugins send invalid values such as -1, this is what the client does
                    if (gamemode < 0 || gamemode >= GameMode.values().length) {
                        player.gamemode = GameMode.SURVIVAL;
                    } else {
                        player.gamemode = GameMode.values()[gamemode];
                    }

                    if (previous == GameMode.SPECTATOR && player.gamemode != GameMode.SPECTATOR) {
                        VoidAPI.INSTANCE.getSpectateManager().handlePlayerStopSpectating(player.uuid);
                    }
                });
            } else if (packet.getReason() == WrapperPlayServerChangeGameState.Reason.ENABLE_RESPAWN_SCREEN
                    && player.getClientVersion().isNewerThanOrEquals(ClientVersion.V_1_15)
                    && event.getServerVersion().isNewerThanOrEquals(ServerVersion.V_1_15)) {
                player.sendTransaction();
                final boolean enabled = packet.getValue() == 0f;
                player.addRealTimeTaskNow(() -> player.packetStateData.showsDeathScreen = enabled);
            }
        }
    }
}
