package org.cupelt.pichuhouse.ui.utils

import com.lowdragmc.lowdraglib2.gui.ui.UI
import com.lowdragmc.lowdraglib2.gui.ui.UIElement
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement
import com.lowdragmc.lowdraglib2.gui.ui.style.IValueInterpolator
import com.lowdragmc.lowdraglib2.math.interpolate.Eases
import com.lowdragmc.lowdraglib2.math.interpolate.IEase
import com.lowdragmc.lowdraglib2.syncdata.ISubscription
import com.lowdragmc.lowdraglib2.utils.animation.Animation
import com.lowdragmc.lowdraglib2.utils.animation.AnimationRuntime
import com.lowdragmc.lowdraglib2.utils.animation.IFrameValueHandler
import com.lowdragmc.lowdraglib2.utils.animation.KFExecutor
import com.lowdragmc.lowdraglib2.utils.animation.KeyFrameAnimation
import com.lowdragmc.lowdraglib2.utils.animation.KeyFrames
import net.minecraft.network.chat.Component
import java.util.WeakHashMap
import kotlin.math.roundToLong

private class RollState(var shown: Long, var subscription: ISubscription? = null)

/** 요소별로 지금 화면에 보이는 숫자. UI 가 새로 만들어지면 요소도 새것이라 자연히 초기화된다. */
private val rollStates = WeakHashMap<TextElement, RollState>()

private val LONG_INTERPOLATOR = IValueInterpolator<Long> { from, to, t -> from + ((to - from) * t.toDouble()).roundToLong() }

/** id 로 찾은 텍스트 요소의 숫자를 [rollTo] 로 바꾼다 */
fun UI.rollText(id: String, value: Long, format: (Long) -> Component) {
    find<TextElement>(id)?.rollTo(value, format)
}

fun UIElement.rollText(id: String, value: Long, format: (Long) -> Component) {
    find<TextElement>(id)?.rollTo(value, format)
}

/**
 * 숫자를 현재 보이는 값에서 [value] 까지 돌아가듯 바꾼다.
 *
 * 처음 값을 넣는 요소(화면이 막 열렸을 때 등)는 애니메이션 없이 바로 표시하고,
 * 롤링 도중 다시 호출되면 그 순간 보이던 값에서 이어서 새 값으로 간다.
 */
fun TextElement.rollTo(
    value: Long,
    format: (Long) -> Component,
    duration: Float = 0.25f,
    ease: IEase = Eases.CUBIC_OUT,
) {
    val state = rollStates[this]
    val engine = modularUI?.animationEngine
    if (state == null || engine == null) {
        rollStates[this] = RollState(value)
        text = format(value)
        return
    }

    state.subscription?.unsubscribe()
    state.subscription = null
    if (state.shown == value) {
        text = format(value)
        return
    }

    val element = this
    val executor = KFExecutor(KeyFrames.of(LONG_INTERPOLATOR, state.shown, value), object : IFrameValueHandler<Long> {
        override fun accept(runtime: AnimationRuntime, v: Long) {
            state.shown = v
            element.text = format(v)
        }

        override fun onFinished(runtime: AnimationRuntime) {
            state.shown = value
            state.subscription = null
            element.text = format(value)
        }

        override fun owner(): Any = element
    })
    state.subscription = engine.play(KeyFrameAnimation.of(Animation(duration, 0f, ease), executor))
}
