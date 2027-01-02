# -*- coding: utf-8 -*-
"""隐藏频道广告（移植自 TCQT HideGuildAD）
目标：com.tencent.gdtad.aditem.GdtAd.isValid()Z → 恒 false
"""

from .parser import FastDexParser

RULE_ID = "hide_guild_ad"
RULE_NAME = "隐藏频道广告"
RULE_DESC = "隐藏频道中的广告（GdtAd.isValid 恒 false）"
RULE_ALIASES = ["hide_guild_ad", "guild_ad", "频道广告", "隐藏频道广告"]
RULE_ENABLED = True


def build_hide_guild_ad_rules(dex_data_dict):
    rules = []
    target_cls = "Lcom/tencent/gdtad/aditem/GdtAd;"
    target_method = "isValid()Z"
    present = False
    for _, dex_bytes in dex_data_dict.items():
        if target_cls.encode() in dex_bytes:
            present = True
            break
    if not present:
        return rules

    rules.append({
        "name": f"隐藏频道广告 ({target_cls}->isValid)",
        "target_class": target_cls,
        "target_method": target_method,
        "type": "INSERT_BEFORE",
        "smali": """
    const-string v0, "hide_guild_ad"
    invoke-static {v0}, Lcom/tencent/qqnt/patch/PatchBridge;->isEnabled(Ljava/lang/String;)Z
    move-result v0
    if-eqz v0, :cond_guild_ad_pass
    const/4 v0, 0x0
    return v0
    :cond_guild_ad_pass
""",
    })
    return rules


def resolve_rules(dex_data_dict, meta=None):
    return build_hide_guild_ad_rules(dex_data_dict)
