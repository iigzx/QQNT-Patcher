package com.tencent.qqnt.patch.modules.purify;

import com.tencent.qqnt.patch.IPatchModule;

/**
 * 隐藏频道广告（移植自 TCQT HideGuildAD）。
 * rule 让 GdtAd.isValid() 恒 false。
 */
public class HideGuildAdModule implements IPatchModule {

    public static final String FEATURE_ID = "hide_guild_ad";

    @Override
    public String getId() {
        return FEATURE_ID;
    }

    @Override
    public String getName() {
        return "隐藏频道广告";
    }

    @Override
    public String getCategory() {
        return CATEGORY_PURIFY;
    }

    @Override
    public String getSubName() {
        return "隐藏频道中的广告（GdtAd.isValid 恒 false）";
    }

    @Override
    public boolean defaultEnabled() {
        return false;
    }
}
