package org.cupelt.pichuhouse.ui

import org.cupelt.pichuhouse.ui.shops.common.network.CommonShopPayload


object LDLibManager {
    fun init() {
        CommonShopPayload.register()
    }
}