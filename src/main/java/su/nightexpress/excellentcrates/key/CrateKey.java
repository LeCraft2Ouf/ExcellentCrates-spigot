package su.nightexpress.excellentcrates.key;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import su.nightexpress.excellentcrates.CratesPlugin;
import su.nightexpress.excellentcrates.Placeholders;
import su.nightexpress.excellentcrates.config.Lang;
import su.nightexpress.excellentcrates.hooks.NexoHook;
import su.nightexpress.excellentcrates.util.ItemHelper;
import su.nightexpress.excellentcrates.util.KeyStackStamp;
import su.nightexpress.excellentcrates.util.NexoIdOnlyAdaptedItem;
import su.nightexpress.excellentcrates.util.RawCompressedNbtAdaptedItem;
import su.nightexpress.nightcore.bridge.item.AdaptedItem;
import su.nightexpress.nightcore.config.FileConfig;
import su.nightexpress.nightcore.manager.ConfigBacked;
import su.nightexpress.nightcore.util.bukkit.NightItem;
import su.nightexpress.nightcore.util.problem.ProblemCollector;
import su.nightexpress.nightcore.util.problem.ProblemReporter;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.function.UnaryOperator;

public class CrateKey implements ConfigBacked {

    private final Path path;
    private final String id;

    private String      name;
    private boolean     virtual;
    private AdaptedItem item;
    private boolean     itemStackable;

    private boolean dirty;

    public CrateKey(@NotNull CratesPlugin plugin, @NotNull Path path, @NotNull String id) {
        this.path = path;
        this.id = id;
    }

    public void load() throws IllegalStateException {
        if (!this.hasFile()) {
            // TODO Throw
            return;
        }

        this.loadConfig().edit(this::load);
    }

    private void load(@NotNull FileConfig config) throws IllegalStateException {
        this.setName(config.getString("Name", this.getId()));
        this.setVirtual(config.getBoolean("Virtual"));

        if (config.contains("Item")) {
            NightItem item = config.getCosmeticItem("Item");
            AdaptedItem adaptedItem = ItemHelper.vanilla(item.getItemStack());

            config.remove("Item");
            config.set("ItemData", adaptedItem);
        }

        this.setItem(ItemHelper.read(config, "ItemData").orElse(ItemHelper.vanilla(new ItemStack(Material.TRIAL_KEY))));
        this.setItemStackable(config.getBoolean("ItemStackable", true));
        // Migre les anciennes clés YAML (ItemTag) vers NexoIdOnly pour éviter le round-trip → papier.
        this.migrateStoredItemToNexoIdOnly();
    }

    private void migrateStoredItemToNexoIdOnly() {
        if (this.item instanceof NexoIdOnlyAdaptedItem) {
            return;
        }
        String nexoId = null;
        int amount = 1;
        if (this.item instanceof RawCompressedNbtAdaptedItem raw && raw.nexoRebuildId() != null) {
            nexoId = raw.nexoRebuildId();
            amount = raw.getAmount();
        } else {
            ItemStack probe = ItemHelper.toItemStack(this.item);
            Optional<String> resolved = NexoHook.resolveNexoRebuildId(probe);
            if (resolved.isPresent()) {
                nexoId = resolved.get();
                amount = Math.max(1, probe.getAmount());
            }
        }
        if (nexoId == null || nexoId.isBlank()) {
            return;
        }
        this.setItem(new NexoIdOnlyAdaptedItem(nexoId, amount));
        this.markDirty();
    }

    public void saveForce() {
        this.markDirty();
        this.saveIfDirty();
    }

    public void saveIfDirty() {
        if (this.dirty) {
            this.loadConfig().edit(this::write);
            this.dirty = false;
        }
    }

    private void write(@NotNull FileConfig config) {
        config.set("Name", this.name);
        config.set("Virtual", this.virtual);
        config.set("ItemData", this.item);
        config.set("ItemStackable", this.itemStackable);
    }

    @NotNull
    public UnaryOperator<String> replacePlaceholders() {
        return Placeholders.KEY.replacer(this);
    }

    public ProblemReporter collectProblems() {
        ProblemReporter reporter = new ProblemCollector(this.name, this.path.toString());

        if (!this.item.isValid()) reporter.report(Lang.INSPECTIONS_GENERIC_ITEM.get(false));

        return reporter;
    }

    public void markDirty() {
        this.dirty = true;
    }

    public boolean hasFile() {
        return Files.exists(this.path);
    }

    public boolean hasProblems() {
        return !this.collectProblems().isEmpty();
    }

    @Override
    @NotNull
    public Path getPath() {
        return this.path;
    }

    @NotNull
    public String getId() {
        return this.id;
    }

    @NotNull
    public String getName() {
        return this.name;
    }

    public void setName(@NotNull String name) {
        this.name = name;
    }

    public boolean isVirtual() {
        return this.virtual;
    }

    public void setVirtual(boolean virtual) {
        this.virtual = virtual;
    }

    @NotNull
    public ItemStack getRawItem() {
        return this.getItemStack(false);
    }

    @NotNull
    public ItemStack getItemStack() {
        return this.getItemStack(true);
    }

    @NotNull
    public ItemStack getItemStack(boolean fullData) {
        ItemStack item = this.resolveCanonicalItem();
        if (!fullData) {
            return item;
        }
        // Ne jamais stamp PDC sur une clé Nexo : editPersistentDataContainer réécrit custom_data
        // et strippe nexo:id / CMD floats → papier au prochain resync inventaire (/spawn, téléport).
        // La reconnaissance se fait via nexo:id (KeyManager#getKeyByItem).
        if (this.item instanceof NexoIdOnlyAdaptedItem
            || this.item instanceof RawCompressedNbtAdaptedItem
            || NexoHook.resolveNexoRebuildId(item).isPresent()) {
            return item;
        }
        return KeyStackStamp.stamp(item, this);
    }

    /**
     * Toujours reconstruire via Nexo quand un id est connu — le YAML ItemTag / compress
     * peut déjà être du papier nu après un setItemMeta ailleurs.
     */
    @NotNull
    private ItemStack resolveCanonicalItem() {
        if (this.item instanceof NexoIdOnlyAdaptedItem nexoOnly) {
            ItemStack built = NexoHook.buildSingleton(nexoOnly.nexoItemId());
            if (built != null && !built.getType().isAir()) {
                built.setAmount(nexoOnly.getAmount());
                return built;
            }
        }
        if (this.item instanceof RawCompressedNbtAdaptedItem raw) {
            String nid = raw.nexoRebuildId();
            if (nid != null && !nid.isBlank()) {
                ItemStack built = NexoHook.buildSingleton(nid);
                if (built != null && !built.getType().isAir()) {
                    built.setAmount(raw.getAmount());
                    return built;
                }
            }
        }
        ItemStack fromStore = ItemHelper.toItemStack(this.item);
        Optional<String> nid = NexoHook.resolveNexoRebuildId(fromStore);
        if (nid.isPresent()) {
            ItemStack built = NexoHook.buildSingleton(nid.get());
            if (built != null && !built.getType().isAir()) {
                built.setAmount(Math.max(1, fromStore.getAmount()));
                return built;
            }
        }
        return fromStore;
    }

    public boolean isItemStackable() {
        return this.itemStackable;
    }

    public void setItemStackable(boolean itemStackable) {
        this.itemStackable = itemStackable;
    }

    @NotNull
    public AdaptedItem getItem() {
        return this.item;
    }

    public void setItem(@NotNull AdaptedItem item) {
        this.item = item;
    }
}
