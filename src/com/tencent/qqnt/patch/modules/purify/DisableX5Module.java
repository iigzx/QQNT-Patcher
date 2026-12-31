package com.tencent.qqnt.patch.modules.purify;

import com.tencent.qqnt.patch.IPatchModule;

/**
 * 禁用 X5 内核（移植自 TCQT DisableX5）。
 * rule 让 QbSdk.getIsSysWebViewForcedByOuter() 恒 true（强制系统 WebView）。
 */
public class DisableX5Module implements IPatchModule {

    public static final String FEATURE_ID = "disable_x5";

    @Override
    public String getId() {
        return FEATURE_ID;
    }

    @Override
    public String getName() {
        return "禁用X5内核";
    }

    @Override
    public String getCategory() {
        return CATEGORY_PURIFY;
    }

    @Override
    public String getSubName() {
        return "强制 QQ 内置浏览器使用系统 WebView";
    }

    @Override
    public boolean defaultEnabled() {
        return false;
    }
}
