package org.cupelt.pichuhouse.ui.quickmenu

import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.KeyMapping
import net.minecraft.client.Minecraft
import net.neoforged.neoforge.client.event.ClientTickEvent
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent
import net.neoforged.neoforge.client.settings.KeyConflictContext
import net.neoforged.neoforge.client.settings.KeyModifier
import org.lwjgl.glfw.GLFW
import thedarkcolour.kotlinforforge.neoforge.forge.FORGE_BUS
import thedarkcolour.kotlinforforge.neoforge.forge.MOD_BUS

/** 퀵 메뉴를 여는 단축키 (기본 Shift + F, 조작 설정에서 변경 가능) */
object QuickMenuKeys {
    private const val CATEGORY = "key.categories.pichuhouse_client"

    val OPEN = KeyMapping(
        "key.pichuhouse_client.quick_menu",
        KeyConflictContext.IN_GAME,
        KeyModifier.SHIFT,
        InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_F,
        CATEGORY,
    )

    fun init() {
        MOD_BUS.addListener<RegisterKeyMappingsEvent> { it.register(OPEN) }
        FORGE_BUS.addListener<ClientTickEvent.Post> { onClientTick() }
    }

    private fun onClientTick() {
        while (OPEN.consumeClick()) {
            if (Minecraft.getInstance().screen == null) QuickMenuUI.open()
        }
    }
}
