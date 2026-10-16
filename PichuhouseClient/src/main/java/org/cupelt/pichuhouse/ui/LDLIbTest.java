package org.cupelt.pichuhouse.ui;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.plugin.ILDLibPlugin;
import com.lowdragmc.lowdraglib2.plugin.LDLibPlugin;
import org.cupelt.pichuhouse.ui.shops.common.network.CommonShopPayload;

// @LDLibPlugin
public class LDLIbTest implements ILDLibPlugin {

    @Override
    public void onLoad() {
        CommonShopPayload.INSTANCE.register();
    }
}
