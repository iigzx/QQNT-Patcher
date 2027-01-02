package com.tencent.qqnt.patch.modules.misc;

import com.tencent.qqnt.patch.IPatchModule;

/**
 * 头像原图直传（默认关）。
 * 打开后，换头像时（BDH uploadFile cmd=90）额外走一次 IKernelProfileService.setHeader(zzz/set_header.png)，
 * 用无损 PNG（可带 alpha）覆盖客户端重编码出的 jpg；日志写 zzz/setheader.log。
 * 实测：1080x1080 PNG 493KB 通过（onResult 0），5846x5846 5.49MB 报 1004022。
 */
public class SetHeaderUploadModule implements IPatchModule {

    public static final String FEATURE_ID = "set_header_upload";

    @Override
    public String getId() {
        return FEATURE_ID;
    }

    @Override
    public String getName() {
        return "头像原图直传（setHeader）";
    }

    @Override
    public String getCategory() {
        return CATEGORY_ADVANCED;
    }

    @Override
    public String getSubName() {
        return "换头像时用 zzz/set_header.png 无损原图直传（带 alpha），日志 zzz/setheader.log";
    }

    @Override
    public boolean defaultEnabled() {
        return false;
    }
}
