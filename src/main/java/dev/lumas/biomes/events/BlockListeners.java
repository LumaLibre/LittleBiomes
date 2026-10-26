package dev.lumas.biomes.events;

import com.google.common.base.Preconditions;
import dev.lumas.biomes.util.Executors;
import dev.lumas.biomes.LittleBiomes;
import dev.lumas.biomes.model.AnchorExtension;
import dev.lumas.biomes.model.CachedLittleBiomes;
import dev.lumas.biomes.model.KeyedData;
import dev.lumas.biomes.model.PlacedLittleBiome;
import dev.lumas.biomes.model.SimpleBlockLocation;
import dev.lumas.biomes.model.WorldTiedChunkLocation;
import dev.wyck.renderer.updater.BiomeUpdater;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.SoundCategory;
import org.bukkit.SoundGroup;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Levelled;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;

public class BlockListeners implements Listener {

    private static final BiomeUpdater BIOME_UPDATER = BiomeUpdater.of(LittleBiomes.instance());
    private static final BlockData AIR_BLOCK_DATA = Material.AIR.createBlockData();
    private static final Queue<UUID> ON_COOLDOWN = new ConcurrentLinkedQueue<>();

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        Chunk chunk = block.getChunk();
        WorldTiedChunkLocation worldTiedChunkLocation = WorldTiedChunkLocation.of(chunk);
        if (!CachedLittleBiomes.INSTANCE.isChunkCached(worldTiedChunkLocation)) {
            return; // Chunk does not have an anchor in it
        }

        String serializedAnchor = KeyedData.ANCHOR_BLOCK.get(chunk);
        Preconditions.checkNotNull(serializedAnchor, "Expected to find anchor data for little biome in chunk (%d, %d) in world %s".formatted(
                chunk.getX(), chunk.getZ(), chunk.getWorld().getName()
        ));

        SimpleBlockLocation anchorLocation = SimpleBlockLocation.fromSerialized(serializedAnchor, chunk.getWorld());

        boolean isExtender = isExtenderBlock(chunk, anchorLocation, block);
        if (!isExtender && !anchorLocation.matchesBlock(block)) {
            return; // Only proceed if the broken block is the anchor or its extender
        }

        Player player = event.getPlayer();
        if (ON_COOLDOWN.contains(player.getUniqueId())) {
            player.sendActionBar(Component.text("You're on cooldown! Please wait a moment before trying again.").color(NamedTextColor.RED));
            event.setCancelled(true);
            return;
        }

        PlacedLittleBiome placedLittleBiome = PlacedLittleBiome.fromChunk(chunk);
        boolean dropItems = player.getGameMode() != GameMode.CREATIVE;
        if (isExtender) {
            removeExtension(chunk, placedLittleBiome);
        } else {
            placedLittleBiome.onRemove(block);
            CachedLittleBiomes.INSTANCE.uncacheChunk(worldTiedChunkLocation);
            popExtender(block, placedLittleBiome.extension(), dropItems);
        }

        // Covers the extended radius too, so chunks that fall out of it get refreshed
        BIOME_UPDATER.updateChunkRadius(chunk, placedLittleBiome.chunkRadius());

        if (dropItems) {
            event.setDropItems(false);
            ItemStack drop = isExtender
                    ? Preconditions.checkNotNull(placedLittleBiome.extension()).itemStack()
                    : placedLittleBiome.anchorItemStack();
            block.getWorld().dropItemNaturally(block.getLocation().toCenterLocation(), drop);
            doCooldown(player);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        ItemStack itemStack = event.getItemInHand();

        if (KeyedData.ANCHOR_EXTENDER.matches(itemStack)) {
            checkExtenderPlace(event);
            return;
        }

        if (!KeyedData.ANCHOR.matches(itemStack)) {
            return; // Not a little biome anchor
        }

        Block block = event.getBlockPlaced();
        Block blowBelow = block.getRelative(BlockFace.DOWN);
        if (!blowBelow.isSolid()) {
            event.setCancelled(true);
            return;
        }

        // Check if the chunk already has a little biome
        Chunk chunk = block.getChunk();
        if (KeyedData.CHUNK_BIOME.matches(chunk)) {
            event.getPlayer().sendMessage("This chunk already has a little biome assigned.");
            event.setCancelled(true);
            return;
        }


        SimpleBlockLocation simpleBlockLocation = SimpleBlockLocation.of(block.getWorld(), block.getX(), block.getY(), block.getZ());

        PlacedLittleBiome placedLittleBiome = PlacedLittleBiome.fromItem(simpleBlockLocation, itemStack);
        placedLittleBiome.onPlace(block);
        WorldTiedChunkLocation worldTiedChunkLocation = WorldTiedChunkLocation.of(block.getChunk());
        CachedLittleBiomes.INSTANCE.cacheChunk(worldTiedChunkLocation, placedLittleBiome.biomeKey(), simpleBlockLocation, placedLittleBiome.radiusBlocks(), null);

        BIOME_UPDATER.updateChunkRadius(block.getChunk(), placedLittleBiome.chunkRadius());
    }

