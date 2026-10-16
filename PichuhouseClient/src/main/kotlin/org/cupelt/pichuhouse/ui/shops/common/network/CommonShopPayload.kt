package org.cupelt.pichuhouse.ui.shops.common.network

import com.lowdragmc.lowdraglib2.syncdata.AccessorRegistries
import com.lowdragmc.lowdraglib2.syncdata.accessor.direct.CustomDirectAccessor
import com.mojang.serialization.Codec
import com.mojang.serialization.codecs.RecordCodecBuilder
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec

object CommonShopPayload {
    fun register() {
        AccessorRegistries.registerAccessor(
            CustomDirectAccessor.builder(CommonShopEntryList::class.java)
                .codec(CommonShopEntryList.CODEC)
                .streamCodec(CommonShopEntryList.STREAM_CODEC)
                .build()
        )
    }
}

data class CommonShopEntryList(val payload: List<CommonShopEntry>) {
    companion object {
        val CODEC: Codec<CommonShopEntryList> = RecordCodecBuilder.create { inst ->
            inst.group(
                CommonShopEntry.CODEC.listOf().optionalFieldOf("data", emptyList())
                    .forGetter(CommonShopEntryList::payload)
            ).apply(inst, ::CommonShopEntryList)
        }

        val STREAM_CODEC: StreamCodec<RegistryFriendlyByteBuf, CommonShopEntryList> = StreamCodec.composite(
            CommonShopEntry.STREAM_CODEC.apply(ByteBufCodecs.list()), CommonShopEntryList::payload,
            ::CommonShopEntryList
        )
    }
}