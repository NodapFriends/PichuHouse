package org.cupelt.pichuhouse.ui.utils

import com.lowdragmc.lowdraglib2.gui.ui.UI
import com.lowdragmc.lowdraglib2.gui.ui.UIElement
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextElement
import net.minecraft.network.chat.Component
import kotlin.jvm.optionals.getOrNull

inline fun <reified T : UIElement> UIElement.find(id: String): T? =
    selectId(id, T::class.java).findFirst().getOrNull()

inline fun <reified T : UIElement> UI.find(id: String): T? =
    selectId(id, T::class.java).findFirst().getOrNull()

inline fun <reified T : UIElement> UI.require(id: String): T =
    find<T>(id) ?: error("UI element '$id' (${T::class.java.simpleName}) not found")

fun UI.setText(id: String, text: Component) {
    find<TextElement>(id)?.text = text
}

fun UIElement.setText(id: String, text: Component) {
    find<TextElement>(id)?.text = text
}

/** 화면 좌표계에서 요소 중심 (레이아웃 기준, transform 미반영) */
val UIElement.centerX: Float get() = contentX + contentWidth / 2
val UIElement.centerY: Float get() = contentY + contentHeight / 2
