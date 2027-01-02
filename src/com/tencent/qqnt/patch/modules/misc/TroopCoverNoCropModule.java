package com.tencent.qqnt.patch.modules.misc;

import com.tencent.qqnt.patch.IPatchModule;

/**
 * 群封面上传原图不裁剪。
 * 群封面选图也走 PhotoCropForPortraitActivity（10:25 实测 enter_from=50 / Business_Origin=102 /
 * 目标 troopphoto/tmp），默认被裁成 640x640；开了这个开关后直接拷原图走「裁剪完成」后链路。
 */
public class TroopCoverNoCropModule implements IPatchModule {

    public static final String FEATURE_ID = "troop_cover_no_crop";

    @Override
    public String getId() {
        return FEATURE_ID;
    }

    @Override
    public String getName() {
        return "群封面上传原图不裁剪";
    }

    @Override
    public String getCategory() {
        return CATEGORY_MISC;
    }

    @Override
    public String getSubName() {
        return "设置群封面时跳过裁剪，直接上传原图";
    }

    @Override
    public boolean defaultEnabled() {
        return false;
    }
}
