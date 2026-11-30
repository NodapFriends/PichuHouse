package org.cupelt.uianimation;

import com.lowdragmc.lowdraglib2.plugin.ILDLibPlugin;
import com.lowdragmc.lowdraglib2.plugin.LDLibPlugin;

/**
 * LDLib2 plugin hook. LDLib2 instantiates every {@code @LDLibPlugin} class during its common setup.
 *
 * <p>The {@code ui-animator} element registers itself through {@code @LDLRegister}, so this only
 * announces that the plugin was picked up — handy when checking the log of a modpack.
 */
@LDLibPlugin
public class UIAnimationPlugin implements ILDLibPlugin {
    @Override
    public void onLoad() {
        UIAnimationMod.LOGGER.info("[{}] LDLib2 plugin loaded: ui-animator element + Animation window", UIAnimationMod.MOD_ID);
    }
}
