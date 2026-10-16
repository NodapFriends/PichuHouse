package org.cupelt.pichuhouse.ui.quickmenu

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI
import com.lowdragmc.lowdraglib2.gui.ui.UI
import com.lowdragmc.lowdraglib2.gui.ui.UIElement
import com.lowdragmc.lowdraglib2.gui.ui.data.Transform2D
import com.lowdragmc.lowdraglib2.gui.ui.style.PropertyRegistry
import com.lowdragmc.lowdraglib2.math.interpolate.Eases
import it.unimi.dsi.fastutil.floats.FloatObjectPair
import org.cupelt.pichuhouse.PichuhouseClient
import org.cupelt.pichuhouse.ui.NbtScreenUI
import org.cupelt.pichuhouse.ui.utils.UIAnimations
import org.cupelt.pichuhouse.ui.utils.UIMath
import org.cupelt.pichuhouse.ui.utils.UISounds
import org.cupelt.pichuhouse.ui.utils.centerX
import org.cupelt.pichuhouse.ui.utils.centerY
import org.cupelt.pichuhouse.ui.utils.find
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 가운데 [ICON_ID] 를 둘러싼 슬롯들이 아이콘에서 튀어나오듯 순서대로 펼쳐지는 퀵 메뉴.
 *
 * 슬롯은 [MENUS_ID] 요소의 직속 자식들이고, 순서는 그 children 순서를 그대로 따른다.
 * 튀어나오는 방향은 열릴 때의 레이아웃에서 계산하므로 에디터에서 슬롯을 옮기거나 늘려도 코드는 고칠 필요가 없다.
 *
 * 커서는 숨겨지고, 마우스는 원 둘레 위의 포인터를 돌리는 데만 쓰인다. 포인터는 중앙에 머무를 수 없으므로
 * 항상 어느 한 슬롯이 선택되어 있고 (처음엔 선택 가능한 첫 슬롯), 좌클릭으로 확정하면 [onSelect] 가 불린다.
 * [DISABLED_CLASS] 가 붙은 슬롯은 보이기는 하지만 포인터가 건너뛴다.
 */
object QuickMenuUI : NbtScreenUI("ui/quick_menu.ui.nbt") {
    private const val ICON_ID = "center_icon"
    /** 이 요소의 직속 자식들만 메뉴 슬롯으로 본다 */
    private const val MENUS_ID = "quick_menus"

    // ---- 열기 ----

    /** 열기 시작부터 마지막 슬롯이 자리를 잡을 때까지 걸리는 시간 (초) */
    private const val OPEN_DURATION = 0.5f

    /** 요소 하나가 나타나는 데 걸리는 시간. 나머지 시간 동안 슬롯들이 순서대로 출발한다 */
    private const val ELEMENT_DURATION = OPEN_DURATION / 2

    private const val START_SCALE = 0.5f
    /** 출발 위치가 아이콘 쪽으로 당겨진 비율 (1 = 아이콘 중심에서 출발) */
    private const val SLOT_PULL = 0.6f

    // ---- 포인터 ----

    /**
     * 포인터가 도는 원의 반지름 (GUI 단위). 마우스를 이만큼 반대로 움직여야 반대쪽으로 넘어간다.
     * 작을수록 민감하다.
     */
    private const val POINTER_RADIUS = 24f
    /** 이웃 슬롯으로 넘어가려면 경계를 이만큼 (라디안) 더 넘어야 한다. 경계에서 선택이 떨리지 않게 한다 */
    private const val HYSTERESIS = 0.12f

    // ---- 선택 연출 ----

    private const val SELECT_DURATION = 0.22f
    private const val SELECT_SCALE = 1.2f
    /** 선택 순간 잠깐 튀어 오르는 크기 (이후 [SELECT_SCALE] 로 가라앉는다) */
    private const val SELECT_OVERSHOOT_SCALE = 1.32f
    /** 선택된 슬롯이 바깥쪽으로 밀려나는 거리 (GUI 단위) */
    private const val SELECT_PUSH = 4f
    private const val DESELECT_DURATION = 0.15f

    /** 가운데 아이콘이 포인터 쪽으로 기우는 거리와 따라가는 빠르기 (클수록 즉각적) */
    private const val ICON_FOLLOW = 3f
    private const val ICON_FOLLOW_SPEED = 18f

