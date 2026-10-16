package org.cupelt.pichuhouse.ui.utils

import com.lowdragmc.lowdraglib2.gui.ui.elements.Scene
import com.mojang.blaze3d.platform.Lighting
import com.mojang.blaze3d.systems.RenderSystem
import com.lowdragmc.lowdraglib2.utils.data.BlockInfo
import com.lowdragmc.lowdraglib2.utils.virtuallevel.TrackedDummyWorld
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.EmptyBlockGetter
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.state.BlockState
import org.joml.Vector3f
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * [Scene] 안에 받침대를 세우고, 그 위에 아이템을 띄워 빙글빙글 돌려 보여주는 전시장.
 *
 * ```kotlin
 * val showcase = ItemShowcaseScene(ui.require<Scene>("item_scene"))
 * showcase.show(entry.stack)
 * ```
 *
 * UI 를 새로 만들 때마다(= Scene 이 새로 생길 때마다) 새로 생성해야 한다.
 */
class ItemShowcaseScene(
    private val scene: Scene,
    /** 받침대 블록 (아래 → 위 순서로 쌓임) */
    pedestal: List<BlockState> = DEFAULT_PEDESTAL,
    /** 카메라 좌우 각도 */
    yaw: Float = 90f, // -135f
    /** 카메라 위아래 각도 */
    pitch: Float = 0f,
    /** 카메라 거리 (작을수록 가까움) */
    zoom: Float = 1f,
) {
    private val level = TrackedDummyWorld()
    private val pedestalBlocks = pedestal.indices.map { BlockPos(0, it, 0) }

    /** 아이템이 떠 있을 높이 (받침대 윗면 바로 위) */
    private val itemY = pedestalTop(pedestal) + 0.1

    private var display: ItemEntity? = null

    init {
        pedestal.forEachIndexed { i, state -> level.addBlock(pedestalBlocks[i], BlockInfo.fromBlockState(state)) }

        scene.createScene(level)
        scene.setRenderedCore(pedestalBlocks, null, false)

        // 전시용이므로 블록 선택/하이라이트/아이템 조회는 끔. 드래그 회전과 확대는 유지
        scene.isRenderFacing = false
        scene.isRenderSelect = false
        scene.isIntractable = false
        scene.isAllowXEILookup = false

        scene.setCenter(Vector3f(0.5f, itemY.toFloat(), 0.5f))
        scene.setZoom(zoom)
        scene.setCameraYawAndPitch(yaw, pitch)

        // 회전하면서 면이 빛을 등져 어두워지지 않도록, 매 프레임 카메라 방향에서 빛을 비춘다
        scene.setBeforeWorldRender(::lightFromCamera)
        // 이후 GUI 아이템 렌더링에 영향이 남지 않도록 기본 조명으로 복구
        scene.setAfterWorldRender { Lighting.setupFor3DItems() }
    }

    /**
     * 엔티티 셰이더의 두 방향광을 모두 "카메라 쪽" 으로 맞춘다.
     * 카메라를 향한 면은 항상 최대 밝기가 되고, 드래그로 시점을 돌려도 따라간다.
     * (카메라 위치 계산은 LDLib2 WorldSceneRenderer.setCameraLookAt 과 같은 식)
     */
    private fun lightFromCamera(scene: Scene) {
        val yaw = Math.toRadians(scene.rotationYaw.toDouble())
        val pitch = Math.toRadians(scene.rotationPitch.toDouble())
        val toCamera = Vector3f(cos(yaw).toFloat(), tan(pitch).toFloat(), sin(yaw).toFloat()).normalize()
        RenderSystem.setShaderLights(toCamera, toCamera)
    }

    /** 전시할 아이템을 바꾼다. 빈 스택이면 받침대만 보인다. */
    fun show(stack: ItemStack) {
        clear()
        if (stack.isEmpty) {
            return
        }

        // 5 인자 생성자는 위(0.2)·옆(±0.1)으로 랜덤하게 튀는 속도를 주므로, 시작 속도 0 짜리 생성자를 쓴다
        display = ItemEntity(level, 0.5, itemY, 0.5, stack.copyWithCount(1), 0.0, 0.0, 0.0).also {
            // 자연 디스폰(기본 6000틱 = 5분) 방지.
            // setUnlimitedLifetime() 은 age 를 고정시켜 회전/둥실거림까지 멈추므로 lifespan 을 늘리는 방식을 쓴다
            it.lifespan = Int.MAX_VALUE
            level.addEntity(it)
        }
    }

    fun clear() {
        display?.let { level.removeEntity(it.id, Entity.RemovalReason.DISCARDED) }
        display = null
    }

    companion object {
        /** 기본 받침대: 석영 기둥 위에 분홍 카펫 */
        val DEFAULT_PEDESTAL: List<BlockState> = listOf(
            Blocks.BARRIER.defaultBlockState(),
            //Blocks.PINK_CARPET.defaultBlockState(),
        )

        /** 받침대 맨 윗면의 y 좌표 (카펫·반 블록처럼 낮은 블록도 고려) */
        private fun pedestalTop(pedestal: List<BlockState>): Double {
            if (pedestal.isEmpty()) return 0.0
            val top = pedestal.last()
            val shape = top.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)
            val topHeight = if (shape.isEmpty) 0.0 else shape.max(Direction.Axis.Y)
            return pedestal.size - 1 + topHeight
        }
    }
}
