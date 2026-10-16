package org.cupelt.pichuhouse.server.ui

import com.lowdragmc.lowdraglib2.networking.rpc.RPCPacket
import com.lowdragmc.lowdraglib2.networking.rpc.RPCPacketDistributor
import com.lowdragmc.lowdraglib2.syncdata.rpc.RPCSender
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.item.ItemStack
import org.cupelt.pichuhouse.server.db.Database
import org.cupelt.pichuhouse.server.db.tables.PlayerDataTable
import org.cupelt.pichuhouse.server.db.tables.playerData
import org.cupelt.pichuhouse.server.db.thenOnServer
import org.cupelt.pichuhouse.ui.shops.common.CommonShopUI
import org.cupelt.pichuhouse.ui.shops.common.network.CommonShopEntry
import java.text.DecimalFormat
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * 상점 구매/판매 처리.
 *
 * - 아이템 확인·지급·회수는 서버 메인 스레드에서, 잔액 변경은 DB 스레드에서 한다.
 * - 잔액 차감은 [PlayerDataTable.withdraw] 한 문장으로 하므로 동시에 요청이 와도 음수가 되지 않는다.
 * - 플레이어마다 거래 하나가 끝나기 전에는 다음 거래를 받지 않는다 (연타 방지).
 */
object CommonShopTrade {
    private const val MAX_COUNT = 64

    private val priceFormat = DecimalFormat("#,###")
    private val trading: MutableSet<UUID> = ConcurrentHashMap.newKeySet()

    @JvmStatic
    @RPCPacket(CommonShopUI.TRADE_PACKET)
    fun onTrade(sender: RPCSender, entryId: String, buy: Boolean, count: Int) {
        val player = sender.asPlayer() ?: return

        if (!Database.isConnected) return reply(player, "상점을 지금 이용할 수 없어요 (DB 오류)")
        val entry = CommonShopData.findEntry(entryId) ?: return reply(player, "없는 상품이에요")
        val amount = count.coerceIn(1, MAX_COUNT)

        // 거래가 끝나면 finish() 로 잠금을 푼다
        if (!trading.add(player.uuid)) return

        if (buy) buy(player, entry, amount) else sell(player, entry, amount)
    }

    // ---- 구매 ----

    private fun buy(player: ServerPlayer, entry: CommonShopEntry, requested: Int) {
        if (entry.buyPrice <= 0) return finish(player, "구매할 수 없는 상품이에요")

        val amount = minOf(requested, spaceFor(player.inventory, entry.stack))
        if (amount <= 0) return finish(player, "인벤토리 공간이 부족해요")

        val cost = entry.buyPrice * amount
        Database.async { playerData.withdraw(player.uuid, cost) }
            .thenOnServer(player.server, onError = { finish(player, "거래 중 오류가 발생했어요") }) { paid ->
                if (!paid) return@thenOnServer finish(player, "잔액이 부족해요")

                val leftover = give(player, entry.stack, amount)
                val given = amount - leftover
                if (leftover > 0) {
                    // 그 사이 인벤토리가 바뀌어 못 넣은 만큼 환불
                    refund(player, entry.buyPrice * leftover)
                }
                finish(player, "${entry.stack.hoverName.string} ${given}개 구매 (-${priceFormat.format(entry.buyPrice * given)})")
            }
    }

    /** 인벤토리 주 칸(36칸)에 [stack] 을 몇 개 더 넣을 수 있는지 */
    private fun spaceFor(inventory: Inventory, stack: ItemStack): Int {
        val maxStack = stack.maxStackSize
        return inventory.items.sumOf { slot ->
            when {
                slot.isEmpty -> maxStack
                ItemStack.isSameItemSameComponents(slot, stack) -> (maxStack - slot.count).coerceAtLeast(0)
                else -> 0
            }
        }
    }

    /** 최대 스택 단위로 나눠 지급한다. 못 넣은 개수를 돌려준다. */
    private fun give(player: ServerPlayer, stack: ItemStack, amount: Int): Int {
        var remaining = amount
        while (remaining > 0) {
            val chunk = stack.copyWithCount(minOf(remaining, stack.maxStackSize))
            val size = chunk.count
            player.inventory.add(chunk)
            val inserted = size - chunk.count
            remaining -= inserted
            if (inserted < size) break
        }
        player.inventoryMenu.broadcastChanges()
        return remaining
    }

    private fun refund(player: ServerPlayer, amount: Long) {
        Database.async { playerData.deposit(player.uuid, amount) }
    }

    // ---- 판매 ----

    private fun sell(player: ServerPlayer, entry: CommonShopEntry, requested: Int) {
        if (entry.sellPrice <= 0) return finish(player, "판매할 수 없는 상품이에요")

        val owned = countOwned(player.inventory, entry.stack)
        val amount = minOf(requested, owned)
        if (amount <= 0) return finish(player, "판매할 아이템이 없어요")

        // 아이템을 먼저 회수하고, 입금이 실패하면 돌려준다
        take(player, entry.stack, amount)
        val earned = entry.sellPrice * amount

        Database.async { playerData.deposit(player.uuid, earned) }
            .thenOnServer(player.server, onError = {
                give(player, entry.stack, amount)
                finish(player, "거래 중 오류가 발생했어요")
            }) {
                finish(player, "${entry.stack.hoverName.string} ${amount}개 판매 (+${priceFormat.format(earned)})")
            }
    }

    private fun countOwned(inventory: Inventory, stack: ItemStack): Int =
        inventory.items
            .filter { ItemStack.isSameItemSameComponents(it, stack) }
            .sumOf { it.count }

    private fun take(player: ServerPlayer, stack: ItemStack, amount: Int) {
        var remaining = amount
        for (slot in player.inventory.items) {
            if (remaining <= 0) break
            if (!ItemStack.isSameItemSameComponents(slot, stack)) continue
            val removed = minOf(remaining, slot.count)
            slot.shrink(removed)
            remaining -= removed
        }
        player.inventoryMenu.broadcastChanges()
    }

    // ---- 응답 ----

    /** 거래 잠금을 풀고, 결과 메시지와 최신 잔액을 보낸다. */
    private fun finish(player: ServerPlayer, message: String) {
        trading.remove(player.uuid)
        reply(player, message)
        sendBalance(player)
    }

    private fun reply(player: ServerPlayer, message: String) {
        RPCPacketDistributor.rpcToPlayer(player, CommonShopUI.TRADE_RESULT_PACKET, message)
    }

    /** DB 에서 잔액을 읽어 클라이언트로 보낸다. */
    fun sendBalance(player: ServerPlayer) {
        if (!Database.isConnected) return
        Database.async { playerData.getBalance(player.uuid) }
            .thenOnServer(player.server) { balance ->
                RPCPacketDistributor.rpcToPlayer(player, CommonShopUI.UPDATE_BALANCE_PACKET, balance)
            }
    }
}
