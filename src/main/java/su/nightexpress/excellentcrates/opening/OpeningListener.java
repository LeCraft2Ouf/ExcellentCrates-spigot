package su.nightexpress.excellentcrates.opening;

import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.jetbrains.annotations.NotNull;
import su.nightexpress.excellentcrates.CratesPlugin;
import su.nightexpress.excellentcrates.api.opening.Opening;
import su.nightexpress.excellentcrates.opening.inventory.InventoryOpening;
import su.nightexpress.nightcore.manager.AbstractListener;

public class OpeningListener extends AbstractListener<CratesPlugin> {

    private final OpeningManager manager;

    public OpeningListener(@NotNull CratesPlugin plugin, @NotNull OpeningManager manager) {
        super(plugin);
        this.manager = manager;
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onQuit(PlayerQuitEvent event) {
        this.manager.stopOpening(event.getPlayer());
        this.manager.clearInventoryGuard(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInvOpeningClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!this.manager.isInventoryInteractionBlocked(player)) return;

        event.setCancelled(true);
        event.setResult(Event.Result.DENY);

        Opening opening = this.manager.getOpening(player);
        if (opening instanceof InventoryOpening inventoryOpening) {
            inventoryOpening.onClick(event);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInvOpeningDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!this.manager.isInventoryInteractionBlocked(player)) return;

        event.setCancelled(true);
        event.setResult(Event.Result.DENY);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInvOpeningDrop(PlayerDropItemEvent event) {
        if (!this.manager.isInventoryInteractionBlocked(event.getPlayer())) return;
        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInvOpeningSwapHands(PlayerSwapHandItemsEvent event) {
        if (!this.manager.isInventoryInteractionBlocked(event.getPlayer())) return;
        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onInvOpeningClose(InventoryCloseEvent event) {
        Player player = (Player) event.getPlayer();
        Opening opening = this.manager.getOpening(player);
        if (!(opening instanceof InventoryOpening inventoryOpening)) return;

        inventoryOpening.handleInventoryClose();
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onInvOpeningOpen(InventoryOpenEvent event) {
        Player player = (Player) event.getPlayer();
        Opening opening = this.manager.getOpening(player);
        if (!(opening instanceof InventoryOpening inventoryOpening)) return;
        if (!inventoryOpening.isLaunched()) return;

        if (inventoryOpening.getView() != event.getView()) {
            event.setCancelled(true);
        }
    }
}
