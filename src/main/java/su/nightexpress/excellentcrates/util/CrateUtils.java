package su.nightexpress.excellentcrates.util;

import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import su.nightexpress.excellentcrates.config.Config;
import su.nightexpress.excellentcrates.config.Keys;
import su.nightexpress.excellentcrates.crate.impl.Crate;
import su.nightexpress.excellentcrates.hooks.NexoHook;
import su.nightexpress.nightcore.util.*;
import su.nightexpress.nightcore.util.bukkit.NightItem;
import su.nightexpress.nightcore.util.text.night.NightMessage;
import su.nightexpress.nightcore.util.text.night.wrapper.TagWrappers;
import su.nightexpress.nightcore.util.wrapper.UniParticle;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public class CrateUtils {

    public static final int REWARD_ITEMS_LIMIT = 27;

    @NotNull
    public static Set<Player> getPlayersForEffects(@NotNull Location location) {
        Set<Player> players = new HashSet<>(Bukkit.getServer().getOnlinePlayers());
        players.removeIf(player -> !isInEffectRange(player, location));

        return players;
    }

    public static boolean isInEffectRange(@NotNull Player player, @NotNull Location location) {
        World world = location.getWorld();
        int distance = Config.CRATE_EFFECTS_VISIBILITY_DISTANCE.get();

        return player.getWorld() == world && player.getLocation().distance(location) <= distance;
    }

    @NotNull
    public static ItemStack removeCrateTags(@NotNull ItemStack itemStack) {
        // Éviter ItemUtil.editMeta / setItemMeta : sur Paper 1.21+ ça strip item_model / CMD
        // des items Nexo (clés papier → papier vanilla).
        if (stripPdcDirect(itemStack)) {
            return itemStack;
        }
        boolean hadVisual = NexoHook.hasVisualModel(itemStack);
        String snapshot = hadVisual ? ItemNbt.compress(itemStack) : null;
        ItemUtil.editMeta(itemStack, meta -> {
            PDCUtil.remove(meta, Keys.crateId);
            PDCUtil.remove(meta, Keys.keyId);
        });
        if (hadVisual && !NexoHook.hasVisualModel(itemStack) && snapshot != null && !snapshot.isBlank()) {
            ItemStack restored = ItemNbt.decompress(snapshot);
            if (restored != null && !restored.getType().isAir()) {
                restored.setAmount(itemStack.getAmount());
                stripPdcDirect(restored);
                return restored;
            }
        }
        return itemStack;
    }

    private static boolean stripPdcDirect(@NotNull ItemStack itemStack) {
        try {
            var editPdc = ItemStack.class.getMethod("editPersistentDataContainer", java.util.function.Consumer.class);
            editPdc.invoke(itemStack, (java.util.function.Consumer<org.bukkit.persistence.PersistentDataContainer>) pdc -> {
                if (Keys.crateId != null) {
                    pdc.remove(Keys.crateId);
                }
                if (Keys.keyId != null) {
                    pdc.remove(Keys.keyId);
                }
            });
            return true;
        } catch (@SuppressWarnings("unused") ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    @NotNull
    public static ItemStack getQuestionStack() {
        return NightItem.asCustomHead("2705fd94a0c431927fb4e639b0fcfb49717e412285a02b439e0112da22b2e2ec").hideAllComponents().getItemStack();
    }

    @NotNull
    public static NightItem getDefaultLinkTool() {
        return NightItem.fromType(Material.BLAZE_ROD)
            .hideAllComponents()
            .setDisplayName(TagWrappers.GOLD.and(TagWrappers.BOLD).wrap("Link Tool"))
            .setLore(Lists.newList(
                TagWrappers.GRAY.wrap("Click a block to link it"),
                TagWrappers.GRAY.wrap("with the crate!")
            ));
    }
    @NotNull
    public static ItemStack getDefaultItem(@NotNull Crate crate) {
        return NightItem.fromType(Material.CHEST)
            .setDisplayName(crate.getName())
            .setLore(crate.getDescription())
            .hideAllComponents()
            .getItemStack();
    }

    @NotNull
    @Deprecated
    public static String createID(@NotNull String name) {
        String id = StringUtil.transformForID(name);
        if (id.isBlank()) id = UUID.randomUUID().toString().substring(0, 8);

        return id;
    }

    @NotNull
    public static String generateRewardID(@NotNull Crate crate, @NotNull ItemStack itemStack) {
        String itemName = Optional.ofNullable(ItemUtil.getDisplayNameSerialized(itemStack))
            .map(NightMessage::stripTags)
            .orElse(BukkitThing.getValue(itemStack.getType()));

        String name = Strings.varStyle(itemName).orElse(UUID.randomUUID().toString());
        // Display names using MiniMessage markdown bold (__text__) can leave leading "__" after stripTags → ugly IDs.
        name = name.replaceAll("^__+", "").trim();
        if (name.isBlank()) {
            name = UUID.randomUUID().toString().substring(0, 8);
        }

        int count = 0;
        while (crate.getReward(addCount(name, count)) != null) {
            count++;
        }

        return addCount(name, count);
    }

    /**
     * Libellé joueur / éditeur pour un ID de récompense déjà persisté : enlève les préfixes "__"
     * laissés par le Markdown bold MiniMessage (voir {@link #generateRewardID}).
     */
    @NotNull
    public static String displayRewardId(@NotNull String id) {
        return id.replaceAll("^__+", "").trim();
    }

    @NotNull
    public static String normalizeCommand(@NotNull String command) {
        String normalized = command.trim();
        String previous;
        do {
            previous = normalized;
            normalized = normalized
                .replaceFirst("^/+", "")
                .replaceFirst("(?i)^\\[CONSOLE\\]\\s*", "")
                .trim();
        } while (!normalized.equals(previous));
        return normalized;
    }

    public static boolean isValidCommand(@NotNull String command) {
        String normalized = normalizeCommand(command);
        if (normalized.isBlank()) {
            return false;
        }
        String firstPart = normalized.split("\\s+")[0];

        if (CommandUtil.getCommand(firstPart).isPresent()) {
            return true;
        }

        int index = firstPart.indexOf(':');
        String name = index >= 0 ? firstPart.substring(index + 1) : firstPart;

        return CommandUtil.getCommand(name).isPresent();
    }

    private static String addCount(@NotNull String str, int count) {
        return count <= 0 ? str : str + "_" + count;
    }

    public static boolean isSupportedParticle(@NotNull Particle particle) {
        return particle != Particle.VIBRATION && particle != Particle.DUST_COLOR_TRANSITION && particle != Particle.TRAIL;
    }

    public static boolean isSupportedParticleData(@NotNull UniParticle particle) {
        return particle.getParticle() != null && isSupportedParticleData(particle.getParticle().getDataType());
    }

    public static boolean isSupportedParticleData(@NotNull Class<?> clazz) {
        return clazz != Void.class && clazz != Vibration.class && clazz != Particle.DustTransition.class && clazz != Particle.Trail.class;
    }
}
