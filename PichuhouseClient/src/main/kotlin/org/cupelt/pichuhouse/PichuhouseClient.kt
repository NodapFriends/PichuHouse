package org.cupelt.pichuhouse

import com.lowdragmc.lowdraglib2.LDLib2
import com.mojang.logging.LogUtils
import net.neoforged.fml.common.Mod
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent
import org.cupelt.pichuhouse.ui.LDLibManager
import org.cupelt.pichuhouse.ui.quickmenu.QuickMenuKeys
import org.slf4j.Logger
import thedarkcolour.kotlinforforge.neoforge.forge.MOD_BUS

@Mod(PichuhouseClient.MOD_ID)
object PichuhouseClient {
    const val MOD_ID = "pichuhouse_client"
    val LOGGER: Logger = LogUtils.getLogger()

    init {
        MOD_BUS.addListener(::onCommonSetup)
        MOD_BUS.addListener(::onClientSetup)

        LDLibManager.init()
        QuickMenuKeys.init()

        LOGGER.info("$MOD_ID has started!")
    }

    private fun onCommonSetup(event: FMLCommonSetupEvent) {

    }

    private fun onClientSetup(event: FMLClientSetupEvent) {
        LOGGER.info("Initializing PichuhouseClient...")
    }
}