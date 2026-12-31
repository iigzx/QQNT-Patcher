# -*- coding: utf-8 -*-
"""显示精准禁言时间（移植自 TCQT ShowPreciseBanTime）
目标：com.tencent.qqnt.troop.impl.TroopGagUtils.remainingTimeToStringCountDown(J)String
     → 换成 "X天X时X分X秒" 精确格式
"""

from .parser import locate_class_and_method

RULE_ID = "show_precise_ban_time"
RULE_NAME = "显示精准禁言时间"
RULE_DESC = "禁言时输入框显示精确剩余时间（X天X时X分X秒）"
RULE_ALIASES = ["show_precise_ban_time", "禁言时间", "精准禁言", "禁言倒计时"]
RULE_ENABLED = True


def build_show_precise_ban_time_rules(dex_data_dict):
    rules = []

    default_cls = "Lcom/tencent/qqnt/troop/impl/TroopGagUtils;"
    proto = "(J)Ljava/lang/String;"
    marker = "remainingTimeToStringCountDown"

    cls, name, mproto = locate_class_and_method(
        dex_data_dict, default_cls, marker, proto, fallback_scan=False
    )
    if not cls:
        cls, name, mproto = default_cls, "remainingTimeToStringCountDown", proto

    rules.append({
        "name": f"显示精准禁言时间 ({cls}->{name})",
        "target_class": cls,
        "target_method": f"{name}{mproto}",
        "type": "INSERT_BEFORE",
        "smali": """
    const-string v0, "show_precise_ban_time"
    invoke-static {v0}, Lcom/tencent/qqnt/patch/PatchBridge;->isEnabled(Ljava/lang/String;)Z
    move-result v0
    if-eqz v0, :cond_precise_ban_pass
    invoke-static {p1, p2}, Lcom/tencent/qqnt/patch/modules/chat/ShowPreciseBanTimeModule;->format(J)Ljava/lang/String;
    move-result-object v0
    return-object v0
    :cond_precise_ban_pass
""",
    })

    return rules


def resolve_rules(dex_data_dict, meta=None):
    return build_show_precise_ban_time_rules(dex_data_dict)
