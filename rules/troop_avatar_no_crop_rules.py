# -*- coding: utf-8 -*-
"""群头像上传原图不裁剪（跳过裁剪界面）

注入点：com.tencent.mobileqq.activity.photo.PhotoCropActivity.doOnCreate(Bundle)Z（INSERT_BEFORE）
  → 群头像流程命中时（10:25 实测：enter_from=50 + Business_Origin=103 + 目标在 troopphoto/ 下），
    ImageNoCropHelper.skipTroopAvatar() 拷原图到 TARGET_PATH 并调 PhotoUtils.sendPhoto 走同一条后续链路。
  未命中 / 失败返回 false → 原生裁剪界面照常弹出。
"""

from .parser import dex_has_class

RULE_ID = "troop_avatar_no_crop"
RULE_NAME = "群头像上传原图不裁剪"
RULE_DESC = "更换群头像时跳过裁剪流程，直接上传原图"
RULE_ALIASES = ["troop_avatar_no_crop", "group_avatar_no_crop", "群头像原图", "群头像不裁剪"]
RULE_ENABLED = True

PHOTO_CROP_CLS = "Lcom/tencent/mobileqq/activity/photo/PhotoCropActivity;"
DO_ON_CREATE = "doOnCreate(Landroid/os/Bundle;)Z"


def build_troop_avatar_no_crop_rules(dex_data_dict):
    rules = []
    if not dex_has_class(dex_data_dict, PHOTO_CROP_CLS):
        return rules

    rules.append({
        "name": f"群头像上传原图不裁剪 ({PHOTO_CROP_CLS}->doOnCreate)",
        "target_class": PHOTO_CROP_CLS,
        "target_method": DO_ON_CREATE,
        "type": "INSERT_BEFORE",
        "smali": """
    const-string v0, "troop_avatar_no_crop"
    invoke-static {v0}, Lcom/tencent/qqnt/patch/PatchBridge;->isEnabled(Ljava/lang/String;)Z
    move-result v0
    if-eqz v0, :cond_troop_avatar_nocrop_pass
    invoke-static {p0}, Lcom/tencent/qqnt/patch/modules/misc/ImageNoCropHelper;->skipTroopAvatar(Landroid/app/Activity;)Z
    move-result v0
    if-eqz v0, :cond_troop_avatar_nocrop_pass
    const/4 v0, 0x1
    return v0
    :cond_troop_avatar_nocrop_pass
""",
    })
    return rules


def resolve_rules(dex_data_dict, meta=None):
    return build_troop_avatar_no_crop_rules(dex_data_dict)
