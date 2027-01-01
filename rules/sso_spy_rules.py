# -*- coding: utf-8 -*-
"""SSO 抓包（调试）：把 QQ 发出的 OIDB 请求写进 zzz/sso.log

QQ 的头像/挂件接口（OidbSvc.0xdfa_0 等）走 MSF 长链，HTTP 抓包（ProxyPin）看不到。
在 ToServiceMsg 上挂两个记录点，落盘 cmd + payload hex：
  1. com.tencent.qphone.base.remote.ToServiceMsg.setServiceCmd(String)  —— 记 cmd
  2. com.tencent.qphone.base.remote.ToServiceMsg.putWupBuffer([B)        —— 记 payload
开关：sso_spy（默认关）。只写日志、不改行为，helper 内 try/catch 全吞。
"""

RULE_ID = "sso_spy"
RULE_NAME = "SSO 抓包（调试）"
RULE_DESC = "记录 QQ 发出的 OIDB/SSO 请求到 zzz/sso.log（调试）"
RULE_ALIASES = ["sso_spy", "ssospy", "sso抓包", "SSO抓包", "抓OIDB", "oidb抓包"]
RULE_ENABLED = True

MSG_CLS = "Lcom/tencent/qphone/base/remote/ToServiceMsg;"
HELPER = "Lcom/tencent/qqnt/patch/modules/misc/SsoSpyHelper;"


def _has_class(dex_data_dict, cls):
    b = cls.encode()
    for _, dex_bytes in dex_data_dict.items():
        if b in dex_bytes:
            return True
    return False


def build_sso_spy_rules(dex_data_dict):
    rules = []
    if not _has_class(dex_data_dict, MSG_CLS):
        return rules

    rules.append({
        "name": f"SSO 抓包 - 记 cmd ({MSG_CLS}->setServiceCmd)",
        "target_class": MSG_CLS,
        "target_method": "setServiceCmd(Ljava/lang/String;)V",
        "type": "INSERT_BEFORE",
        "smali": """
    const-string v0, "sso_spy"
    invoke-static {v0}, Lcom/tencent/qqnt/patch/PatchBridge;->isEnabled(Ljava/lang/String;)Z
    move-result v0
    if-eqz v0, :cond_sso_spy_cmd
    invoke-static {p0, p1}, Lcom/tencent/qqnt/patch/modules/misc/SsoSpyHelper;->onSetCmd(Ljava/lang/Object;Ljava/lang/String;)V
    :cond_sso_spy_cmd
""",
    })

    rules.append({
        "name": f"SSO 抓包 - 记 payload ({MSG_CLS}->putWupBuffer)",
        "target_class": MSG_CLS,
        "target_method": "putWupBuffer([B)V",
        "type": "INSERT_BEFORE",
        "smali": """
    const-string v0, "sso_spy"
    invoke-static {v0}, Lcom/tencent/qqnt/patch/PatchBridge;->isEnabled(Ljava/lang/String;)Z
    move-result v0
    if-eqz v0, :cond_sso_spy_buf
    invoke-static {p0, p1}, Lcom/tencent/qqnt/patch/modules/misc/SsoSpyHelper;->onPutBuffer(Ljava/lang/Object;[B)V
    :cond_sso_spy_buf
""",
    })

    return rules


def resolve_rules(dex_data_dict, meta=None):
    return build_sso_spy_rules(dex_data_dict)
