package su.nightexpress.excellentcrates.dialog.key;

import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import su.nightexpress.excellentcrates.dialog.generic.GenericItemDialog;
import su.nightexpress.excellentcrates.key.CrateKey;
import su.nightexpress.excellentcrates.util.ItemHelper;
import su.nightexpress.excellentcrates.util.NexoIdOnlyAdaptedItem;
import su.nightexpress.nightcore.bridge.item.AdaptedItem;
import su.nightexpress.nightcore.locale.LangEntry;
import su.nightexpress.nightcore.locale.entry.TextLocale;

import java.util.List;

public class KeyItemDialog extends GenericItemDialog<CrateKey> {

    private static final TextLocale TITLE = LangEntry.builder("Dialog.Key.Item.Title").text(title("Clé", "Objet"));

    @Override
    @NotNull
    protected TextLocale title() {
        return TITLE;
    }

    @Override
    protected void setName(@NotNull CrateKey source, @NotNull String name) {
        source.setName(name);
    }

    @Override
    protected void setDescription(@NotNull CrateKey source, @NotNull List<String> description) {
        // TODO
    }

    @Override
    protected void setItem(@NotNull CrateKey source, @NotNull AdaptedItem item) {
        source.setItem(item);
        source.markDirty();
    }

    @Override
    @NotNull
    protected AdaptedItem adaptForSave(@NotNull ItemStack itemStack, boolean allowCustoms) {
        // Toujours stocker l'id Nexo (rebuild live) — jamais un ItemTag YAML qui devient du papier.
        NexoIdOnlyAdaptedItem nexoOnly = ItemHelper.nexoIdOnly(itemStack);
        if (nexoOnly != null) {
            return nexoOnly;
        }
        return ItemHelper.exactVanillaNbt(itemStack);
    }
}
