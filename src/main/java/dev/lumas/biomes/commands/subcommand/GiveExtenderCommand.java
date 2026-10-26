package dev.lumas.biomes.commands.subcommand;

import dev.lumas.biomes.LittleBiomes;
import dev.lumas.biomes.commands.Subcommand;
import dev.lumas.biomes.configuration.OkaeriAnchorExtender;
import dev.lumas.biomes.model.AnchorExtension;
import dev.lumas.biomes.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class GiveExtenderCommand implements Subcommand {
    @Override
    public boolean execute(CommandSender sender, String label, List<String> args) {
        if (args.isEmpty()) {
            return false;
        }
        String extenderName = args.getFirst();

        OkaeriAnchorExtender extender = LittleBiomes.okaeriConfig().getAnchorExtender(extenderName);
        if (extender == null) {
            TextUtil.msg(sender, "No anchor extender found with name: " + extenderName);
            return true;
        }

        AnchorExtension extension = extender.extension();
        if (args.size() > 1) {
            extension = parseReach(extender, args.get(1));
            if (extension == null) {
                TextUtil.msg(sender, "Invalid reach: " + args.get(1) + ". Use a percentage like 75% or a number of extra blocks like 32.");
                return true;
            }
        }

        Player target;
        if (args.size() > 2) {
            target = Bukkit.getPlayer(args.get(2));
            if (target == null) {
                TextUtil.msg(sender, "No online player found with name: " + args.get(2));
                return true;
            }
        } else if (sender instanceof Player player) {
            target = player;
        } else {
            TextUtil.msg(sender, "You must specify a player when running this command from console.");
            return true;
        }

        target.give(extender.itemStack(extension));
        if (target != sender) {
            TextUtil.msg(sender, "Gave " + extender.name() + " extender (" + extension.describe() + ") to " + target.getName() + ".");
        }
        return true;
    }

    @Nullable
    private static AnchorExtension parseReach(OkaeriAnchorExtender extender, String reach) {
        if (reach.equalsIgnoreCase("default")) {
            return extender.extension();
        }

        try {
            if (reach.endsWith("%")) {
                double percent = Double.parseDouble(reach.substring(0, reach.length() - 1));
                return percent > 0 ? extender.extension(1 + percent / 100, 0) : null;
            }

            int blocks = Integer.parseInt(reach);
            return blocks > 0 ? extender.extension(1, blocks) : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String label, List<String> args) {
        if (args.size() == 2) {
            return List.of("default", "50%", "100%", "32", "64");
        }
        if (args.size() == 3) {
            return Bukkit.getOnlinePlayers().stream()
                    .map(Player::getName)
                    .toList();
        }
        if (args.size() > 3) {
            return List.of();
        }
        return LittleBiomes.okaeriConfig().anchorExtenders().stream()
                .map(OkaeriAnchorExtender::name)
                .toList();
    }

    @Override
    public Options options() {
        return Options.builder()
                .label("giveextender")
                .permission("littlebiomes.command.giveextender")
                .playerOnly(false)
                .usage("/<command> giveextender <extender> [reach: default|<percent>%|<blocks>] [player]")
                .build();
    }
}
