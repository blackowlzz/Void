package ac.voidac.platform.bukkit.events;

import ac.voidac.VoidAPI;
import ac.voidac.manager.punishment.ActiveBanRecord;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;

public class BukkitLoginListener implements Listener {
    @EventHandler(priority = EventPriority.HIGH)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        ActiveBanRecord ban = VoidAPI.INSTANCE.getVoidBanManager().getLoginBan(event.getUniqueId(), event.getName());
        if (ban == null) return;
        event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_BANNED, ban.reason());
    }
}
