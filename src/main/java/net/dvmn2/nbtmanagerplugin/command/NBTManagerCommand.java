package net.dvmn2.nbtmanagerplugin.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import net.dvmn2.nbtmanagerplugin.Lang;
import net.dvmn2.nbtmanagerplugin.NBTManagerPlugin;
import net.dvmn2.nbtmanagerplugin.Permissions;
import org.bukkit.command.CommandSender;

/**
 * Brigadier tree of {@code /nbtmanager}.
 *
 * <pre>
 * /nbtmanager
 * └── reload    (nbtmanager.reload)
 * </pre>
 */
public final class NBTManagerCommand {

    private final NBTManagerPlugin plugin;

    public NBTManagerCommand(NBTManagerPlugin plugin) {
        this.plugin = plugin;
    }

    public LiteralCommandNode<CommandSourceStack> build() {
        return Commands.literal("nbtmanager")
                .requires(src -> src.getSender().hasPermission(Permissions.USE))
                .then(Commands.literal("reload")
                        .requires(src -> src.getSender().hasPermission(Permissions.RELOAD))
                        .executes(this::reload))
                .build();
    }

    private int reload(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        plugin.reloadAll();
        sender.sendMessage(Lang.get(Lang.Key.RELOADED, sender));
        return Command.SINGLE_SUCCESS;
    }
}
