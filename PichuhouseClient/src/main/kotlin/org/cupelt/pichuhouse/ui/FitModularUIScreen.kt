package org.cupelt.pichuhouse.ui

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component

/**
 * UI 가 화면보다 크면 비율을 유지한 채 줄여서 잘리지 않게 하는 [ModularUIScreen].
 *
 * GUI 배율에 따라 커지고 작아지는 건 그대로 두고, 화면의 [maxScreenRatio] (가로·세로 각각) 를 넘을 때만 줄인다.
 * LDLib 은 매 프레임 pose 의 역행렬로 마우스 위치와 스시어를 계산하므로, pose 만 scale 하면 호버·클릭도 같이 맞는다.
 * (루트 요소의 transform 은 LSS open 애니메이션이 쓰므로 건드리지 않는다)
 */
open class FitModularUIScreen(
    modularUI: ModularUI,
    title: Component,
    private val maxScreenRatio: Float,
) : ModularUIScreen(modularUI, title) {

    /** 지금 적용되는 축소 배율 (1 = 원래 크기) */
    fun fitScale(): Float {
        val uiWidth = modularUI.width
        val uiHeight = modularUI.height
        if (uiWidth <= 0f || uiHeight <= 0f) return 1f
        return minOf(1f, width * maxScreenRatio / uiWidth, height * maxScreenRatio / uiHeight)
    }

    override fun render(guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        val scale = fitScale()
        if (scale >= 1f) {
            super.render(guiGraphics, mouseX, mouseY, partialTick)
            return
        }

        // UI 중심을 기준으로 줄인다
        val centerX = modularUI.leftPos + modularUI.width / 2
        val centerY = modularUI.topPos + modularUI.height / 2
        val pose = guiGraphics.pose()
        pose.pushPose()
        pose.translate(centerX, centerY, 0f)
        pose.scale(scale, scale, 1f)
        pose.translate(-centerX, -centerY, 0f)
        super.render(guiGraphics, mouseX, mouseY, partialTick)
        pose.popPose()
    }
}
