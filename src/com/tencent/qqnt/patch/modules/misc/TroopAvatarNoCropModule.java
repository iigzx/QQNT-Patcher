package com.tencent.qqnt.patch.modules.misc;

import com.tencent.qqnt.patch.IPatchModule;

/**
 * 群头像上传原图不裁剪。
 * 群头像选图也走 PhotoCropForPortraitActivity（10:25 实测 enter_from=50 / Business_Origin=103 /
 * 目标 troopphoto/tmp），默认被裁成 640x640；开了这个开关后直接拷原图走「裁剪完成」后链路。
 */
public class TroopAvatarNoCropModule implements IPatchModule {

    public static final String FEATURE_ID = "troop_avatar_no_crop";

    @Override
    public String getId() {
        return FEATURE_ID;
    }

    @Override
    public String getName() {
        return "群头像上传原图不裁剪";
    }

    @Override
    public String getCategory() {
        return CATEGORY_MISC;
    }

    @Override
    public String getSubName() {
        return "更换群头像时跳过裁剪，直接上传原图";
    }

    @Override
    public boolean defaultEnabled() {
        return false;
    }
}
