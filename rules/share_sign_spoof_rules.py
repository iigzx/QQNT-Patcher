# -*- coding: utf-8 -*-
"""绕过签名验证（移植自 TCQT SignSpoof）

两个注入点：
1. 分享校验  Lcom/tencent/mobileqq/forward/bt;->d(Landroid/content/Context;Ljava/lang/String;)Ljava/lang/String;
   （方法体里 getPackageInfo(pkg, 0x40) → signatures[0] → MD5 → HexUtil → lowercase）
   → INSERT_BEFORE 调 SignSpoofModule.onShareSign(pkg)，返回非 null 就 return-object。
2. 开放平台授权登录签名  Lcom/tencent/open/virtual/h;->g(Ljava/lang/String;)[Ljava/lang/String;
   → INSERT_BEFORE 调 SignSpoofModule.onAuthSign(pkg)，返回非 null 就 return-object。
   （同名方法在 9.2.50 被混淆成 h.g，TCQT 里的类名是 OpenSdkVirtualUtil）
"""

from .parser import dex_has_method

RULE_ID = "share_sign_spoof"
RULE_NAME = "绕过签名验证"
RULE_DESC = "绕过从其他APP分享或授权登录时的签名校验"
RULE_ALIASES = ["share_sign_spoof", "sign_spoof", "签名验证", "绕过签名", "签名伪装", "signspoof"]
RULE_ENABLED = True

SHARE_CLS = "Lcom/tencent/mobileqq/forward/bt;"
SHARE_METHOD = "d(Landroid/content/Context;Ljava/lang/String;)Ljava/lang/String;"

AUTH_CLS = "Lcom/tencent/open/virtual/h;"
AUTH_METHOD = "g(Ljava/lang/String;)[Ljava/lang/String;"


def build_share_sign_spoof_rules(dex_data_dict):
    rules = []

    if dex_has_method(dex_data_dict, SHARE_CLS, SHARE_METHOD):
        rules.append({
            "name": f"绕过签名验证 - 分享校验 ({SHARE_CLS}->d)",
            "target_class": SHARE_CLS,
            "target_method": SHARE_METHOD,
            "type": "INSERT_BEFORE",
            "smali": """
    invoke-static {p1}, Lcom/tencent/qqnt/patch/modules/misc/SignSpoofModule;->onShareSign(Ljava/lang/String;)Ljava/lang/String;
    move-result-object v0
    if-eqz v0, :cond_signspoof_share_pass
    return-object v0
    :cond_signspoof_share_pass
""",
        })

    if dex_has_method(dex_data_dict, AUTH_CLS, AUTH_METHOD):
        rules.append({
            "name": f"绕过签名验证 - 授权登录签名 ({AUTH_CLS}->g)",
            "target_class": AUTH_CLS,
            "target_method": AUTH_METHOD,
            "type": "INSERT_BEFORE",
            "smali": """
    invoke-static {p0}, Lcom/tencent/qqnt/patch/modules/misc/SignSpoofModule;->onAuthSign(Ljava/lang/String;)[Ljava/lang/String;
    move-result-object v0
    if-eqz v0, :cond_signspoof_auth_pass
    return-object v0
    :cond_signspoof_auth_pass
""",
        })

    return rules


def resolve_rules(dex_data_dict, meta=None):
    return build_share_sign_spoof_rules(dex_data_dict)
