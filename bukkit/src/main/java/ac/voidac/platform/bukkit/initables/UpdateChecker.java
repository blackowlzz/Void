package ac.voidac.platform.bukkit.initables;

import ac.voidac.VoidAPI;
import ac.voidac.manager.init.start.StartableInitable;
import ac.voidac.platform.api.player.PlatformPlayer;
import ac.voidac.platform.bukkit.VoidBukkitLoaderPlugin;
import ac.voidac.utils.anticheat.LogUtil;
import ac.voidac.utils.anticheat.MessageUtil;
import ac.voidac.utils.anticheat.ReleaseChecker;
import ac.voidac.utils.anticheat.ReleaseStatus;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.util.concurrent.TimeUnit;

public class UpdateChecker implements StartableInitable, Listener {

    private static final String MODRINTH_URL = "https://modrinth.com/plugin/voidac";
    private static final String UPDATE_PERMISSION = "void.alerts";

    // rebuilt every cycle, null means nothing to say
    private volatile String joinNotification = null;

    @Override
    public void start() {
        Bukkit.getPluginManager().registerEvents(this, VoidBukkitLoaderPlugin.LOADER);
        VoidAPI.INSTANCE.getScheduler().getAsyncScheduler().runAtFixedRate(
                VoidAPI.INSTANCE.getVoidPlugin(), this::checkForUpdate, 1L, 3600L, TimeUnit.SECONDS);
    }

    private void checkForUpdate() {
        String current = currentVersion();
        ReleaseStatus status = ReleaseChecker.check(current);
        if (status.kind() != ReleaseStatus.Kind.BEHIND) {
            if (status.kind() != ReleaseStatus.Kind.UNKNOWN) joinNotification = null;
            return;
        }
        String latest = status.latest();

        LogUtil.warn("=================================================");
        LogUtil.warn("VoidAC " + latest + " is out. You are running " + current);
        LogUtil.warn("  Download: " + MODRINTH_URL);
        LogUtil.warn("=================================================");

        joinNotification = "%prefix% &e⚠ &7<sc>Update available</sc><newline>"
                + "  &8▸ &7<sc>Running</sc> &8│ &c" + current + "<newline>"
                + "  &8▸ &7<sc>Latest</sc> &8│ &a" + latest + "<newline>"
                + "  &8▸ <click:open_url:'" + MODRINTH_URL + "'>&b&n" + MODRINTH_URL + "</click>";
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        String notification = joinNotification;
        if (notification == null) return;
        if (!event.getPlayer().hasPermission(UPDATE_PERMISSION)) return;
        PlatformPlayer player = VoidAPI.INSTANCE.getPlatformPlayerFactory().getFromNativePlayerType(event.getPlayer());

        VoidAPI.INSTANCE.getScheduler().getAsyncScheduler().runDelayed(VoidAPI.INSTANCE.getVoidPlugin(), () -> {
            if (!player.isOnline()) return;
            player.sendMessage(MessageUtil.miniMessage(notification));
        }, 3L, TimeUnit.SECONDS);
    }

    private static String currentVersion() {
        return VoidBukkitLoaderPlugin.LOADER.getDescription().getVersion();
    }
}
