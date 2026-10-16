package org.cupelt.pichuhouse.ui.utils

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** UI 연출에 자주 쓰는 계산 */
object UIMath {
    /** 두 각도(라디안) 사이의 최단 거리, 0..π */
    fun angleDistance(a: Float, b: Float): Float =
        abs(atan2(sin(a - b), cos(a - b)))

    /**
     * [current] 를 [target] 쪽으로 [dt] 초만큼 지수 감쇠로 끌어당긴다.
     * 프레임레이트와 무관하게 같은 속도로 따라가며, [speed] 가 클수록 즉각적이다.
     */
    fun damp(current: Float, target: Float, speed: Float, dt: Float): Float =
        current + (target - current) * (1 - exp(-speed * dt))
}
