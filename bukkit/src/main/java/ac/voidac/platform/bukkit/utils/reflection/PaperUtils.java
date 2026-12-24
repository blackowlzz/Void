package ac.voidac.platform.bukkit.utils.reflection;

import ac.voidac.platform.bukkit.VoidBukkitLoaderPlugin;
import ac.voidac.utils.anticheat.LogUtil;
import ac.voidac.utils.reflection.ReflectionUtils;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.util.concurrent.CompletableFuture;

public class PaperUtils {
    public static final boolean PAPER = ReflectionUtils.hasClass("com.destroystokyo.paper.PaperConfig")
            || ReflectionUtils.hasClass("io.papermc.paper.configuration.Configuration");
    public static final boolean HAS_TELEPORT_ASYNC = ReflectionUtils.hasMethod(Entity.class, "teleportAsync", Location.class);

    public static CompletableFuture<Boolean> teleportAsync(final Entity entity, final Location location) {
        return HAS_TELEPORT_ASYNC ? entity.teleportAsync(location) : CompletableFuture.completedFuture(entity.teleport(location));
    }

    private static final Class<?> SERVER_TICK_END_EVENT_CLASS = ReflectionUtils.getClass("com.destroystokyo.paper.event.server.ServerTickEndEvent");
    public static final boolean HAS_TICK_END_EVENT = SERVER_TICK_END_EVENT_CLASS != null;

    @SuppressWarnings("unchecked")
    public static boolean registerTickEndEvent(Listener listener, Runnable runnable) {
        try {
            if (!HAS_TICK_END_EVENT) return false;
            VoidBukkitLoaderPlugin.LOADER.getServer().getPluginManager().registerEvent(
                    (Class<? extends Event>) SERVER_TICK_END_EVENT_CLASS,
                    listener,
                    EventPriority.NORMAL,
                    (l, event) -> runnable.run(),
                    VoidBukkitLoaderPlugin.LOADER
            );
            return true;
        } catch (Exception e) {
            LogUtil.error("Failed to register tick end event", e);
        }
        return false;
    }
}
