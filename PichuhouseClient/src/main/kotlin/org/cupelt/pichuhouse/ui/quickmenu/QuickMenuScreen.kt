package org.cupelt.pichuhouse.ui.quickmenu

import com.lowdragmc.lowdraglib2.gui.ui.ModularUI
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import org.cupelt.pichuhouse.ui.FitModularUIScreen
import org.cupelt.pichuhouse.ui.utils.UICursor
import org.lwjgl.glfw.GLFW

/**
 * 커서를 숨기고, 매 프레임 마우스 이동량 (GUI 단위) 을 [onMouseDelta] 로 넘기는 화면.
 */
class QuickMenuScreen(
    modularUI: ModularUI,
    title: Component,
    maxScreenRatio: Float,
    private val onMouseDelta: (dx: Float, dy: Float) -> Unit,
    private val onConfirm: () -> Unit,
) : FitModularUIScreen(modularUI, title, maxScreenRatio) {
    private val mouse = UICursor.DeltaTracker()

    override fun init() {
        super.init()
        UICursor.hide()
        mouse.reset()
    }

    override fun render(guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        super.render(guiGraphics, mouseX, mouseY, partialTick)
        val (dx, dy) = mouse.poll()
        onMouseDelta(dx, dy)
    }

    override fun mouseClicked(mouseX: Double, mouseY: Double, button: Int): Boolean {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) onConfirm()
        return true
    }

    override fun removed() {
        super.removed()
        UICursor.show()
    }
}
