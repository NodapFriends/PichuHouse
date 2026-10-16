package org.cupelt.pichuhouse.server

import com.mojang.logging.LogUtils
import net.minecraft.server.level.ServerPlayer
import net.neoforged.fml.ModLoadingContext
import net.neoforged.fml.common.Mod
import net.neoforged.fml.config.ModConfig
import net.neoforged.fml.event.lifecycle.FMLDedicatedServerSetupEvent
import net.neoforged.neoforge.event.entity.player.PlayerEvent
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent
import net.neoforged.neoforge.event.server.ServerStoppedEvent
import org.cupelt.pichuhouse.server.db.Database
import org.cupelt.pichuhouse.server.db.DatabaseConfig
import org.cupelt.pichuhouse.server.db.tables.playerData
import org.cupelt.pichuhouse.server.db.thenOnServer
import org.cupelt.pichuhouse.server.ui.CommonShopData
import org.cupelt.pichuhouse.server.ui.CommonShopTrade
import org.slf4j.Logger
import thedarkcolour.kotlinforforge.neoforge.forge.FORGE_BUS
import thedarkcolour.kotlinforforge.neoforge.forge.MOD_BUS

@Mod(PichuhouseServer.MOD_ID)
object PichuhouseServer {
    const val MOD_ID = "pichuhouse_server"
    val LOGGER: Logger = LogUtils.getLogger()

    init {
        LOGGER.info("$MOD_ID has started!")
        ModLoadingContext.get().activeContainer.registerConfig(ModConfig.Type.COMMON, DatabaseConfig.SPEC)
        MOD_BUS.addListener(::onServerSetup)

        // 게임 이벤트 버스: 전용 서버와 싱글(통합 서버) 모두에서 불린다
        FORGE_BUS.addListener(::onServerAboutToStart)
        FORGE_BUS.addListener(::onServerStopped)
        FORGE_BUS.addListener(::onPlayerLoggedIn)
    }

    private fun onServerSetup(event: FMLDedicatedServerSetupEvent) {
        LOGGER.info("Initializing PichuhouseClient...")

        CommonShopData.init()
    }

    private fun onServerAboutToStart(event: ServerAboutToStartEvent) {
        Database.connect()
    }

    private fun onServerStopped(event: ServerStoppedEvent) {
        Database.close()
    }

    private fun onPlayerLoggedIn(event: PlayerEvent.PlayerLoggedInEvent) {
        val player = event.entity as? ServerPlayer ?: return
        if (!Database.isConnected) return

        // 플레이어 데이터 행을 만들어 두고 잔액을 보내준다
        Database.async { playerData.ensure(player.uuid, player.gameProfile.name) }
            .thenOnServer(player.server) { CommonShopTrade.sendBalance(player) }
    }
}
