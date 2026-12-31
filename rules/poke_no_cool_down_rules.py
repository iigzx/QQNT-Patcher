# -*- coding: utf-8 -*-
"""戳一戳无冷却（移植自 TCQT PokeNoCoolDown）
目标：com.tencent.mobileqq.paiyipai.PaiYiPaiHandler.B2(String)Z
     （9.2.50 中该方法体里引用 "pai_yi_pai_user_double_tap_timestamp_"，
       即 canSendReq 冷却判断）→ 直接返回 true
"""

from .parser import locate_class_and_method

RULE_ID = "poke_no_cool_down"
RULE_NAME = "戳一戳无冷却"
RULE_DESC = "移除戳一戳冷却时间限制"
RULE_ALIASES = ["poke", "poke_no_cool_down", "戳一戳", "戳一戳无冷却"]
RULE_ENABLED = True


def build_poke_no_cool_down_rules(dex_data_dict):
    rules = []

    default_cls = "Lcom/tencent/mobileqq/paiyipai/PaiYiPaiHandler;"
    proto = "(Ljava/lang/String;)Z"
    marker = "pai_yi_pai_user_double_tap_timestamp_"

    cls, name, mproto = locate_class_and_method(
        dex_data_dict, default_cls, marker, proto, fallback_scan=False
    )
    if not cls:
        cls, name, mproto = default_cls, "B2", proto

    rules.append({
        "name": f"戳一戳无冷却 ({cls}->{name})",
        "target_class": cls,
        "target_method": f"{name}{mproto}",
        "type": "INSERT_BEFORE",
        "smali": """
    const-string v0, "poke_no_cool_down"
    invoke-static {v0}, Lcom/tencent/qqnt/patch/PatchBridge;->isEnabled(Ljava/lang/String;)Z
    move-result v0
    if-eqz v0, :cond_poke_cd_pass
    const/4 v0, 0x1
    return v0
    :cond_poke_cd_pass
""",
    })

    return rules


def resolve_rules(dex_data_dict, meta=None):
    return build_poke_no_cool_down_rules(dex_data_dict)
