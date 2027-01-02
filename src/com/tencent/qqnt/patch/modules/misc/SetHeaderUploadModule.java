package com.tencent.qqnt.patch.modules.misc;

import com.tencent.qqnt.patch.IPatchModule;

/**
 * 头像 setHeader 直传原图（实验，默认关）。
 * 打开后，换头像时（BDH uploadFile cmd=90）额外走一次 IKernelProfileService.setHeader(原图)，
 * 看能否用无损 PNG（带 alpha）覆盖客户端重编码出的 jpg。日志写 zzz/setheader.log。
 */
public class SetHeaderUploadModule implements IPatchModule {

    public static final String FEATURE_ID = "set_header_upload";

    @Override
    public String getId() {
        return FEATURE_ID;
    }

    @Override
    public String getName() {
        return "头像 setHeader 直传原图（实验）";
    }

    @Override
    public String getCategory() {
        return CATEGORY_ADVANCED;
    }

    @Override
    public String getSubName() {
        return "换头像时额外调 setHeader(zzz/set_header_src.png) 传无损原图，日志 zzz/setheader.log";
    }

    @Override
    public boolean defaultEnabled() {
        return false;
    }
}
