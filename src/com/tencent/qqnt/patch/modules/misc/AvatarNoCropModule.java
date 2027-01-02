package com.tencent.qqnt.patch.modules.misc;

import com.tencent.qqnt.patch.IPatchModule;

/**
 * 头像上传原图（跳过裁剪 + 跳过压缩）。
 * 相册选图 / 拍照后会进 PhotoCropForPortraitActivity → PhotoCropActivity，
 * 默认会强制 1080x1080 裁剪，再经 compress.f.f 重编码成 JPEG。开了这个开关后：
 *   1) PhotoCropActivity.doOnCreate 处把原图直接拷到 TARGET_PATH 走「裁剪完成」后的发送链（ImageNoCropHelper.skipAvatar）
 *   2) compress.f.f 处（头像上传栈）把原图字节原样拷到压缩目标路径，不再重编码（RawUploadHelper.tryKeepOriginal）
 */
public class AvatarNoCropModule implements IPatchModule {

    public static final String FEATURE_ID = "avatar_no_crop";

    @Override
    public String getId() {
        return FEATURE_ID;
    }

    @Override
    public String getName() {
        return "头像上传原图（不裁剪不压缩）";
    }

    @Override
    public String getCategory() {
        return CATEGORY_MISC;
    }

    @Override
    public String getSubName() {
        return "换头像时跳过裁剪界面，并不经客户端 JPEG 重编码，直接上传所选原图";
    }

    @Override
    public boolean defaultEnabled() {
        return false;
    }
}
