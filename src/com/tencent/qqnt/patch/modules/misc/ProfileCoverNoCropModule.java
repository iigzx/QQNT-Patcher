package com.tencent.qqnt.patch.modules.misc;

import com.tencent.qqnt.patch.IPatchModule;

/**
 * 资料卡自定义封面上传原图不裁剪。
 * 资料卡「自定义封面」选图后同样进 PhotoCropActivity 裁剪；开了这个开关后跳过裁剪界面，
 * 原图直接走 sendPhoto 的后续流程（回传宿主 Activity）。
 */
public class ProfileCoverNoCropModule implements IPatchModule {

    public static final String FEATURE_ID = "profile_cover_no_crop";

    @Override
    public String getId() {
        return FEATURE_ID;
    }

    @Override
    public String getName() {
        return "资料卡封面上传原图不裁剪";
    }

    @Override
    public String getCategory() {
        return CATEGORY_MISC;
    }

    @Override
    public String getSubName() {
        return "设置资料卡自定义封面时跳过裁剪，直接上传原图";
    }

    @Override
    public boolean defaultEnabled() {
        return false;
    }
}
