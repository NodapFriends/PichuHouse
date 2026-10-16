package org.cupelt.pichuhouse.ui.utils

import net.minecraft.client.Minecraft
import org.lwjgl.glfw.GLFW

/**
 * 화면이 떠 있는 동안 커서를 숨기고 마우스 이동량만 쓰고 싶을 때 (원형 메뉴, 드래그 회전 등).
 *
 * 숨기는 동안 커서는 창 밖으로 나가지 않으므로 어느 방향으로든 계속 움직일 수 있다.
 * Screen 의 `init()` 에서 [hide], `removed()` 에서 [show] 를 부른다.
 * (setScreen 은 init 전에 releaseMouse 를 하므로 init 에서 숨겨야 하고, 화면이 닫혀 게임으로 돌아가면 grabMouse 가 알아서 처리한다)
 */
object UICursor {
    fun hide() = setMode(GLFW.GLFW_CURSOR_DISABLED)

    fun show() = setMode(GLFW.GLFW_CURSOR_NORMAL)

    private fun setMode(mode: Int) {
        GLFW.glfwSetInputMode(Minecraft.getInstance().window.window, GLFW.GLFW_CURSOR, mode)
    }

    /** 직전 [poll] (또는 [reset]) 이후 마우스가 움직인 양을 GUI 단위로 돌려준다 */
    class DeltaTracker {
        private var lastX = 0.0
        private var lastY = 0.0

        fun reset() {
            val mouse = Minecraft.getInstance().mouseHandler
            lastX = mouse.xpos()
            lastY = mouse.ypos()
        }

        /** (dx, dy) */
        fun poll(): Pair<Float, Float> {
            val mc = Minecraft.getInstance()
            val scale = mc.window.guiScale
            val x = mc.mouseHandler.xpos()
            val y = mc.mouseHandler.ypos()
            val delta = ((x - lastX) / scale).toFloat() to ((y - lastY) / scale).toFloat()
            lastX = x
            lastY = y
            return delta
        }
    }
}
