package org.cupelt.pichuhouse.ui.utils

import net.minecraft.client.Minecraft
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundEvents

/** UI 피드백 사운드 */
object UISounds {
    fun play(sound: SoundEvent, pitch: Float = 1f, volume: Float = 0.25f) {
        Minecraft.getInstance().soundManager.play(SimpleSoundInstance.forUI(sound, pitch, volume))
    }

    /** 선택 변경·확정 같은 짧은 클릭음. pitch 를 높일수록 가볍게 들린다 */
    fun click(pitch: Float = 1f, volume: Float = 0.25f) =
        play(SoundEvents.UI_BUTTON_CLICK.value(), pitch, volume)
}