    private void checkExtenderPlace(BlockPlaceEvent event) {
        Block block = event.getBlockPlaced();
        SimpleBlockLocation anchorLocation = anchorLocationOf(block.getChunk());
        if (anchorLocation == null || !anchorLocation.matchesBlock(block.getRelative(BlockFace.DOWN))) {
            event.getPlayer().sendActionBar(Component.text("Anchor extenders can only be placed on top of a biome anchor.").color(NamedTextColor.RED));
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onExtenderPlaced(BlockPlaceEvent event) {
        AnchorExtension extension = AnchorExtension.of(event.getItemInHand());
        if (extension == null) {
            return; // Not an anchor extender
        }

        Chunk chunk = event.getBlockPlaced().getChunk();
        // The spot on top of the anchor was free, so any extension still stored here is left over
        // from an extender that's gone. Overwrite it, but still refresh the area it covered.
        PlacedLittleBiome previous = PlacedLittleBiome.fromChunk(chunk);
        extension.writeTo(chunk);

        PlacedLittleBiome placedLittleBiome = PlacedLittleBiome.fromChunk(chunk);
        CachedLittleBiomes.INSTANCE.cacheChunk(WorldTiedChunkLocation.of(chunk), placedLittleBiome.biomeKey(),
                placedLittleBiome.anchor(), placedLittleBiome.radiusBlocks(), placedLittleBiome.extension());

        BIOME_UPDATER.updateChunkRadius(chunk, Math.max(previous.chunkRadius(), placedLittleBiome.chunkRadius()));
        LittleBiomes.debug("Extended anchor at %s in world %s with %s (%s)".formatted(
                placedLittleBiome.anchor().serialize(), chunk.getWorld().getName(), extension.name(), extension.describe()
        ));
    }


    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        if (movesAnchor(event.getBlocks())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        if (movesAnchor(event.getBlocks())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockPhysics(EntityChangeBlockEvent event) {
        Block block = event.getBlock();
        Chunk chunk = block.getChunk();
        WorldTiedChunkLocation worldTiedChunkLocation = WorldTiedChunkLocation.of(chunk);
        if (!CachedLittleBiomes.INSTANCE.isChunkCached(worldTiedChunkLocation)) {
            return; // Chunk does not have an anchor in it
        }

        Set<Material> checkBlockPhysMaterials = LittleBiomes.okaeriConfig().checkBlockPhysAnchorMaterials();
        if (!checkBlockPhysMaterials.contains(block.getType())) {
            return; // Not a material we care about
        }

        String serializedAnchor = Preconditions.checkNotNull(KeyedData.ANCHOR_BLOCK.get(chunk), "Expected to find anchor data for little biome in chunk (%d, %d) in world %s".formatted(block.getChunk().getX(), block.getChunk().getZ(), block.getWorld().getName()));
        SimpleBlockLocation anchorLocation = SimpleBlockLocation.fromSerialized(serializedAnchor, block.getWorld());
        if (!anchorLocation.matchesBlock(block)) {
            return; // Not the anchor block
        }


        PlacedLittleBiome placedLittleBiome = PlacedLittleBiome.fromChunk(chunk);
        placedLittleBiome.onRemove(block);
        CachedLittleBiomes.INSTANCE.uncacheChunk(worldTiedChunkLocation);

        block.setBlockData(AIR_BLOCK_DATA); // Remove the anchor block
        block.getWorld().dropItemNaturally(block.getLocation().toCenterLocation(), placedLittleBiome.anchorItemStack());
        popExtender(block, placedLittleBiome.extension(), true);


        event.setCancelled(true); // Prevent physics updates on the anchor block


        BIOME_UPDATER.updateChunkRadius(chunk, placedLittleBiome.chunkRadius());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerInteract(PlayerInteractEvent event) {
        Block clickedBlock = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || clickedBlock == null) {
            return;
        }

        Chunk chunk = clickedBlock.getChunk();
        if (!CachedLittleBiomes.INSTANCE.isChunkCached(WorldTiedChunkLocation.of(chunk))) {
            return; // Chunk does not have an anchor in it
        }

        SimpleBlockLocation anchorLocation = anchorLocationOf(chunk);
        if (anchorLocation == null || !anchorLocation.matchesBlock(clickedBlock)) {
            return; // Not the anchor block
        }

        event.setCancelled(true); // Never let the anchor be used, e.g. opening an anvil's GUI

        Player player = event.getPlayer();
        EquipmentSlot hand = event.getHand();
        ItemStack itemStack = event.getItem();
        if (hand == null || itemStack == null || !KeyedData.ANCHOR_EXTENDER.matches(itemStack)) {
            return;
        }
        if (hand == EquipmentSlot.OFF_HAND && KeyedData.ANCHOR_EXTENDER.matches(player.getInventory().getItemInMainHand())) {
            return; // Already tried with the main hand
        }

        placeExtender(player, hand, clickedBlock);
    }

    private static void placeExtender(Player player, EquipmentSlot hand, Block anchorBlock) {
        Block block = anchorBlock.getRelative(BlockFace.UP);
        if (block.getType() == AnchorExtension.MATERIAL) {
            player.sendActionBar(Component.text("This anchor has already been extended.").color(NamedTextColor.RED));
            return;
        }
        if (!block.isReplaceable()) {
            player.sendActionBar(Component.text("There's no room on top of this anchor.").color(NamedTextColor.RED));
            return;
        }

        ItemStack itemStack = player.getInventory().getItem(hand);
        BlockState replacedState = block.getState();
        BlockData blockData = AnchorExtension.MATERIAL.createBlockData();
        if (blockData instanceof Waterlogged waterlogged) {
            waterlogged.setWaterlogged(block.getBlockData() instanceof Levelled levelled
                    && block.getType() == Material.WATER && levelled.getLevel() == 0);
        }
        block.setBlockData(blockData);

        BlockPlaceEvent placeEvent = new BlockPlaceEvent(block, replacedState, anchorBlock, itemStack, player, true, hand);
        if (!placeEvent.callEvent()) {
            replacedState.update(true, false);
            return;
        }

        if (player.getGameMode() != GameMode.CREATIVE) {
            player.getInventory().setItem(hand, itemStack.subtract());
        }
        SoundGroup soundGroup = blockData.getSoundGroup();
        block.getWorld().playSound(block.getLocation().toCenterLocation(), soundGroup.getPlaceSound(), SoundCategory.BLOCKS,
                (soundGroup.getVolume() + 1) / 2, soundGroup.getPitch() * 0.8f);
        player.swingHand(hand);
    }


    @Nullable
    private static SimpleBlockLocation anchorLocationOf(Chunk chunk) {
        String serializedAnchor = KeyedData.ANCHOR_BLOCK.get(chunk);
        return serializedAnchor != null ? SimpleBlockLocation.fromSerialized(serializedAnchor, chunk.getWorld()) : null;
    }

    private static boolean isExtenderBlock(Chunk chunk, SimpleBlockLocation anchorLocation, Block block) {
        return KeyedData.ANCHOR_EXTENDER.matches(chunk) && anchorLocation.above().matchesBlock(block);
    }

    private static boolean movesAnchor(List<Block> blocks) {
        for (Block block : blocks) {
            Chunk chunk = block.getChunk();
            if (!CachedLittleBiomes.INSTANCE.isChunkCached(WorldTiedChunkLocation.of(chunk))) {
                continue; // Chunk does not have an anchor in it
            }

            SimpleBlockLocation anchorLocation = anchorLocationOf(chunk);
            if (anchorLocation != null && (anchorLocation.matchesBlock(block) || isExtenderBlock(chunk, anchorLocation, block))) {
                return true;
            }
        }
        return false;
    }

    private static void removeExtension(Chunk chunk, PlacedLittleBiome placedLittleBiome) {
        AnchorExtension.removeFrom(chunk);
        CachedLittleBiomes.INSTANCE.cacheChunk(WorldTiedChunkLocation.of(chunk), placedLittleBiome.biomeKey(),
                placedLittleBiome.anchor(), placedLittleBiome.radiusBlocks(), null);
    }

    private static void popExtender(Block anchorBlock, @Nullable AnchorExtension extension, boolean dropItem) {
        if (extension == null) {
            return;
        }

        Block extenderBlock = anchorBlock.getRelative(BlockFace.UP);
        if (extenderBlock.getType() != AnchorExtension.MATERIAL) {
            return;
        }

        extenderBlock.setBlockData(AIR_BLOCK_DATA);
        if (dropItem) {
            extenderBlock.getWorld().dropItemNaturally(extenderBlock.getLocation().toCenterLocation(), extension.itemStack());
        }
    }



    private void doCooldown(Player player) {
        int delay = LittleBiomes.okaeriConfig().anchorBreakCooldown();
        if (delay <= 0) {
            return;
        }

        ON_COOLDOWN.add(player.getUniqueId());
        Executors.runDelayedAsync(delay, TimeUnit.SECONDS, task -> {
            ON_COOLDOWN.remove(player.getUniqueId());
        });
    }
}
