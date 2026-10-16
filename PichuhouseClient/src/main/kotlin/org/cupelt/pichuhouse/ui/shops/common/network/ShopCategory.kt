package org.cupelt.pichuhouse.ui.shops.common.network

import com.mojang.serialization.Codec
import io.netty.buffer.ByteBuf
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.util.ByIdMap
import net.minecraft.util.StringRepresentable

/**
 * 상점 카테고리.
 *
 * - JSON 에는 소문자 이름(`"mine"`)으로, 네트워크에는 ordinal 로 직렬화된다.
 * - UI 의 카테고리 버튼은 `category_<소문자 이름>_btn` id 와 연결된다 (예: `category_mine_btn`).
 * - [ALL] 은 "전체 보기" 필터 전용이라 상품 데이터의 categories 에는 넣지 않는다.
 */
enum class ShopCategory(val displayName: String) : StringRepresentable {
    ALL("전체"),
    MINE("광물");

    override fun getSerializedName(): String = name.lowercase()

    fun matches(categories: Collection<ShopCategory>): Boolean = this == ALL || this in categories

    companion object {
        val CODEC: Codec<ShopCategory> = StringRepresentable.fromEnum(::values)

        private val BY_ID = ByIdMap.continuous(ShopCategory::ordinal, entries.toTypedArray(), ByIdMap.OutOfBoundsStrategy.ZERO)
        val STREAM_CODEC: StreamCodec<ByteBuf, ShopCategory> = ByteBufCodecs.idMapper(BY_ID, ShopCategory::ordinal)

        /** 소문자 이름(`"mine"`)으로 찾기 */
        fun fromKey(key: String): ShopCategory? = entries.find { it.serializedName == key }
    }
}
