package ac.voidac.platform.fabric.mc1216;

import ac.voidac.platform.api.player.OfflinePlatformPlayer;
import ac.voidac.platform.fabric.VoidFabricLoaderPlugin;
import ac.voidac.platform.fabric.mc1205.Fabric1203PlatformServer;
import ac.voidac.platform.fabric.player.FabricOfflinePlatformPlayer;
import org.jetbrains.annotations.Nullable;

public class Fabric1219PlatformServer extends Fabric1203PlatformServer {

    @Override
    public @Nullable OfflinePlatformPlayer findOfflinePlayer(String name) {
        return VoidFabricLoaderPlugin.FABRIC_SERVER.services().nameToIdCache().get(name)
                .map(found -> new FabricOfflinePlatformPlayer(found.id(), found.name()))
                .orElse(null);
    }
}
