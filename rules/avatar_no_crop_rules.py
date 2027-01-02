# -*- coding: utf-8 -*-
"""头像上传原图（跳过裁剪 + 跳过压缩）

两处注入（同一个开关 avatar_no_crop）：

1) com.tencent.mobileqq.activity.photo.PhotoCropActivity.doOnCreate(Bundle)Z（INSERT_BEFORE）
   头像流程（PhotoCropForPortraitActivity 也走这个 doOnCreate）命中时 →
   ImageNoCropHelper.skipAvatar() 拷原图到 TARGET_PATH 并调 PhotoUtils.sendPhoto 走同一条后续链路。
   未命中 / 失败返回 false → 原生裁剪界面照常弹出。

2) com.tencent.mobileqq.pic.compress.f.f(String,Bitmap,int,String,CompressInfo)Z（INSERT_BEFORE）
   PicTypeNormal / PicTypeLong 写 JPEG 的唯一出口（客户端压缩/缩放那一步）。
   调用栈是头像上传（ProfileCardUtil / NearbyPeoplePhotoUploadProcessor / TroopUploadingThread）时 →
   RawUploadHelper.tryKeepOriginal(dest, bitmap, compressInfo) 把 CompressInfo.D（原图）字节原样拷到 dest
   并返回 true（=「压缩成功」，H 即原图）。非头像流程 / 拿不到原图 / 带 EXIF 旋转 → 返回 false 走原生压缩。
"""

from .parser import dex_has_class, dex_has_method

RULE_ID = "avatar_no_crop"
RULE_NAME = "头像上传原图"
RULE_DESC = "换头像时跳过裁剪界面与客户端 JPEG 重编码，直接上传所选原图"
RULE_ALIASES = ["avatar_no_crop", "avatar_nocrop", "头像原图", "头像不裁剪", "头像上传原图"]
RULE_ENABLED = True

PHOTO_CROP_CLS = "Lcom/tencent/mobileqq/activity/photo/PhotoCropActivity;"
DO_ON_CREATE = "doOnCreate(Landroid/os/Bundle;)Z"
COMPRESS_CLS = "Lcom/tencent/mobileqq/pic/compress/f;"
COMPRESS_METHOD = "f(Ljava/lang/String;Landroid/graphics/Bitmap;ILjava/lang/String;Lcom/tencent/mobileqq/pic/CompressInfo;)Z"


def build_avatar_no_crop_rules(dex_data_dict):
    rules = []
    if not dex_has_class(dex_data_dict, PHOTO_CROP_CLS):
        return rules

    rules.append({
        "name": f"头像上传原图不裁剪 ({PHOTO_CROP_CLS}->doOnCreate)",
        "target_class": PHOTO_CROP_CLS,
        "target_method": DO_ON_CREATE,
        "type": "INSERT_BEFORE",
        "smali": """
    const-string v0, "avatar_no_crop"
    invoke-static {v0}, Lcom/tencent/qqnt/patch/PatchBridge;->isEnabled(Ljava/lang/String;)Z
    move-result v0
    if-eqz v0, :cond_avatar_nocrop_pass
    invoke-static {p0}, Lcom/tencent/qqnt/patch/modules/misc/ImageNoCropHelper;->skipAvatar(Landroid/app/Activity;)Z
    move-result v0
    if-eqz v0, :cond_avatar_nocrop_pass
    const/4 v0, 0x1
    return v0
    :cond_avatar_nocrop_pass
""",
    })

    if dex_has_method(dex_data_dict, COMPRESS_CLS, COMPRESS_METHOD):
        rules.append({
            "name": f"头像上传原图不压缩 ({COMPRESS_CLS}->f)",
            "target_class": COMPRESS_CLS,
            "target_method": COMPRESS_METHOD,
            "type": "INSERT_BEFORE",
            "smali": """
    const-string v0, "avatar_no_crop"
    invoke-static {v0}, Lcom/tencent/qqnt/patch/PatchBridge;->isEnabled(Ljava/lang/String;)Z
    move-result v0
    if-nez v0, :cond_raw_upload_try
    const-string v0, "troop_avatar_no_crop"
    invoke-static {v0}, Lcom/tencent/qqnt/patch/PatchBridge;->isEnabled(Ljava/lang/String;)Z
    move-result v0
    if-nez v0, :cond_raw_upload_try
    const-string v0, "troop_cover_no_crop"
    invoke-static {v0}, Lcom/tencent/qqnt/patch/PatchBridge;->isEnabled(Ljava/lang/String;)Z
    move-result v0
    if-nez v0, :cond_raw_upload_try
    const-string v0, "profile_cover_no_crop"
    invoke-static {v0}, Lcom/tencent/qqnt/patch/PatchBridge;->isEnabled(Ljava/lang/String;)Z
    move-result v0
    if-eqz v0, :cond_raw_upload_pass
    :cond_raw_upload_try
    invoke-static {p0, p1, p4}, Lcom/tencent/qqnt/patch/modules/misc/RawUploadHelper;->tryKeepOriginal(Ljava/lang/String;Landroid/graphics/Bitmap;Ljava/lang/Object;)Z
    move-result v0
    if-eqz v0, :cond_raw_upload_pass
    const/4 v0, 0x1
    return v0
    :cond_raw_upload_pass
""",
        })

    return rules


def resolve_rules(dex_data_dict, meta=None):
    return build_avatar_no_crop_rules(dex_data_dict)
