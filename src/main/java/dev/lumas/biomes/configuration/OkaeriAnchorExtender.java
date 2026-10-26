package dev.lumas.biomes.configuration;

import dev.lumas.biomes.model.AnchorExtension;
import dev.lumas.biomes.util.TextUtil;
import eu.okaeri.configs.OkaeriConfig;
import lombok.Getter;
import lombok.experimental.Accessors;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;

import java.util.List;

@Getter
@Accessors(fluent = true)
public class OkaeriAnchorExtender extends OkaeriConfig {

    private String name;
    private String displayName;
    private List<String> lore;
    private double radiusMultiplier = 1.5;
    private int radiusBonusBlocks = 0;


    public AnchorExtension extension() {
        return extension(this.radiusMultiplier, this.radiusBonusBlocks);
    }

    public AnchorExtension extension(double radiusMultiplier, int radiusBonusBlocks) {
        return new AnchorExtension(this.name, radiusMultiplier, radiusBonusBlocks);
    }

    public ItemStack itemStack() {
        return itemStack(extension());
    }

    public ItemStack itemStack(AnchorExtension extension) {
        String reach = extension.describe();
        ItemStack itemStack = new ItemStack(AnchorExtension.MATERIAL);
        itemStack.editMeta(meta -> {
            meta.displayName(TextUtil.minimessage("<!i>" + this.displayName.replace("%reach%", reach)));
            meta.addEnchant(Enchantment.LURE, 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            if (this.lore != null) {
                meta.lore(this.lore.stream()
                        .map(line -> TextUtil.minimessage("<!i>" + line.replace("%reach%", reach)))
                        .toList()
                );
            }
            extension.writeTo(meta);
        });
        return itemStack;
    }


    public static OkaeriAnchorExtender fallback() {
        return of(
                "fallback",
                "<#9AFB82><b>Biome Anchor</b></#9AFB82> <#F7FFC9>Extender",
                List.of("<gray>Extends a biome anchor's reach by <#F7FFC9>%reach%"),
                1.5,
                0
        );
    }


    public static OkaeriAnchorExtender of(String name, String displayName, List<String> lore,
                                          double radiusMultiplier, int radiusBonusBlocks) {
        OkaeriAnchorExtender extender = new OkaeriAnchorExtender();
        extender.name = name;
        extender.displayName = displayName;
        extender.lore = lore;
        extender.radiusMultiplier = radiusMultiplier;
        extender.radiusBonusBlocks = radiusBonusBlocks;
        return extender;
    }
}
