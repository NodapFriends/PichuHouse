package org.cupelt.pichuhouse.ui.shops.common

import com.lowdragmc.lowdraglib2.gui.texture.ItemStackTexture
import com.lowdragmc.lowdraglib2.gui.ui.UI
import com.lowdragmc.lowdraglib2.gui.ui.UIElement
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label
import com.lowdragmc.lowdraglib2.gui.ui.elements.Scene
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents
import com.lowdragmc.lowdraglib2.networking.rpc.RPCPacket
import com.lowdragmc.lowdraglib2.networking.rpc.RPCPacketDistributor
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import org.cupelt.pichuhouse.ui.utils.ItemShowcaseScene
import org.cupelt.pichuhouse.ui.NbtScreenUI
import org.cupelt.pichuhouse.ui.UITemplate
import org.cupelt.pichuhouse.ui.utils.find
import org.cupelt.pichuhouse.ui.utils.rollText
import org.cupelt.pichuhouse.ui.utils.setText
import org.cupelt.pichuhouse.ui.shops.common.network.CommonShopEntry
import org.cupelt.pichuhouse.ui.shops.common.network.CommonShopEntryList
import org.cupelt.pichuhouse.ui.shops.common.network.ShopCategory
import java.text.DecimalFormat


object CommonShopUI : NbtScreenUI("ui/common_shop.ui.nbt") {
    const val OPEN_UI_PACKET = "open_ui_common_shop"
    const val REQUEST_SHOP_ENTRY_PACKET = "request_common_shop_entry"
    const val UPDATE_SHOP_ENTRY_PACKET = "update_common_shop_entry"

    /** 클라 → 서버: (entryId: String, buy: Boolean, count: Int) */
    const val TRADE_PACKET = "common_shop_trade"
    /** 서버 → 클라: (balance: Long) */
    const val UPDATE_BALANCE_PACKET = "common_shop_balance"
    /** 서버 → 클라: (message: String) */
    const val TRADE_RESULT_PACKET = "common_shop_trade_result"

    private const val CATEGORY_ACTIVE_CLASS = "side_panel_button_active"
    private const val ITEM_SELECTED_CLASS = "selected"

    /** `category_<key>_btn` — key 는 ShopCategory 의 소문자 이름 */
    private val CATEGORY_BUTTON_ID = Regex("""^category_(\w+)_btn$""")

    private val priceFormat = DecimalFormat("#,###")

    private var sidePanel: UIElement? = null

    var category: ShopCategory = ShopCategory.ALL
        set(value) {
            field = value
            ifOpen {
                updateCategoryButtons()
                renderEntries(it)
            }
        }

    private var entries: List<CommonShopEntry> = emptyList()
    private var itemTemplate: UITemplate? = null

    private const val STACK_SIZE = 64

    private var selected: CommonShopEntry? = null

    var balance: Long = 0
        set(value) {
            field = value
            ifOpen {
                it.rollText("current_balance", value, ::formatPrice)
                renderDetails(it)
            }
        }

    /** 상세 패널 위쪽 아이템 전시장 (UI 가 새로 만들어질 때마다 교체) */
    private var showcase: ItemShowcaseScene? = null

    override fun onCreate(ui: UI) {
        itemTemplate = ui.template("_item")
        ui.bind<UIElement>("title_icon") { style { it.background(ItemStackTexture(ItemStack(Items.APPLE))) } }
        ui.rollText("current_balance", balance, ::formatPrice)
        ui.onClick("exit_button") { close() }
        showcase = ui.find<Scene>("item_scene")?.let(::ItemShowcaseScene)

        bindCategoryButtons(ui)
        renderEntries(ui)
        renderDetails(ui)
    }

    override fun onOpened() {
        RPCPacketDistributor.rpcToServer(REQUEST_SHOP_ENTRY_PACKET)
    }

    private fun bindCategoryButtons(ui: UI) {
        val panel = ui.find<UIElement>("side_panel") ?: return
        sidePanel = panel

        panel.selectRegex(CATEGORY_BUTTON_ID.pattern, Button::class.java).forEach { button ->
            val key = CATEGORY_BUTTON_ID.find(button.id)?.groupValues?.get(1) ?: return@forEach
            val target = ShopCategory.fromKey(key) ?: return@forEach
            button.setOnClick { category = target }
        }
        updateCategoryButtons()
    }

    private fun updateCategoryButtons() {
        val activeId = "category_${category.serializedName}_btn"
        sidePanel?.selectRegex(CATEGORY_BUTTON_ID.pattern)?.forEach {
            if (it.id == activeId) it.addClass(CATEGORY_ACTIVE_CLASS)
            else it.removeClass(CATEGORY_ACTIVE_CLASS)
        }
    }

    private fun itemButtonId(entry: CommonShopEntry) = "item_${entry.id}_btn"

