package com.tencent.qqnt.patch.modules.misc;

import com.tencent.qqnt.patch.IPatchModule;

/**
 * SSO 抓包（调试开关）：把 QQ 通过 MSF 发出的 OIDB/OidbSvc 请求（cmd + hex payload）写到 zzz/sso.log。
 * 用来抓 HTTP 抓不到的请求（QQ 头像接口 OidbSvc.0xdfa_0 等）。默认关。
 */
public class SsoSpyModule implements IPatchModule {

    public static final String FEATURE_ID = "sso_spy";

    @Override
    public String getId() {
        return FEATURE_ID;
    }

    @Override
    public String getName() {
        return "SSO 抓包（调试）";
    }

    @Override
    public String getCategory() {
        return CATEGORY_MISC;
    }

    @Override
    public String getSubName() {
        return "记录 QQ 发出的 OIDB 请求到 zzz/sso.log（调试）";
    }

    @Override
    public boolean defaultEnabled() {
        return false;
    }
}
