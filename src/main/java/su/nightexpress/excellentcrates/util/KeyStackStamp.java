package su.nightexpress.excellentcrates.util;

import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.NotNull;
import su.nightexpress.excellentcrates.config.Keys;
import su.nightexpress.excellentcrates.hooks.NexoHook;
import su.nightexpress.excellentcrates.key.CrateKey;
import su.nightexpress.nightcore.util.PDCUtil;

import java.lang.reflect.Method;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Applique le PDC {@code crate_key.id} sans détruire item_model / custom_model_data (Paper 1.21+).
 * Jamais de {@code setItemMeta} / {@code ItemUtil#editMeta} : ça strippe les data components → papier vanilla.
 * <p>
 * Ne mute jamais le stack d'entrée (inventaire joueur) : travaille sur un clone. Si le stamp PDC
 * détruit le modèle, on renvoie le clone non stampé (la clé reste reconnue via id Nexo).
 */
public final class KeyStackStamp {

    private static final Method ITEM_EDIT_PDC;

    static {
        Method editPdc = null;
        try {
            editPdc = ItemStack.class.getMethod("editPersistentDataContainer", Consumer.class);
        } catch (@SuppressWarnings("unused") NoSuchMethodException ignored) {
            // Ancien Paper / Spigot
        }
        ITEM_EDIT_PDC = editPdc;
    }

    private KeyStackStamp() {}

    /**
     * @return stack à utiliser (clone stampé, ou clone d'origine si stamp impossible sans strip)
     */
    public static @NotNull ItemStack stamp(@NotNull ItemStack stack, @NotNull CrateKey key) {
        if (Keys.keyId == null || stack.getType().isAir()) {
            return stack.clone();
        }

        Optional<String> existing = PDCUtil.getString(stack, Keys.keyId);
        if (existing.isPresent() && existing.get().equalsIgnoreCase(key.getId())) {
            return stack.clone();
        }

        boolean hadVisual = NexoHook.hasVisualModel(stack);
        Optional<String> nexoId = NexoHook.resolveNexoRebuildId(stack);

        ItemStack candidate = stack.clone();
        if (stampPdcDirect(candidate, key.getId()) && visualOk(hadVisual, candidate)) {
            return candidate;
        }

        if (nexoId.isPresent()) {
            ItemStack rebuilt = NexoHook.buildSingleton(nexoId.get());
            if (rebuilt != null && !rebuilt.getType().isAir()) {
                rebuilt.setAmount(stack.getAmount());
                boolean rebuiltHadVisual = NexoHook.hasVisualModel(rebuilt);
                if (stampPdcDirect(rebuilt, key.getId()) && visualOk(rebuiltHadVisual, rebuilt)) {
                    return rebuilt;
                }
                if (rebuiltHadVisual) {
                    // Stamp a stripé : plutôt la version Nexo propre sans PDC.
                    ItemStack clean = NexoHook.buildSingleton(nexoId.get());
                    if (clean != null && !clean.getType().isAir()) {
                        clean.setAmount(stack.getAmount());
                        return clean;
                    }
                }
            }
        }

        // Ne jamais renvoyer un stack mutilé : l'entrée inventaire n'a pas été mutée.
        return stack.clone();
    }

    private static boolean visualOk(boolean required, @NotNull ItemStack stack) {
        return !required || NexoHook.hasVisualModel(stack);
    }

    private static boolean stampPdcDirect(@NotNull ItemStack stack, @NotNull String keyId) {
        if (Keys.keyId == null) {
            return false;
        }
        if (ITEM_EDIT_PDC != null) {
            try {
                ITEM_EDIT_PDC.invoke(stack, (Consumer<PersistentDataContainer>) pdc ->
                    pdc.set(Keys.keyId, PersistentDataType.STRING, keyId));
                return true;
            } catch (@SuppressWarnings("unused") ReflectiveOperationException | RuntimeException e) {
                return false;
            }
        }
        return false;
    }
}