    private const val CONFIRM_DURATION = 0.18f
    private const val CONFIRM_SCALE = 1.5f

    /** 선택된 슬롯에 붙는 클래스. nbt 의 LSS 에서 `.selected` 로 배경 등을 바꿀 수 있다 */
    const val SELECTED_CLASS = "selected"
    /** 이 클래스가 붙은 슬롯은 보이기만 하고 선택되지 않는다 */
    const val DISABLED_CLASS = "disabled"

    /** 슬롯 확정 시 호출 (index = [MENUS_ID] 의 children 순서). 메뉴가 닫힌 뒤 불린다 */
    var onSelect: (index: Int, slot: UIElement) -> Unit = { index, _ ->
        PichuhouseClient.LOGGER.info("Quick menu slot {} selected", index)
    }

    private var icon: UIElement? = null
    private var slots: List<UIElement> = emptyList()

    /** 아이콘 중심에서 각 슬롯 방향 (라디안, 화면 좌표계) */
    private var slotAngles: List<Float> = emptyList()

    private var pointerX = 0f
    private var pointerY = 0f
    private var selected = -1
    private var confirming = false

    /** 이 시각 (nanoTime) 이후부터 선택을 받는다. 열리는 애니메이션과 transform 이 겹치지 않도록 */
    private var selectableAt = Long.MAX_VALUE
    private var lastFrameAt = 0L
    private var iconX = 0f
    private var iconY = 0f

    override fun createScreen(modularUI: ModularUI): ModularUIScreen =
        QuickMenuScreen(modularUI, title, maxScreenRatio, ::onMouseDelta, ::confirm)

    override fun onCreate(ui: UI) {
        icon = ui.find<UIElement>(ICON_ID)
        slots = ui.find<UIElement>(MENUS_ID)?.children?.toList().orEmpty()
        if (slots.isEmpty()) PichuhouseClient.LOGGER.warn("Quick menu has no slots: '#{}' not found or empty in {}", MENUS_ID, location)
        slotAngles = emptyList()
        selected = -1
        confirming = false
        selectableAt = Long.MAX_VALUE
        lastFrameAt = 0L
        iconX = 0f
        iconY = 0f

        UIAnimations.hide(listOfNotNull(icon) + slots)
    }

    override fun onOpened() {
        // setScreen 에서 레이아웃이 끝났으므로 여기서는 실제 위치를 읽을 수 있다
        val center = icon ?: ui?.rootElement ?: return

        icon?.let { UIAnimations.popIn(it, Transform2D().scale(START_SCALE), ELEMENT_DURATION) }

        slots.forEachIndexed { i, slot ->
            val dx = (center.centerX - slot.centerX) * SLOT_PULL
            val dy = (center.centerY - slot.centerY) * SLOT_PULL
            UIAnimations.popIn(
                slot,
                from = Transform2D().translate(dx, dy).scale(START_SCALE),
                duration = ELEMENT_DURATION,
                delay = UIAnimations.staggerDelay(i, slots.size, OPEN_DURATION, ELEMENT_DURATION),
            )
        }

        slotAngles = slots.map { atan2(it.centerY - center.centerY, it.centerX - center.centerX) }

        // 포인터는 처음부터 선택 가능한 첫 슬롯을 가리킨다
        val first = slotAngles.indices.firstOrNull { slots[it].isSelectable }?.let { slotAngles[it] } ?: 0f
        pointerX = cos(first) * POINTER_RADIUS
        pointerY = sin(first) * POINTER_RADIUS

        selectableAt = System.nanoTime() + (OPEN_DURATION * 1e9f).toLong()
    }

    private val UIElement.isSelectable: Boolean get() = !hasClass(DISABLED_CLASS)

    // ---- 포인터 / 선택 ----

    /** 매 프레임 호출. 포인터를 원 둘레 위로 굴리고 선택과 아이콘 기울기를 갱신한다 */
    private fun onMouseDelta(dx: Float, dy: Float) {
        val now = System.nanoTime()
        val dt = if (lastFrameAt == 0L) 0f else (now - lastFrameAt) / 1e9f
        lastFrameAt = now

        // 반지름으로 다시 정규화 → 포인터는 중앙에 머무르지 못하고 항상 방향을 가진다
        val nx = pointerX + dx
        val ny = pointerY + dy
        val length = hypot(nx, ny)
        if (length > 1e-3f) {
            pointerX = nx / length * POINTER_RADIUS
            pointerY = ny / length * POINTER_RADIUS
        }

        if (confirming || now < selectableAt || slotAngles.isEmpty()) return

        val index = pickSlot(atan2(pointerY, pointerX))
        if (index != selected) select(index)

        followIcon(dt)
    }

