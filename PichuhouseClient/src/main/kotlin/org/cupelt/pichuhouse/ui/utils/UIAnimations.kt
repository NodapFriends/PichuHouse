package org.cupelt.pichuhouse.ui.utils

import com.lowdragmc.lowdraglib2.gui.ui.UIElement
import com.lowdragmc.lowdraglib2.gui.ui.data.Transform2D
import com.lowdragmc.lowdraglib2.gui.ui.style.Property
import com.lowdragmc.lowdraglib2.gui.ui.style.PropertyRegistry
import com.lowdragmc.lowdraglib2.gui.ui.style.StyleOrigin
import com.lowdragmc.lowdraglib2.gui.ui.style.StyleSlot
import com.lowdragmc.lowdraglib2.gui.ui.style.animation.StyleAnimation
import com.lowdragmc.lowdraglib2.math.interpolate.Eases
import com.lowdragmc.lowdraglib2.math.interpolate.IEase
import com.lowdragmc.lowdraglib2.syncdata.ISubscription
import it.unimi.dsi.fastutil.floats.FloatObjectPair
import java.util.WeakHashMap

/**
 * LDLib2 [StyleAnimation] 위에 얹은 자주 쓰는 UI 애니메이션 모음.
 *
 * LSS `transition` 은 첫 스타일 계산 때 재생되지 않고 delay 와 ease 를 같이 쓸 수 없으므로,
 * 열릴 때의 등장 연출처럼 순서/타이밍이 중요한 것은 여기 함수들로 코드에서 재생한다.
 */
object UIAnimations {
    /** 요소별·채널별로 진행 중인 [exclusive] 애니메이션. 요소가 버려지면 같이 사라진다 */
    private val running = WeakHashMap<UIElement, MutableMap<String, ISubscription>>()

    /**
     * 레이아웃 계산 전(화면을 띄우기 전)에 호출해 요소를 숨겨 둔다.
     * delay 가 있는 [popIn] 이 시작되기 전까지 제자리에 보이지 않게 하기 위함이다.
     */
    fun hide(elements: Iterable<UIElement>) {
        elements.forEach { it.style { s -> s.opacity(0f) } }
    }

    /**
     * 투명 + [from] 변형 상태에서 제자리로 나타난다. [hide] 와 짝으로 쓴다.
     *
     * 최종 opacity 는 LSS 값(예: `.disabled { opacity: 0.4 }`)을 따르고, 끝나면 [hide] 가 넣은 인라인 opacity 를
     * 걷어내므로 이후 클래스가 바뀌어도 LSS 가 그대로 반영된다.
     */
    fun popIn(
        element: UIElement,
        from: Transform2D,
        duration: Float,
        delay: Float = 0f,
        ease: IEase = Eases.EXPO_OUT,
    ): ISubscription = element.animation()
        .delay(delay)
        .duration(duration)
        .ease(ease)
        .style(PropertyRegistry.OPACITY, FloatObjectPair.of(0f, 0f), FloatObjectPair.of(1f, stylesheetValue(element, PropertyRegistry.OPACITY)))
        .style(PropertyRegistry.TRANSFORM_2D, FloatObjectPair.of(0f, from), FloatObjectPair.of(1f, Transform2D()))
        .onFinished { e ->
            e.styleBag.removeCandidates(PropertyRegistry.OPACITY) { it.origin() == StyleOrigin.INLINE }
            e.style { it.transform2D(Transform2D()) }
        }
        .start()

    /**
     * [count] 개를 순서대로 등장시킬 때 [index] 번째의 delay.
     * 첫 요소는 0초, 마지막 요소는 [totalDuration] 에 끝나도록 ([elementDuration] 만큼 일찍 출발) 균등하게 나눈다.
     */
    fun staggerDelay(index: Int, count: Int, totalDuration: Float, elementDuration: Float): Float =
        if (count > 1) index * (totalDuration - elementDuration) / (count - 1) else 0f

    /**
     * 같은 요소·[channel] 에서 진행 중이던 애니메이션을 끊고 새 애니메이션을 시작한다.
     * 끊긴 지점의 값에서 이어서 움직이므로 연속 입력(호버, 선택 변경 등)에도 튀지 않는다.
     */
    fun exclusive(
        element: UIElement,
        channel: String = DEFAULT_CHANNEL,
        build: StyleAnimation.() -> StyleAnimation,
    ): ISubscription {
        cancel(element, channel)
        val subscription = element.animation().build().start()
        running.getOrPut(element) { HashMap() }[channel] = subscription
        return subscription
    }

    /** [exclusive] 로 시작한 애니메이션을 멈춘다. [channel] 이 null 이면 그 요소의 전부 */
    fun cancel(element: UIElement, channel: String? = null) {
        val channels = running[element] ?: return
        if (channel == null) {
            channels.values.forEach(ISubscription::unsubscribe)
            channels.clear()
        } else {
            channels.remove(channel)?.unsubscribe()
        }
    }

    /** [exclusive] 로 transform 만 [frames] 를 따라 바꾼다 (채널 [TRANSFORM_CHANNEL]) */
    fun transform(
        element: UIElement,
        duration: Float,
        ease: IEase,
        vararg frames: FloatObjectPair<Transform2D>,
    ): ISubscription = exclusive(element, TRANSFORM_CHANNEL) {
        duration(duration).ease(ease).style(PropertyRegistry.TRANSFORM_2D, *frames)
    }

    /** 인라인/애니메이션 값을 빼고 LSS(스타일시트·기본값)만으로 계산한 [property] 값 */
    @Suppress("UNCHECKED_CAST")
    fun <T> stylesheetValue(element: UIElement, property: Property<T>): T =
        element.styleBag.candidates[property].orEmpty()
            .filter { it.origin().priority < StyleOrigin.INLINE.priority }
            .reduceOrNull { best, slot -> if (StyleSlot.compare(best, slot) < 0) slot else best }
            ?.value() as T?
            ?: property.initialValue

    const val DEFAULT_CHANNEL = "default"
    const val TRANSFORM_CHANNEL = "transform"
}
