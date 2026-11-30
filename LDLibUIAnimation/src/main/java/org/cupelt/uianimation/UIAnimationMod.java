package org.cupelt.uianimation;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

/**
 * Standalone mod entry. All of the real wiring happens through LDLib2's annotation scan:
 * {@link UIAnimationPlugin} (an {@code @LDLibPlugin}) and the {@code @LDLRegister}ed
 * {@link org.cupelt.uianimation.runtime.UIAnimator} element.
 */
@Mod(UIAnimationMod.MOD_ID)
public final class UIAnimationMod {
    public static final String MOD_ID = "ldlib_ui_animation";
    public static final Logger LOGGER = LogUtils.getLogger();

    public UIAnimationMod() {
        LOGGER.info("[{}] UI Animation Control loaded", MOD_ID);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
