package dev.lumas.biomes.gui;

import dev.lumas.biomes.LittleBiomes;
import dev.lumas.biomes.configuration.OkaeriLittleBiome;
import dev.lumas.biomes.model.KeyedData;
import dev.lumas.biomes.model.PersonalBiomes;
import dev.lumas.biomes.util.Executors;
import dev.lumas.biomes.util.TextUtil;
import dev.wyck.keys.ResourceKey;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class PersonalAnchorMenu implements InventoryHolder {

    public static final int ANCHOR_SLOT = 13;

    private static final int MENU_ROWS = 3;
    private static final int ROW_WIDTH = 9;
    private static final int MENU_SIZE = MENU_ROWS * ROW_WIDTH;

    private static final String TITLE = "<dark_gray><b>Personal Biome Anchor";

    private static final Material EMPTY_SLOT_MATERIAL = Material.ANVIL;
    private static final String EMPTY_SLOT_NAME = "<gray>Empty Slot";
    private static final List<String> EMPTY_SLOT_LORE = List.of(
            "<dark_gray>Place a biome anchor here and close",
            "<dark_gray>this menu to use it on a personal biome.",
            "",
            "<dark_gray>Toggle it with <gray>/pbiome<dark_gray>."
    );

    private static final Material FILLER = Material.GRAY_STAINED_GLASS_PANE;

    private static final Material[] DECORATION_ROW = {
            Material.GREEN_STAINED_GLASS_PANE,
            Material.BUSH,
            Material.FERN,
            Material.BUSH,
            Material.TORCHFLOWER,
            Material.BUSH,
            Material.FERN,
            Material.BUSH,
            Material.GREEN_STAINED_GLASS_PANE
    };

    private final Player owner;
    private final Inventory inventory;
    private final @Nullable ResourceKey activeWhenOpened;

    private PersonalAnchorMenu(Player owner, Player viewer) {
        this.owner = owner;
        this.activeWhenOpened = PersonalBiomes.INSTANCE.activeBiome(owner);
        String title = owner.equals(viewer) ? TITLE : TITLE + " <gray>(%s)".formatted(owner.getName());
        this.inventory = Bukkit.createInventory(this, MENU_SIZE, TextUtil.minimessage(title));

        decorate();
        renderAnchorSlot();
    }

    public static void open(Player owner, Player viewer) {
        PersonalAnchorMenu menu = new PersonalAnchorMenu(owner, viewer);

        ResourceKey storedAnchor = menu.storedAnchor();
        if (storedAnchor != null && LittleBiomes.okaeriConfig().getLittleBiome(storedAnchor) == null) {
            TextUtil.msg(viewer, "<red>%s stored anchor's biome (<gray>%s<!b><red>) no longer exists. Let a staff member know!".formatted(
                    menu.isOwner(viewer) ? "Your" : owner.getName() + "'s", storedAnchor));
        }

        Executors.sync(viewer, () -> viewer.openInventory(menu.getInventory()));
    }


    @Override
    public @NotNull Inventory getInventory() {
        return this.inventory;
    }

    public Player owner() {
        return this.owner;
    }

    public boolean isOwner(Player player) {
        return this.owner.equals(player);
    }

    // Always read from the owner's live state, so two menus open on the same owner (the owner and an admin)
    // can't both withdraw the same anchor.
    @Nullable
    public ResourceKey storedAnchor() {
        return PersonalBiomes.INSTANCE.state(this.owner).anchorKey();
    }

    public boolean hasAnchor() {
        return storedAnchor() != null;
    }

    public boolean activeBiomeChanged() {
        return !Objects.equals(this.activeWhenOpened, PersonalBiomes.INSTANCE.activeBiome(this.owner));
    }


    @Nullable
    public ItemStack withdraw(Player viewer) {
        ResourceKey storedAnchor = storedAnchor();
        if (storedAnchor == null) {
            renderAnchorSlot();
            return null;
        }

        OkaeriLittleBiome littleBiome = LittleBiomes.okaeriConfig().getLittleBiome(storedAnchor);
        if (littleBiome == null) {
            TextUtil.msg(viewer, "<red>That anchor's biome no longer exists, so it can't be handed back yet.");
            return null;
        }

        PersonalBiomes.INSTANCE.setAnchor(this.owner, null);
        renderAnchorSlot();
        return littleBiome.anchorItem();
    }

    public boolean deposit(Player viewer, @Nullable ItemStack candidate) {
        if (hasAnchor() || candidate == null || !KeyedData.ANCHOR.matches(candidate)) {
            return false;
        }

        String serializedKey = KeyedData.ANCHOR.get(candidate);
        if (serializedKey == null) {
            return false;
        }

        ResourceKey anchorKey;
        try {
            anchorKey = ResourceKey.fromString(serializedKey);
        } catch (RuntimeException e) {
            return false;
        }

        if (LittleBiomes.okaeriConfig().getLittleBiome(anchorKey) == null) {
            TextUtil.msg(viewer, "<red>That anchor's biome is not configured on this server.");
            return false;
        }

        // Only the biome key is stored for personal biomes, so a sized anchor would come back as a regular one.
        if (KeyedData.ANCHOR_RADIUS.matches(candidate) || KeyedData.ANCHOR_VARIANT.matches(candidate)) {
            TextUtil.msg(viewer, "<red>Only regular-sized anchors can be used as a personal biome.");
            return false;
        }

        PersonalBiomes.INSTANCE.setAnchor(this.owner, anchorKey);
        renderAnchorSlot();
        return true;
    }


    private void renderAnchorSlot() {
        ResourceKey storedAnchor = storedAnchor();
        OkaeriLittleBiome littleBiome = storedAnchor == null
                ? null
                : LittleBiomes.okaeriConfig().getLittleBiome(storedAnchor);

        this.inventory.setItem(ANCHOR_SLOT, littleBiome != null ? littleBiome.anchorItem() : emptySlotItem());
    }

    private void decorate() {
        ItemStack filler = decoration(FILLER);
        for (int slot = 0; slot < MENU_SIZE; slot++) {
            this.inventory.setItem(slot, filler);
        }

        for (int column = 0; column < ROW_WIDTH; column++) {
            ItemStack decoration = decoration(DECORATION_ROW[column]);
            this.inventory.setItem(column, decoration);
            this.inventory.setItem(MENU_SIZE - ROW_WIDTH + column, decoration);
        }
    }

    private static ItemStack emptySlotItem() {
        ItemStack itemStack = new ItemStack(EMPTY_SLOT_MATERIAL);
        itemStack.editMeta(meta -> {
            meta.displayName(TextUtil.minimessage("<!i>" + EMPTY_SLOT_NAME));
            meta.lore(EMPTY_SLOT_LORE.stream()
                    .map(line -> TextUtil.minimessage("<!i>" + line))
                    .toList());
        });
        return itemStack;
    }

    private static ItemStack decoration(Material material) {
        ItemStack itemStack = new ItemStack(material);
        itemStack.editMeta(meta -> {
            meta.displayName(Component.empty());
            meta.addItemFlags(ItemFlag.values());
        });
        return itemStack;
    }

    public static void give(Player player, ItemStack itemStack) {
        Map<Integer, ItemStack> leftovers = player.getInventory().addItem(itemStack);
        for (ItemStack leftover : leftovers.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), leftover);
        }
    }
}
