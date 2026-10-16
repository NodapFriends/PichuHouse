package org.cupelt.pichuhouse.server.commands

import net.neoforged.bus.api.SubscribeEvent
import net.neoforged.fml.common.EventBusSubscriber
import net.neoforged.neoforge.event.RegisterCommandsEvent

@EventBusSubscriber
object CommandRegister {

    @SubscribeEvent
    fun registerCommands(event: RegisterCommandsEvent) {
        TestCommand.register(event.dispatcher)
    }
}