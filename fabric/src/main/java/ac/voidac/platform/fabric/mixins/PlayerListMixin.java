package ac.voidac.platform.fabric.mixins;

import ac.voidac.VoidAPI;
import ac.voidac.manager.punishment.ActiveBanRecord;
import ac.voidac.platform.fabric.VoidFabricLoaderPlugin;
import com.mojang.authlib.GameProfile;
import io.github.retrooper.packetevents.adventure.serializer.legacy.LegacyComponentSerializer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.net.SocketAddress;

@Mixin(PlayerList.class)
abstract class PlayerListMixin {
    @Inject(method = "canPlayerLogin(Ljava/net/SocketAddress;Lcom/mojang/authlib/GameProfile;)Lnet/minecraft/network/chat/Component;", at = @At("HEAD"), cancellable = true, require = 0)
    private void voidac$rejectBanned(SocketAddress address, GameProfile profile, CallbackInfoReturnable<Component> cir) {
        ActiveBanRecord ban = VoidAPI.INSTANCE.getVoidBanManager().getLoginBan(profile.getId(), profile.getName());
        if (ban == null) return;

        cir.setReturnValue(VoidFabricLoaderPlugin.LOADER.getFabricConversionUtil().toNativeText(
                LegacyComponentSerializer.legacySection().deserialize(ban.reason())));
    }
}
