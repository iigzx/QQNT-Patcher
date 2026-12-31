# -*- coding: utf-8 -*-
"""资料卡自定义封面上传原图不裁剪（跳过裁剪界面）

注入点：com.tencent.mobileqq.activity.photo.PhotoCropActivity.doOnCreate(Bundle)Z（INSERT_BEFORE）
  → 封面流程（CustomCoverFragment → PhotoListCustomizationProfileCustomCover → PhotoCropActivity）命中时，
    ImageNoCropHelper.skipProfileCover() 拷原图到 TARGET_PATH 并调 PhotoUtils.sendPhoto 走同一条后续链路。
  未命中 / 失败返回 false → 原生裁剪界面照常弹出。
"""

RULE_ID = "profile_cover_no_crop"
RULE_NAME = "资料卡封面上传原图不裁剪"
RULE_DESC = "设置资料卡自定义封面时跳过裁剪流程，直接上传原图"
RULE_ALIASES = ["profile_cover_no_crop", "cover_no_crop", "封面原图", "封面不裁剪", "资料卡封面"]
RULE_ENABLED = True

PHOTO_CROP_CLS = "Lcom/tencent/mobileqq/activity/photo/PhotoCropActivity;"
DO_ON_CREATE = "doOnCreate(Landroid/os/Bundle;)Z"


def _has(dex_data_dict, cls):
    b = cls.encode()
    for _, dex_bytes in dex_data_dict.items():
        if b in dex_bytes:
            return True
    return False


def build_profile_cover_no_crop_rules(dex_data_dict):
    rules = []
    if not _has(dex_data_dict, PHOTO_CROP_CLS):
        return rules

    rules.append({
        "name": f"资料卡封面原图不裁剪 ({PHOTO_CROP_CLS}->doOnCreate)",
        "target_class": PHOTO_CROP_CLS,
        "target_method": DO_ON_CREATE,
        "type": "INSERT_BEFORE",
        "smali": """
    const-string v0, "profile_cover_no_crop"
    invoke-static {v0}, Lcom/tencent/qqnt/patch/PatchBridge;->isEnabled(Ljava/lang/String;)Z
    move-result v0
    if-eqz v0, :cond_cover_nocrop_pass
    invoke-static {p0}, Lcom/tencent/qqnt/patch/modules/misc/ImageNoCropHelper;->skipProfileCover(Landroid/app/Activity;)Z
    move-result v0
    if-eqz v0, :cond_cover_nocrop_pass
    const/4 v0, 0x1
    return v0
    :cond_cover_nocrop_pass
""",
    })
    return rules


def resolve_rules(dex_data_dict, meta=None):
    return build_profile_cover_no_crop_rules(dex_data_dict)
