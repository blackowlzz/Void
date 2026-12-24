package ac.voidac.platform.fabric.mc1171;

import ac.voidac.platform.fabric.VoidFabricLoaderPlugin;
import ac.voidac.platform.fabric.mc1161.Fabric1140PlatformServer;
import ac.voidac.platform.api.player.OfflinePlatformPlayer;
import ac.voidac.platform.fabric.player.FabricOfflinePlatformPlayer;
import com.mojang.authlib.GameProfile;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

public class Fabric1171PlatformServer extends Fabric1140PlatformServer {
    @Override
    public @Nullable OfflinePlatformPlayer findOfflinePlayer(String name) {
        Optional<GameProfile> profile = VoidFabricLoaderPlugin.FABRIC_SERVER.getProfileCache().get(name);
        return profile.map(found -> new FabricOfflinePlatformPlayer(found.getId(), found.getName())).orElse(null);
    }
}
