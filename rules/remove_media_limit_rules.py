# -*- coding: utf-8 -*-
"""移除媒体选择数量限制（移植自 TCQT RemoveMediaLimit）
4 个注入点：
1. com.tencent.qqnt.qbasealbum.select.viewmodel.SelectedMediaViewModel.I1()Z  → 恒 true（还能再选）
2. com.tencent.mobileqq.wink.picker.core.viewmodel.WinkSelectedMediaViewModel.L1()Z → 恒 true（空间相册）
3. com.tencent.mobileqq.wink.picker.qzone.viewmodel.QZoneSelectedMediaViewModel.getCurSelectedSize()I → 恒 1
4. common.config.service.QzoneConfig.getConfig(String,String,int)I → PublishMood/MoodPhotoMaxNum=114514
"""

RULE_ID = "remove_media_limit"
RULE_NAME = "移除媒体选择数量限制"
RULE_DESC = "移除聊天相册 20 张 / 空间相册 50 张的选择上限"
RULE_ALIASES = ["remove_media_limit", "media_limit", "相册上限", "媒体数量限制", "选图上限"]
RULE_ENABLED = True


def _has(dex_data_dict, cls):
    b = cls.encode()
    for _, dex_bytes in dex_data_dict.items():
        if b in dex_bytes:
            return True
    return False


def build_remove_media_limit_rules(dex_data_dict):
    rules = []

    cls = "Lcom/tencent/qqnt/qbasealbum/select/viewmodel/SelectedMediaViewModel;"
    if _has(dex_data_dict, cls):
        rules.append({
            "name": f"移除媒体选择限制 - 相册可选判断 ({cls}->I1)",
            "target_class": cls,
            "target_method": "I1()Z",
            "type": "INSERT_BEFORE",
            "smali": """
    const-string v0, "remove_media_limit"
    invoke-static {v0}, Lcom/tencent/qqnt/patch/PatchBridge;->isEnabled(Ljava/lang/String;)Z
    move-result v0
    if-eqz v0, :cond_media_limit_a_pass
    const/4 v0, 0x1
    return v0
    :cond_media_limit_a_pass
""",
        })

    cls = "Lcom/tencent/mobileqq/wink/picker/core/viewmodel/WinkSelectedMediaViewModel;"
    if _has(dex_data_dict, cls):
        rules.append({
            "name": f"移除媒体选择限制 - 空间相册可选判断 ({cls}->L1)",
            "target_class": cls,
            "target_method": "L1()Z",
            "type": "INSERT_BEFORE",
            "smali": """
    const-string v0, "remove_media_limit"
    invoke-static {v0}, Lcom/tencent/qqnt/patch/PatchBridge;->isEnabled(Ljava/lang/String;)Z
    move-result v0
    if-eqz v0, :cond_media_limit_b_pass
    const/4 v0, 0x1
    return v0
    :cond_media_limit_b_pass
""",
        })

    cls = "Lcom/tencent/mobileqq/wink/picker/qzone/viewmodel/QZoneSelectedMediaViewModel;"
    if _has(dex_data_dict, cls):
        rules.append({
            "name": f"移除媒体选择限制 - 空间已选数量 ({cls}->getCurSelectedSize)",
            "target_class": cls,
            "target_method": "getCurSelectedSize()I",
            "type": "INSERT_BEFORE",
            "smali": """
    const-string v0, "remove_media_limit"
    invoke-static {v0}, Lcom/tencent/qqnt/patch/PatchBridge;->isEnabled(Ljava/lang/String;)Z
    move-result v0
    if-eqz v0, :cond_media_limit_c_pass
    const/4 v0, 0x1
    return v0
    :cond_media_limit_c_pass
""",
        })

    cls = "Lcommon/config/service/QzoneConfig;"
    if _has(dex_data_dict, cls):
        rules.append({
            "name": f"移除媒体选择限制 - 空间上传配置上界 ({cls}->getConfig)",
            "target_class": cls,
            "target_method": "getConfig(Ljava/lang/String;Ljava/lang/String;I)I",
            "type": "INSERT_BEFORE",
            "smali": """
    invoke-static {p1, p2}, Lcom/tencent/qqnt/patch/modules/chat/RemoveMediaLimitModule;->onQzoneConfig(Ljava/lang/String;Ljava/lang/String;)I
    move-result v0
    if-ltz v0, :cond_media_limit_d_pass
    return v0
    :cond_media_limit_d_pass
""",
        })

    return rules


def resolve_rules(dex_data_dict, meta=None):
    return build_remove_media_limit_rules(dex_data_dict)
