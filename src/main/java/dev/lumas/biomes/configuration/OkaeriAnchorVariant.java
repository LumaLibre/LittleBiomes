package dev.lumas.biomes.configuration;

import dev.lumas.biomes.LittleBiomes;
import dev.lumas.biomes.model.KeyedData;
import eu.okaeri.configs.OkaeriConfig;
import lombok.Getter;
import lombok.experimental.Accessors;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;

@Getter
@Accessors(fluent = true)
public class OkaeriAnchorVariant extends OkaeriConfig {

    private String name;
    private String biome;
    private Material anchorMaterial;
    private String anchorDisplayName;
    private List<String> anchorLore;
    private int anchorBiomeRadiusBlocks;


    @Nullable
    public OkaeriLittleBiome littleBiome() {
        return LittleBiomes.okaeriConfig().getLittleBiomeByName(this.biome);
    }

    @Nullable
    public ItemStack anchorItem() {
        return anchorItem(this.anchorBiomeRadiusBlocks);
    }

    @Nullable
    public ItemStack anchorItem(int radiusBlocks) {
        OkaeriLittleBiome littleBiome = littleBiome();
        if (littleBiome == null) {
            return null;
        }

        ItemStack itemStack = littleBiome.anchorItem(
                this.anchorMaterial != null ? this.anchorMaterial : littleBiome.anchorMaterial(),
                this.anchorDisplayName != null ? this.anchorDisplayName : littleBiome.anchorDisplayName(),
                this.anchorLore != null ? this.anchorLore : littleBiome.anchorLore()
        );
        itemStack.editMeta(meta -> {
            KeyedData.ANCHOR_RADIUS.set(meta, radiusBlocks);
            KeyedData.ANCHOR_VARIANT.set(meta, this.name);
        });
        return itemStack;
    }


    public static OkaeriAnchorVariant of(String name, String biome, Material anchorMaterial, String anchorDisplayName,
                                         List<String> anchorLore, int anchorBiomeRadiusBlocks) {
        OkaeriAnchorVariant variant = new OkaeriAnchorVariant();
        variant.name = name;
        variant.biome = biome;
        variant.anchorMaterial = anchorMaterial;
        variant.anchorDisplayName = anchorDisplayName;
        variant.anchorLore = anchorLore;
        variant.anchorBiomeRadiusBlocks = anchorBiomeRadiusBlocks;
        return variant;
    }
}
