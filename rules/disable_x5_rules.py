# -*- coding: utf-8 -*-
"""禁用 X5 内核（移植自 TCQT DisableX5）
目标：com.tencent.smtt.sdk.QbSdk.getIsSysWebViewForcedByOuter()Z → 恒 true
     （强制 QQ 内置浏览器走系统 WebView）
"""

RULE_ID = "disable_x5"
RULE_NAME = "禁用X5内核"
RULE_DESC = "强制 QQ 内置浏览器使用系统 WebView"
RULE_ALIASES = ["disable_x5", "x5", "禁用X5", "禁用X5内核"]
RULE_ENABLED = True


def build_disable_x5_rules(dex_data_dict):
    rules = []
    target_cls = "Lcom/tencent/smtt/sdk/QbSdk;"
    target_method = "getIsSysWebViewForcedByOuter()Z"
    present = False
    for _, dex_bytes in dex_data_dict.items():
        if target_cls.encode() in dex_bytes:
            present = True
            break
    if not present:
        return rules

    rules.append({
        "name": f"禁用X5内核 ({target_cls}->getIsSysWebViewForcedByOuter)",
        "target_class": target_cls,
        "target_method": target_method,
        "type": "INSERT_BEFORE",
        "smali": """
    const-string v0, "disable_x5"
    invoke-static {v0}, Lcom/tencent/qqnt/patch/PatchBridge;->isEnabled(Ljava/lang/String;)Z
    move-result v0
    if-eqz v0, :cond_x5_pass
    const/4 v0, 0x1
    return v0
    :cond_x5_pass
""",
    })
    return rules


def resolve_rules(dex_data_dict, meta=None):
    return build_disable_x5_rules(dex_data_dict)
