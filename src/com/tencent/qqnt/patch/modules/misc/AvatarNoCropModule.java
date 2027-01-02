package com.tencent.qqnt.patch.modules.misc;

import com.tencent.qqnt.patch.IPatchModule;

/**
 * 头像上传原图不裁剪。
 * 相册选图 / 拍照后会进 PhotoCropForPortraitActivity → PhotoCropActivity，
 * 默认会强制 1080x1080 裁剪并压缩。开了这个开关后：直接把原图拷到 TARGET_PATH
 * 并走“裁剪完成”后的同一条发送链路（PhotoUtils.sendPhoto），跳过裁剪界面。
 */
public class AvatarNoCropModule implements IPatchModule {

    public static final String FEATURE_ID = "avatar_no_crop";

    @Override
    public String getId() {
        return FEATURE_ID;
    }

    @Override
    public String getName() {
        return "头像上传原图不裁剪";
    }

    @Override
    public String getCategory() {
        return CATEGORY_MISC;
    }

    @Override
    public String getSubName() {
        return "更换头像时跳过裁剪，直接上传原图";
    }

    @Override
    public boolean defaultEnabled() {
        return false;
    }
}
