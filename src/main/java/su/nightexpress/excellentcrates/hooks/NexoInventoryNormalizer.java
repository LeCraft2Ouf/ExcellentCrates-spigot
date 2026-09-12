package su.nightexpress.excellentcrates.hooks;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import su.nightexpress.excellentcrates.key.CrateKey;
import su.nightexpress.excellentcrates.key.KeyManager;
import su.nightexpress.excellentcrates.util.KeyStackStamp;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Replaces Nexo items that no longer match {@link NexoHook#buildSingleton(String)} (component drift after
 * updates / plugins) so they stack again with freshly built Nexo stacks.
 * <p>
 * Never overwrites stacks that still have a visual model (keys → plain paper on join).
 * Never mutates in place via stamp : always {@code setItem} with a clone.
 */
public final class NexoInventoryNormalizer {

    private NexoInventoryNormalizer() {}

    /**
     * Do not wipe intentionally customized text (for example recolteur lore showing stored amounts).
     * Bukkit exposes equivalent JSON component trees as the same visible strings, so JSON-only drift can still be fixed.
     */
    private static boolean hasVisibleTextDifferingFromCanon(@NotNull ItemStack stack, @NotNull ItemStack canon) {
        ItemMeta stackMeta = stack.getItemMeta();
        ItemMeta canonMeta = canon.getItemMeta();
        return !Objects.equals(itemName(stackMeta), itemName(canonMeta))
            || !Objects.equals(displayName(stackMeta), displayName(canonMeta))
            || !Objects.equals(lore(stackMeta), lore(canonMeta));
    }

    private static @Nullable String itemName(@Nullable ItemMeta meta) {
        return meta != null && meta.hasItemName() ? plainText(meta.getItemName()) : null;
    }

    private static @Nullable String displayName(@Nullable ItemMeta meta) {
        return meta != null && meta.hasDisplayName() ? plainText(meta.getDisplayName()) : null;
    }

    private static @NotNull List<String> lore(@Nullable ItemMeta meta) {
        return meta != null && meta.hasLore() ? meta.getLore().stream().map(NexoInventoryNormalizer::plainText).toList() : List.of();
    }

    private static @NotNull String plainText(@Nullable String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        String stripped = ChatColor.stripColor(text);
        return stripped == null ? "" : stripped.trim();
    }

    /**
     * Scans the player's main inventory (storage, armor, offhand) and replaces non-canonical Nexo stacks
     * that have lost their texture.
     *
     * @return how many slots were rewritten
     */
    public static int normalize(@NotNull Player player, @NotNull KeyManager keyManager) {
        if (!NexoHook.isReflectReady()) {
            return 0;
        }
        PlayerInventory inv = player.getInventory();
        ItemStack[] contents = inv.getContents();
        if (contents.length == 0) {
            return 0;
        }
        Map<String, ItemStack> canonById = new HashMap<>();
        int replaced = 0;
        for (int i = 0; i < contents.length; i++) {
            ItemStack stack = contents[i];
            ItemStack fixed = tryFix(stack, canonById, keyManager);
            if (fixed != null) {
                inv.setItem(i, fixed);
                replaced++;
            }
        }
        ItemStack cursor = player.getItemOnCursor();
        ItemStack fixedCursor = tryFix(cursor, canonById, keyManager);
        if (fixedCursor != null) {
            player.setItemOnCursor(fixedCursor);
            replaced++;
        }
        return replaced;
    }

    /**
     * @return fixed stack, or {@code null} if no change
     */
    private static @Nullable ItemStack tryFix(@Nullable ItemStack stack,
                                              @NotNull Map<String, ItemStack> canonById,
                                              @NotNull KeyManager keyManager) {
        if (stack == null || stack.getType().isAir()) {
            return null;
        }
        // Déjà texturé : ne jamais écraser (join / close inventaire / téléport).
        if (NexoHook.hasVisualModel(stack)) {
            return null;
        }

        // 1) Clé ExcellentCrates (PDC ou nexo:id) sans texture → rebuild depuis la définition.
        CrateKey byTag = keyManager.getKeyByItem(stack);
        if (byTag != null && !byTag.isVirtual()) {
            ItemStack fromKey = byTag.getItemStack(false); // sans stamp destructif
            if (fromKey != null && !fromKey.getType().isAir() && NexoHook.hasVisualModel(fromKey)) {
                ItemStack fixed = fromKey.clone();
                fixed.setAmount(stack.getAmount());
                // Stamp best-effort sans strip ; sinon clone Nexo seul.
                ItemStack stamped = KeyStackStamp.stamp(fixed, byTag);
                if (NexoHook.hasVisualModel(stamped)) {
                    return stamped;
                }
                return fixed;
            }
        }

        Optional<String> idOpt = NexoHook.resolveNexoRebuildId(stack);
        if (idOpt.isEmpty()) {
            return null;
        }
        String id = idOpt.get();
        ItemStack canon = canonById.computeIfAbsent(id, NexoHook::buildSingleton);
        if (canon == null || canon.getType().isAir()) {
            return null;
        }
        ItemStack probe = stack.clone();
        probe.setAmount(1);
        if (canon.isSimilar(probe)) {
            return null;
        }
        if (!NexoHook.isSafeRebuildCanon(canon, probe, id)) {
            return null;
        }
        if (hasVisibleTextDifferingFromCanon(probe, canon)) {
            return null;
        }
        ItemStack fixed = canon.clone();
        fixed.setAmount(stack.getAmount());
        CrateKey key = keyManager.resolveSingletonPhysicalKeyForNexoId(id);
        if (key != null) {
            ItemStack stamped = KeyStackStamp.stamp(fixed, key);
            if (NexoHook.hasVisualModel(stamped)) {
                return stamped;
            }
        }
        return fixed;
    }
}