    private fun renderEntries(ui: UI) {
        val view = ui.find<ScrollerView>("view") ?: return
        val template = itemTemplate ?: return

        view.clearAllScrollViewChildren()
        view.verticalScroller.normalizedValue = 0f

        val visible = entries.filter { category.matches(it.categories) }
        for (entry in visible) {
            view.addScrollViewChild(template.spawn(itemButtonId(entry)) { bindEntry(entry) })
        }

        val isEmpty = visible.isEmpty()
        view.setDisplay(!isEmpty)
        ui.find<UIElement>("view_empty")?.setDisplay(isEmpty)
    }

    private fun UIElement.bindEntry(entry: CommonShopEntry) {
        find<UIElement>("item_icon")?.style { it.background(ItemStackTexture(entry.stack)) }
        find<Label>("item_display")?.text = entry.stack.hoverName
        find<TextElement>("buy_price")?.text = Component.literal(priceFormat.format(entry.buyPrice))
        find<TextElement>("sell_price")?.text = Component.literal(priceFormat.format(entry.sellPrice))

        if (entry.id == selected?.id) addClass(ITEM_SELECTED_CLASS)
        // 카드 안의 아이콘/글자 위로 들어와도 잡히도록 capture 단계에서 받는다
        addEventListener(UIEvents.MOUSE_ENTER, { select(entry) }, true)

        // 좌클릭 = 판매, 우클릭 = 구매, Shift = 64개 (Button.onClick 은 좌클릭만 받으므로 직접 처리)
        addEventListener(UIEvents.MOUSE_DOWN, { e ->
            val buy = when (e.button) {
                0 -> false
                1 -> true
                else -> return@addEventListener
            }
            val count = if (Screen.hasShiftDown()) STACK_SIZE else 1
            RPCPacketDistributor.rpcToServer(TRADE_PACKET, entry.id, buy, count)
        }, true)
    }

    // ---- 선택 / 상세 ----

    private fun select(entry: CommonShopEntry?) {
        if (entry?.id == selected?.id) return
        selected = entry
        ifOpen {
            updateItemSelection(it)
            renderDetails(it)
        }
    }

    private fun updateItemSelection(ui: UI) {
        val view = ui.find<ScrollerView>("view") ?: return
        val selectedId = selected?.let(::itemButtonId)
        for (child in view.viewContainer.children) {
            if (child.id == selectedId) child.addClass(ITEM_SELECTED_CLASS)
            else child.removeClass(ITEM_SELECTED_CLASS)
        }
    }

    private fun renderDetails(ui: UI) {
        val entry = selected

        val details = ui.find<UIElement>("details");
        details?.setDisplay(entry != null)

        ui.find<UIElement>("details_empty")?.setDisplay(entry == null)
        if (entry == null) return
        showcase?.show(entry.stack)

        ui.setText("display_name", entry.stack.hoverName)
        ui.setText("categories", Component.literal(entry.categories.joinToString(", ") { it.displayName }))

        ui.find<UIElement>("buy_details")?.bindPriceRow(entry.buyPrice)
        ui.find<UIElement>("sell_details")?.bindPriceRow(entry.sellPrice)

        val owned = ownedCount(entry)
        ui.rollText("current_amount", owned.toLong(), ::formatCount)
        ui.rollText("if_sell_all", owned * entry.sellPrice, ::formatPrice)

        val canBuy = if (entry.buyPrice > 0) balance / entry.buyPrice else 0L
        ui.rollText("can_buy", canBuy, ::formatCount)
    }

    private fun UIElement.bindPriceRow(unitPrice: Long) {
        rollText("price", unitPrice, ::formatPrice)
        rollText("price_64", unitPrice * STACK_SIZE, ::formatPrice)
    }

    /** 플레이어 인벤토리에서 이 상품과 같은 아이템(컴포넌트 포함)의 개수 */
    private fun ownedCount(entry: CommonShopEntry): Int {
        val inventory = Minecraft.getInstance().player?.inventory ?: return 0
        return (0 until inventory.containerSize)
            .map(inventory::getItem)
            .filter { ItemStack.isSameItemSameComponents(it, entry.stack) }
            .sumOf { it.count }
    }

    private fun formatPrice(value: Long): Component = Component.literal(priceFormat.format(value))

    private fun formatCount(value: Long): Component = Component.literal("${priceFormat.format(value)}개")

    // ---- 네트워크 ----

    @JvmStatic
    @RPCPacket(OPEN_UI_PACKET)
    fun onOpen() = open()

    @JvmStatic
    @RPCPacket(UPDATE_SHOP_ENTRY_PACKET)
    fun onUpdateEntry(payload: CommonShopEntryList) = runOnMain {
        entries = payload.payload
        // 갱신된 목록 기준으로 선택 항목을 다시 맞춘다 (사라졌으면 선택 해제)
        selected = selected?.let { old -> entries.find { it.id == old.id } }
        ui?.let {
            renderEntries(it)
            renderDetails(it)
        }
    }

    @JvmStatic
    @RPCPacket(UPDATE_BALANCE_PACKET)
    fun onUpdateBalance(value: Long) = runOnMain {
        balance = value
    }

    @JvmStatic
    @RPCPacket(TRADE_RESULT_PACKET)
    fun onTradeResult(message: String) = runOnMain {
        Minecraft.getInstance().player?.displayClientMessage(Component.literal(message), false)
    }
}
