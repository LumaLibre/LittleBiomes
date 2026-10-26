package dev.lumas.biomes.model;

import com.google.common.base.Preconditions;
import dev.wyck.keys.ResourceKey;
import lombok.Builder;
import lombok.Getter;
import lombok.experimental.Accessors;
import dev.lumas.biomes.LittleBiomes;
import dev.lumas.biomes.configuration.OkaeriAnchorVariant;
import dev.lumas.biomes.configuration.OkaeriLittleBiome;
import org.bukkit.Chunk;
import org.bukkit.block.Block;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataHolder;
import org.jetbrains.annotations.Nullable;

@Getter
@Builder
@Accessors(fluent = true)
public class PlacedLittleBiome {

    private final SimpleBlockLocation anchor;
    private final ResourceKey biomeKey;
    // Null means the biome's configured radius
    private final @Nullable Integer radiusBlocks;
    private final @Nullable String variant;
    // The extender sitting on top of this anchor, if any
    private final @Nullable AnchorExtension extension;


    public PlacedLittleBiome(SimpleBlockLocation anchor, ResourceKey biomeKey, @Nullable Integer radiusBlocks, @Nullable String variant, @Nullable AnchorExtension extension) {
        this.anchor = anchor;
        this.biomeKey = biomeKey;
        this.radiusBlocks = radiusBlocks;
        this.variant = variant;
        this.extension = extension;
    }

    public PlacedLittleBiome(SimpleBlockLocation anchor, ResourceKey biomeKey, @Nullable Integer radiusBlocks, @Nullable String variant) {
        this(anchor, biomeKey, radiusBlocks, variant, null);
    }

    public PlacedLittleBiome(SimpleBlockLocation anchor, ResourceKey biomeKey) {
        this(anchor, biomeKey, null, null);
    }

    public String name() {
        return biomeKey.key().value();
    }

    public int chunkRadius() {
        return LittleBiomes.okaeriConfig().anchorBiomeChunkRadius(this.biomeKey, this.radiusBlocks, this.extension);
    }

    public void onPlace(Block block) {
        Chunk chunk = block.getChunk();
        SimpleBlockLocation simpleBlockLocation = SimpleBlockLocation.of(chunk.getWorld(), block.getX(), block.getY(), block.getZ());

        Preconditions.checkState(!KeyedData.CHUNK_BIOME.matches(chunk),
                "Chunk at (%d, %d) in world %s already has a little biome assigned.".formatted(
                        chunk.getX(), chunk.getZ(), chunk.getWorld().getName()
                ));

        KeyedData.ANCHOR_BLOCK.set(chunk, simpleBlockLocation.serialize());
        KeyedData.CHUNK_BIOME.set(chunk, this.biomeKey.toString());
        if (this.radiusBlocks != null) {
            KeyedData.ANCHOR_RADIUS.set(chunk, this.radiusBlocks);
        }
        if (this.variant != null) {
            KeyedData.ANCHOR_VARIANT.set(chunk, this.variant);
        }

        LittleBiomes.debug("Placed little biome %s at chunk (%d, %d) in world %s with anchor at %s".formatted(
                this.biomeKey,
                chunk.getX(),
                chunk.getZ(),
                chunk.getWorld().getName(),
                simpleBlockLocation.serialize()
        ));
    }


    public void onRemove(Block block) {
        Chunk chunk = block.getChunk();

        KeyedData.ANCHOR_BLOCK.remove(chunk);
        KeyedData.CHUNK_BIOME.remove(chunk);
        KeyedData.ANCHOR_RADIUS.remove(chunk);
        KeyedData.ANCHOR_VARIANT.remove(chunk);
        AnchorExtension.removeFrom(chunk);

        LittleBiomes.debug("Removed little biome from chunk (%d, %d) in world %s".formatted(
                chunk.getX(),
                chunk.getZ(),
                chunk.getWorld().getName()
        ));
    }

    public ItemStack anchorItemStack() {
        OkaeriLittleBiome littleBiomeConfig = LittleBiomes.okaeriConfig().getLittleBiomeByName(this.name());
        Preconditions.checkNotNull(littleBiomeConfig, "No little biome config found for biome key: " + this.biomeKey);

        if (this.variant != null) {
            OkaeriAnchorVariant anchorVariant = LittleBiomes.okaeriConfig().getAnchorVariant(this.variant);
            if (anchorVariant != null && littleBiomeConfig == anchorVariant.littleBiome()) {
                ItemStack itemStack = anchorVariant.anchorItem(
                        LittleBiomes.okaeriConfig().anchorBiomeRadiusBlocks(this.biomeKey, this.radiusBlocks));
                if (itemStack != null) {
                    return itemStack;
                }
            }
        }

        ItemStack itemStack = littleBiomeConfig.anchorItem();
        if (this.radiusBlocks != null || this.variant != null) {
            itemStack.editMeta(meta -> {
                if (this.radiusBlocks != null) {
                    KeyedData.ANCHOR_RADIUS.set(meta, this.radiusBlocks);
                }
                if (this.variant != null) {
                    KeyedData.ANCHOR_VARIANT.set(meta, this.variant);
                }
            });
        }
        return itemStack;
    }


    @Nullable
    public static Integer radiusOf(PersistentDataHolder holder) {
        Integer radiusBlocks = KeyedData.ANCHOR_RADIUS.get(holder);
        return radiusBlocks != null && radiusBlocks > 0 ? radiusBlocks : null;
    }

    public static PlacedLittleBiome fromItem(SimpleBlockLocation anchor, ItemStack itemStack) {
        String biomeKeyString = Preconditions.checkNotNull(KeyedData.ANCHOR.get(itemStack), "Expected biome name in anchor item stack.");
        if (!itemStack.hasItemMeta()) {
            return new PlacedLittleBiome(anchor, ResourceKey.fromString(biomeKeyString));
        }

        var meta = itemStack.getItemMeta();
        return new PlacedLittleBiome(anchor, ResourceKey.fromString(biomeKeyString), radiusOf(meta), KeyedData.ANCHOR_VARIANT.get(meta));
    }


    public static PlacedLittleBiome fromChunk(Chunk chunk) {
        String serializedAnchor = KeyedData.ANCHOR_BLOCK.get(chunk);

        Preconditions.checkNotNull(serializedAnchor, "Expected to find anchor data for little biome in chunk (%d, %d) in world %s".formatted(
                chunk.getX(), chunk.getZ(), chunk.getWorld().getName()
        ));

        SimpleBlockLocation anchorLocation = SimpleBlockLocation.fromSerialized(serializedAnchor, chunk.getWorld());
        String biomeKeyString = KeyedData.CHUNK_BIOME.get(chunk);

        Preconditions.checkNotNull(biomeKeyString, "Expected to find biome key data for little biome in chunk (%d, %d) in world %s".formatted(
                chunk.getX(), chunk.getZ(), chunk.getWorld().getName()
        ));

        ResourceKey biomeKey = ResourceKey.fromString(biomeKeyString);

        return new PlacedLittleBiome(anchorLocation, biomeKey, radiusOf(chunk), KeyedData.ANCHOR_VARIANT.get(chunk), AnchorExtension.of(chunk));
    }


}
