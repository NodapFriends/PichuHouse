package org.cupelt.pichuhouse.ui.shops.common.network

import com.mojang.serialization.Codec
import com.mojang.serialization.codecs.RecordCodecBuilder
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.world.item.ItemStack
data class CommonShopEntry(val id: String, val categories: List<ShopCategory>, var buyPrice: Long, val sellPrice: Long, val stack: ItemStack) {
    companion object {
        val CODEC: Codec<CommonShopEntry> = RecordCodecBuilder.create { inst ->
            inst.group(
                Codec.STRING.fieldOf("id").forGetter(CommonShopEntry::id),
                ShopCategory.CODEC.listOf().optionalFieldOf("categories", emptyList())
                    .forGetter(CommonShopEntry::categories),
                Codec.LONG.fieldOf("buy_price").forGetter(CommonShopEntry::buyPrice),
                Codec.LONG.fieldOf("sell_price").forGetter(CommonShopEntry::sellPrice),
                ItemStack.CODEC.fieldOf("item").forGetter(CommonShopEntry::stack)
            ).apply(inst, ::CommonShopEntry)
        }

        val STREAM_CODEC: StreamCodec<RegistryFriendlyByteBuf, CommonShopEntry> = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, CommonShopEntry::id,
            ShopCategory.STREAM_CODEC.apply(ByteBufCodecs.list()), CommonShopEntry::categories,
            ByteBufCodecs.VAR_LONG, CommonShopEntry::buyPrice,
            ByteBufCodecs.VAR_LONG, CommonShopEntry::sellPrice,
            ItemStack.STREAM_CODEC, CommonShopEntry::stack,
            ::CommonShopEntry
        )
    }
}