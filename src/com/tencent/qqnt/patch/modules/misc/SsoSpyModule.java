package com.tencent.qqnt.patch.modules.misc;

import com.tencent.qqnt.patch.IPatchModule;

/**
 * 抓包（调试开关）：把 QQ 发出的请求写到 zzz/sso.log。
 * v13：ToServiceMsg（MSF SSO）；v15 追加 native kernel 的 BDH uploadFile、IKernelProfileService.setHeader / updateProfileData
 * （头像上传 / 设头像走 BDH+httpconn，不经过 ToServiceMsg，实测抓不到）。默认关。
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
        return "记录 SSO / BDH / ProfileService 请求到 zzz/sso.log（调试）";
    }

    @Override
    public boolean defaultEnabled() {
        return false;
    }
}
