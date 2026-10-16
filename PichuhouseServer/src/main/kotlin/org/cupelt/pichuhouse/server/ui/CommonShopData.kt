package org.cupelt.pichuhouse.server.ui

import com.lowdragmc.lowdraglib2.gui.factory.PlayerUIMenuType
import com.lowdragmc.lowdraglib2.networking.rpc.RPCPacket
import com.lowdragmc.lowdraglib2.networking.rpc.RPCPacketDistributor
import com.lowdragmc.lowdraglib2.syncdata.rpc.RPCSender
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.neoforged.fml.loading.FMLPaths
import org.cupelt.pichuhouse.server.PichuhouseServer
import org.cupelt.pichuhouse.ui.shops.common.CommonShopUI
import org.cupelt.pichuhouse.ui.shops.common.network.CommonShopEntry
import org.cupelt.pichuhouse.ui.shops.common.network.CommonShopEntryList
import org.cupelt.pichuhouse.ui.shops.common.network.ShopCategory
import java.nio.file.Files
import java.nio.file.Path

object CommonShopData {
    private val dir: Path = FMLPaths.CONFIGDIR.get().resolve(PichuhouseServer.MOD_ID)
    private val file: Path = dir.resolve("shop.json")

    private var entry: MutableList<CommonShopEntry> = mutableListOf(
        CommonShopEntry("test", emptyList(), 100, 50, ItemStack(Items.APPLE)),
        CommonShopEntry("diamond", listOf(ShopCategory.MINE), 100, 75, ItemStack(Items.DIAMOND))
    )

    fun init() {
        Files.createDirectories(dir)
        if (Files.notExists(file)) {
            Files.writeString(file, DEFAULT_JSON)
        }
    }

    fun findEntry(id: String): CommonShopEntry? = entry.find { it.id == id }

    @JvmStatic
    @RPCPacket(CommonShopUI.REQUEST_SHOP_ENTRY_PACKET)
    fun onRequestShopEntry(sender: RPCSender) {
        val player = sender.asPlayer() ?: return
        RPCPacketDistributor.rpcToPlayer(
            player,
            CommonShopUI.UPDATE_SHOP_ENTRY_PACKET,
            CommonShopEntryList(entry)
        )
        CommonShopTrade.sendBalance(player)
    }


    private const val DEFAULT_JSON = """{ "categories": [] }"""
}