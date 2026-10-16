package org.cupelt.pichuhouse.ui

import com.lowdragmc.lowdraglib2.editor.resource.FilePath
import com.lowdragmc.lowdraglib2.editor.resource.UIResource
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI
import com.lowdragmc.lowdraglib2.gui.ui.UI
import com.lowdragmc.lowdraglib2.gui.ui.UIElement
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent
import com.lowdragmc.lowdraglib2.utils.XmlUtils
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import org.cupelt.pichuhouse.PichuhouseClient
import org.cupelt.pichuhouse.ui.utils.find

/**
 * `assets/<namespace>/<path>` 의 *.ui.nbt 또는 *.xml 을 레이아웃으로 사용하는 클라이언트 전용 화면.
 *
 * 하위 클래스는 레이아웃 경로만 넘기고 [onCreate] 에서 로직(이벤트 바인딩, 데이터 채우기)만 작성하면 된다.
 * UI 는 [open] 할 때마다 nbt 에서 새로 생성된다.
 */
abstract class NbtScreenUI(
    path: String,
    namespace: String = PichuhouseClient.MOD_ID,
) {
    val location: ResourceLocation = ResourceLocation.fromNamespaceAndPath(namespace, path)

    var modularUI: ModularUI? = null
        private set

    val ui: UI?
        get() = modularUI?.ui

    /** 현재 이 UI 가 화면에 떠 있는지 */
    val isOpen: Boolean
        get() {
            val screen = Minecraft.getInstance().screen
            return screen is ModularUIScreen && screen.modularUI === modularUI
        }

    companion object {
        /** 화면이 열린 직후 루트 요소에 붙는 클래스. LSS 에서 `.xxx.opened` + `transition` 으로 open 애니메이션을 정의한다. */
        const val OPENED_CLASS = "opened"
    }

    protected abstract fun onCreate(ui: UI)

    protected open fun onOpened() {}

    protected open val title: Component = Component.empty()

    /**
     * UI 가 차지할 수 있는 화면의 최대 비율 (가로·세로 각각). GUI 배율이 커서 이보다 크면 비율을 유지한 채 줄인다.
     * @see FitModularUIScreen
     */
    protected open val maxScreenRatio: Float = 0.95f

    /** 입력/렌더링을 직접 다뤄야 하는 UI 는 [FitModularUIScreen] 하위 클래스를 돌려준다 */
    protected open fun createScreen(modularUI: ModularUI): ModularUIScreen =
        FitModularUIScreen(modularUI, title, maxScreenRatio)

    fun open() = runOnMain {
        val created = ModularUI.of(loadUI(), Minecraft.getInstance().player)
        modularUI = created
        onCreate(created.ui)
        Minecraft.getInstance().setScreen(createScreen(created))
        // setScreen → init 에서 초기 스타일이 계산된 뒤 클래스를 바꿔야 LSS transition(open 애니메이션)이 재생된다
        created.ui.rootElement.addClass(OPENED_CLASS)
        onOpened()
    }

    fun close() = runOnMain {
        if (isOpen) Minecraft.getInstance().setScreen(null)
    }

    protected fun ifOpen(block: (UI) -> Unit) = runOnMain {
        if (isOpen) ui?.let(block)
    }

    protected fun runOnMain(block: () -> Unit) {
        val mc = Minecraft.getInstance()
        if (mc.isSameThread) block() else mc.execute(block)
    }

    private fun loadUI(): UI {
        if (location.path.endsWith(".xml")) {
            val document = XmlUtils.loadXml(location)
            if (document == null) {
                PichuhouseClient.LOGGER.error("UI xml not found or invalid: {}", location)
                return UI.empty()
            }
            return UI.of(document)
        }

        val resource = UIResource.INSTANCE.resourceInstance.getResource(FilePath(location))
        if (resource == null) {
            PichuhouseClient.LOGGER.error("UI resource not found: {}", location)
            return UI.empty()
        }
        return resource.createUI()
    }

    protected inline fun <reified T : UIElement> UI.bind(id: String, block: T.() -> Unit): T? =
        find<T>(id)?.apply(block)

    protected fun UI.onClick(id: String, action: (event: UIEvent) -> Unit) {
        val buttons = selectId(id, Button::class.java).toList()
        if (buttons.isEmpty()) PichuhouseClient.LOGGER.warn("Button '{}' not found in {}", id, location)
        buttons.forEach { element -> element.setOnClick { e -> action(e) } }
    }

    protected fun UI.template(id: String): UITemplate? =
        find<UIElement>(id)?.let { element ->
            element.removeSelf()
            UITemplate(element)
        } ?: run {
            PichuhouseClient.LOGGER.warn("Template '{}' not found in {}", id, location)
            null
        }
}

class UITemplate(private val source: UIElement) {
    fun spawn(id: String? = null, setup: UIElement.() -> Unit = {}): UIElement =
        source.copy().apply {
            if (id != null) setId(id)
            setDisplay(true)
            setup()
        }
}