    /**
     * 선택 가능한 슬롯 중 가장 가까운 것. 단, 지금 선택된 슬롯보다 [HYSTERESIS] 이상 가까워야 넘어간다.
     * [DISABLED_CLASS] 는 매 프레임 확인하므로 열려 있는 동안 붙이거나 떼도 바로 반영된다.
     */
    private fun pickSlot(angle: Float): Int {
        val selectable = slotAngles.indices.filter { slots[it].isSelectable }
        val nearest = selectable.minByOrNull { UIMath.angleDistance(angle, slotAngles[it]) } ?: return -1
        if (selected !in selectable) return nearest
        val current = UIMath.angleDistance(angle, slotAngles[selected])
        val candidate = UIMath.angleDistance(angle, slotAngles[nearest])
        return if (candidate + HYSTERESIS < current) nearest else selected
    }

    private fun select(index: Int) {
        slots.getOrNull(selected)?.let {
            it.removeClass(SELECTED_CLASS)
            UIAnimations.transform(it, DESELECT_DURATION, Eases.EXPO_OUT, FloatObjectPair.of(1f, Transform2D()))
        }
        selected = index
        val slot = slots.getOrNull(index) ?: return
        slot.addClass(SELECTED_CLASS)

        // 살짝 지나쳤다가 제자리로 가라앉는 오버슈트
        val angle = slotAngles[index]
        val ox = cos(angle)
        val oy = sin(angle)
        UIAnimations.transform(
            slot, SELECT_DURATION, Eases.QUAD_OUT,
            FloatObjectPair.of(0.4f, Transform2D().translate(ox * SELECT_PUSH * 1.5f, oy * SELECT_PUSH * 1.5f).scale(SELECT_OVERSHOOT_SCALE)),
            FloatObjectPair.of(1f, Transform2D().translate(ox * SELECT_PUSH, oy * SELECT_PUSH).scale(SELECT_SCALE)),
        )
        UISounds.click(pitch = 1.8f)
    }

    /** 아이콘이 포인터 쪽으로 살짝 끌려간다 */
    private fun followIcon(dt: Float) {
        val element = icon ?: return
        iconX = UIMath.damp(iconX, pointerX / POINTER_RADIUS * ICON_FOLLOW, ICON_FOLLOW_SPEED, dt)
        iconY = UIMath.damp(iconY, pointerY / POINTER_RADIUS * ICON_FOLLOW, ICON_FOLLOW_SPEED, dt)
        element.style { it.transform2D(Transform2D().translate(iconX, iconY)) }
    }

    // ---- 확정 ----

    private fun confirm() {
        if (confirming) return
        val slot = slots.getOrNull(selected)?.takeIf { it.isSelectable } ?: return
        val index = selected
        confirming = true
        UISounds.click(pitch = 1.2f)

        // 나머지는 빠르게 접히고, 고른 슬롯만 크게 튀어 오르며 사라진 뒤 닫힌다
        (listOfNotNull(icon) + slots).filter { it !== slot }.forEach {
            UIAnimations.exclusive(it, UIAnimations.TRANSFORM_CHANNEL) {
                duration(CONFIRM_DURATION * 0.8f)
                    .ease(Eases.QUAD_IN)
                    .style(PropertyRegistry.OPACITY, 0f)
                    .style(PropertyRegistry.TRANSFORM_2D, Transform2D().scale(0.8f))
            }
        }
        UIAnimations.exclusive(slot, UIAnimations.TRANSFORM_CHANNEL) {
            duration(CONFIRM_DURATION)
                .ease(Eases.QUAD_OUT)
                .style(PropertyRegistry.OPACITY, FloatObjectPair.of(0.5f, 1f), FloatObjectPair.of(1f, 0f))
                .style(PropertyRegistry.TRANSFORM_2D, Transform2D().scale(CONFIRM_SCALE))
                .onFinished {
                    close()
                    onSelect(index, slot)
                }
        }
    }
}
