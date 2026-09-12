package su.nightexpress.excellentcrates.hooks;

import org.bukkit.Bukkit;
import org.bukkit.block.DoubleChest;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.BlockInventoryHolder;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import su.nightexpress.excellentcrates.CratesPlugin;
import su.nightexpress.excellentcrates.Placeholders;
import su.nightexpress.excellentcrates.config.Config;
import su.nightexpress.excellentcrates.config.Lang;
import su.nightexpress.nightcore.manager.AbstractListener;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Runs {@link NexoInventoryNormalizer} on join only (opt-in).
 * <p>
 * Inventory close / container open / click auto-normalize are hard-disabled: they fired on
 * {@code /spawn}, crate open, and teleports, and rewrote Nexo keys into plain paper.
 * Use {@code /crates nexonormalize} for a manual repair pass.
 */
public final class NexoNormalizeTriggerListener extends AbstractListener<CratesPlugin> {

    private final Map<UUID, BukkitTask> pendingCloseNormalize = new ConcurrentHashMap<>();

    public NexoNormalizeTriggerListener(@NotNull CratesPlugin plugin) {
        super(plugin);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        BukkitTask t = this.pendingCloseNormalize.remove(event.getPlayer().getUniqueId());
        if (t != null) {
            t.cancel();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        if (!Config.NEXO_NORMALIZE_LEGACY_STACKS_ON_JOIN.get()) {
            return;
        }
        Player player = event.getPlayer();
        long delay = Math.max(0L, Config.NEXO_NORMALIZE_LEGACY_STACKS_DELAY_TICKS.get().longValue());
        scheduleNormalize(player, delay);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryOpen(InventoryOpenEvent event) {
        // Hard-disabled: see class javadoc.
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInventoryClose(InventoryCloseEvent event) {
        // Hard-disabled: /spawn and teleports close inventories and were turning keys into paper.
        BukkitTask previous = this.pendingCloseNormalize.remove(event.getPlayer().getUniqueId());
        if (previous != null) {
            previous.cancel();
        }
    }

    /**
     * Block-backed storage UIs and ender chest (holder is often the player, not {@link org.bukkit.inventory.BlockInventoryHolder}).
     */
    static boolean isContainerViewForNormalize(@NotNull InventoryView view) {
        Inventory top = view.getTopInventory();
        if (top.getType() == InventoryType.ENDER_CHEST) {
            return true;
        }
        return isPhysicalStorageHolder(top.getHolder());
    }

    private static boolean isPhysicalStorageHolder(@Nullable InventoryHolder holder) {
        if (holder == null) {
            return false;
        }
        if (holder instanceof DoubleChest) {
            return true;
        }
        return holder instanceof BlockInventoryHolder;
    }

    private void scheduleNormalize(@NotNull Player player, long delayTicks) {
        Bukkit.getScheduler().runTaskLater(this.plugin, () -> runNormalizeNow(player), delayTicks);
    }

    private void runNormalizeNow(@NotNull Player player) {
        if (!player.isOnline()) {
            return;
        }
        int n = NexoInventoryNormalizer.normalize(player, this.plugin.getKeyManager());
        if (n > 0 && Config.NEXO_NORMALIZE_LEGACY_STACKS_NOTIFY_PLAYER.get()) {
            Lang.COMMAND_NEXO_NORMALIZE_PLAYER_NOTIFY.message().send(player, replacer -> replacer
                .replace(Placeholders.GENERIC_AMOUNT, n));
        }
    }
}
