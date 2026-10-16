package org.cupelt.pichuhouse.server.commands

import com.cobblemon.mod.common.util.commandLang
import com.cobblemon.mod.common.util.player
import com.lowdragmc.lowdraglib2.editor.resource.FilePath
import com.lowdragmc.lowdraglib2.editor.resource.UIResource
import com.lowdragmc.lowdraglib2.gui.factory.PlayerUIMenuType
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI
import com.lowdragmc.lowdraglib2.gui.ui.UI
import com.lowdragmc.lowdraglib2.networking.rpc.RPCPacketDistributor
import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.arguments.ArgumentType
import com.mojang.brigadier.context.CommandContext
import net.minecraft.client.Minecraft
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.commands.arguments.ResourceLocationArgument
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import org.cupelt.pichuhouse.ui.shops.common.CommonShopUI

object TestCommand {
    fun register(dispatcher: CommandDispatcher<CommandSourceStack>) {
        dispatcher.register(
            Commands.literal("pichuhouse_debug")
                .requires {
                    it.hasPermission(2)
                }
                .then(Commands.literal("test")
                    .executes(::execute)
                )
                .then(Commands.literal("ui")
                    .then(Commands.argument("ui_location",ResourceLocationArgument.id())
                        .executes(::uiTest)
                    )
                )
        )
    }

    fun execute(ctx: CommandContext<CommandSourceStack>): Int {
        Minecraft.getInstance().player?.displayClientMessage(
            Component.literal(""),
            false
        )
        RPCPacketDistributor.rpcToPlayer(ctx.source.playerOrException, CommonShopUI.OPEN_UI_PACKET)
        return 1;
    }

    fun uiTest(ctx: CommandContext<CommandSourceStack>): Int {
        val id = ResourceLocationArgument.getId(ctx, "ui_location")

        PlayerUIMenuType.unregister(id)
        PlayerUIMenuType.register(id) { player ->
            PlayerUIMenuType.PlayerUIHolder { p ->
                val ui = UIResource.INSTANCE.resourceInstance
                    // resource location based
                    .getResource(FilePath(id))
                    ?.createUI() ?: UI.empty()
                ModularUI.of(ui, p)
            }
        }

        PlayerUIMenuType.openUI(ctx.source.playerOrException, id)
        return 1;
    }
}