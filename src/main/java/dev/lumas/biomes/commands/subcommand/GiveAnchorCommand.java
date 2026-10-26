package dev.lumas.biomes.commands.subcommand;

import dev.lumas.biomes.LittleBiomes;
import dev.lumas.biomes.commands.Subcommand;
import dev.lumas.biomes.configuration.OkaeriAnchorVariant;
import dev.lumas.biomes.configuration.OkaeriLittleBiome;
import dev.lumas.biomes.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.stream.Stream;

public class GiveAnchorCommand implements Subcommand {
    @Override
    public boolean execute(CommandSender sender, String label, List<String> args) {
        if (args.isEmpty()) {
            return false;
        }
        String biomeName = args.getFirst();

        ItemStack anchorItem;
        OkaeriLittleBiome okaeriLittleBiome = LittleBiomes.okaeriConfig().getLittleBiomeByName(biomeName);
        if (okaeriLittleBiome != null) {
            anchorItem = okaeriLittleBiome.anchorItem();
        } else {
            OkaeriAnchorVariant anchorVariant = LittleBiomes.okaeriConfig().getAnchorVariant(biomeName);
            if (anchorVariant == null) {
                TextUtil.msg(sender, "No little biome or anchor variant found with name: " + biomeName);
                return true;
            }

            anchorItem = anchorVariant.anchorItem();
            if (anchorItem == null) {
                TextUtil.msg(sender, "Anchor variant " + anchorVariant.name() + " points at a little biome that doesn't exist: " + anchorVariant.biome());
                return true;
            }
        }

        Player target;
        if (args.size() > 1) {
            target = Bukkit.getPlayer(args.get(1));
            if (target == null) {
                TextUtil.msg(sender, "No online player found with name: " + args.get(1));
                return true;
            }
        } else if (sender instanceof Player player) {
            target = player;
        } else {
            TextUtil.msg(sender, "You must specify a player when running this command from console.");
            return true;
        }

        target.give(anchorItem);
        if (target != sender) {
            TextUtil.msg(sender, "Gave " + biomeName + " anchor to " + target.getName() + ".");
        }
        return true;
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String label, List<String> args) {
        if (args.size() == 2) {
            return Bukkit.getOnlinePlayers().stream()
                    .map(Player::getName)
                    .toList();
        }
        if (args.size() > 2) {
            return List.of();
        }
        return Stream.concat(
                LittleBiomes.okaeriConfig().littleBiomes().stream().map(OkaeriLittleBiome::name),
                LittleBiomes.okaeriConfig().anchorVariants().stream().map(OkaeriAnchorVariant::name)
        ).toList();
    }

    @Override
    public Options options() {
        return Options.builder()
                .label("giveanchor")
                .permission("littlebiomes.command.giveanchor")
                .playerOnly(false)
                .usage("/<command> giveanchor <biome|variant> [player]")
                .build();
    }
}
