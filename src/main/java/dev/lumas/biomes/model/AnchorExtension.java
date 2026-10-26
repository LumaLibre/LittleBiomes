package dev.lumas.biomes.model;

import dev.lumas.biomes.LittleBiomes;
import dev.lumas.biomes.configuration.OkaeriAnchorExtender;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataHolder;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public record AnchorExtension(String name, double radiusMultiplier, int radiusBonusBlocks) {

    public static final Material MATERIAL = Material.HEAVY_CORE;

    public int apply(int radiusBlocks) {
        return Math.max(1, (int) Math.round(radiusBlocks * this.radiusMultiplier) + this.radiusBonusBlocks);
    }

    public String describe() {
        List<String> parts = new ArrayList<>();
        if (this.radiusMultiplier != 1) {
            parts.add("%+d%%".formatted(Math.round((this.radiusMultiplier - 1) * 100)));
        }
        if (this.radiusBonusBlocks != 0) {
            parts.add("%+d blocks".formatted(this.radiusBonusBlocks));
        }
        return parts.isEmpty() ? "+0%" : String.join(" ", parts);
    }

    public ItemStack itemStack() {
        OkaeriAnchorExtender extender = LittleBiomes.okaeriConfig().getAnchorExtender(this.name);
        return (extender != null ? extender : OkaeriAnchorExtender.fallback()).itemStack(this);
    }

    public void writeTo(PersistentDataHolder holder) {
        KeyedData.ANCHOR_EXTENDER.set(holder, this.name);
        KeyedData.ANCHOR_EXTENDER_MULTIPLIER.set(holder, this.radiusMultiplier);
        KeyedData.ANCHOR_EXTENDER_BONUS.set(holder, this.radiusBonusBlocks);
    }

    public static void removeFrom(PersistentDataHolder holder) {
        KeyedData.ANCHOR_EXTENDER.remove(holder);
        KeyedData.ANCHOR_EXTENDER_MULTIPLIER.remove(holder);
        KeyedData.ANCHOR_EXTENDER_BONUS.remove(holder);
    }

    @Nullable
    public static AnchorExtension of(PersistentDataHolder holder) {
        String name = KeyedData.ANCHOR_EXTENDER.get(holder);
        if (name == null) {
            return null;
        }

        Double radiusMultiplier = KeyedData.ANCHOR_EXTENDER_MULTIPLIER.get(holder);
        Integer radiusBonusBlocks = KeyedData.ANCHOR_EXTENDER_BONUS.get(holder);
        return new AnchorExtension(
                name,
                radiusMultiplier != null ? radiusMultiplier : 1,
                radiusBonusBlocks != null ? radiusBonusBlocks : 0
        );
    }

    @Nullable
    public static AnchorExtension of(ItemStack itemStack) {
        return itemStack.hasItemMeta() ? of(itemStack.getItemMeta()) : null;
    }
}
