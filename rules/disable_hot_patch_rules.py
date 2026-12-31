# -*- coding: utf-8 -*-
"""禁用热补丁加载（移植自 TCQT DisableHotPatch）
目标：com.tencent.tinker.loader.TinkerLoader.tryLoad(TinkerApplication)Intent
     → 返回一个「打补丁失败」的 Intent（intent_return_code=-3），跳过 Tinker 热补丁加载
     （不删已有补丁文件）
"""

RULE_ID = "disable_hot_patch"
RULE_NAME = "禁用热补丁加载"
RULE_DESC = "跳过 Tinker 热补丁加载（不删已有补丁文件）"
RULE_ALIASES = ["disable_hot_patch", "hot_patch", "热补丁", "禁用热补丁"]
RULE_ENABLED = True


def build_disable_hot_patch_rules(dex_data_dict):
    rules = []
    cls = "Lcom/tencent/tinker/loader/TinkerLoader;"
    present = False
    for _, dex_bytes in dex_data_dict.items():
        if cls.encode() in dex_bytes:
            present = True
            break
    if not present:
        return rules

    rules.append({
        "name": f"禁用热补丁加载 ({cls}->tryLoad)",
        "target_class": cls,
        "target_method": "tryLoad(Lcom/tencent/tinker/loader/app/TinkerApplication;)Landroid/content/Intent;",
        "type": "INSERT_BEFORE",
        "smali": """
    const-string v0, "disable_hot_patch"
    invoke-static {v0}, Lcom/tencent/qqnt/patch/PatchBridge;->isEnabled(Ljava/lang/String;)Z
    move-result v0
    if-eqz v0, :cond_hot_patch_pass
    invoke-static {}, Lcom/tencent/qqnt/patch/modules/misc/DisableHotPatchModule;->buildSkipIntent()Landroid/content/Intent;
    move-result-object v0
    return-object v0
    :cond_hot_patch_pass
""",
    })
    return rules


def resolve_rules(dex_data_dict, meta=None):
    return build_disable_hot_patch_rules(dex_data_dict)
