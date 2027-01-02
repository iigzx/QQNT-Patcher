# -*- coding: utf-8 -*-
"""SSO 抓包（调试）：把 QQ 发出的 OIDB 请求写进 zzz/sso.log

QQ 的头像/挂件接口（OidbSvc.0xdfa_0 等）走 MSF 长链，HTTP 抓包（ProxyPin）看不到。
在 ToServiceMsg 上挂两个记录点，落盘 cmd + payload hex：
  1. com.tencent.qphone.base.remote.ToServiceMsg.setServiceCmd(String)  —— 记 cmd
  2. com.tencent.qphone.base.remote.ToServiceMsg.putWupBuffer([B)        —— 记 payload
开关：sso_spy（默认关）。只写日志、不改行为，helper 内 try/catch 全吞。
v15 补：头像 / 头像设置不走 ToServiceMsg ⇒ 再加 BDH uploadFile、IKernelProfileService.setHeader / updateProfileData 三个挂钩点。
群头像/群封面上传响应：再加 troop/helper/a.d(FileMsg, GroupFace$UploadRsp, …) 之前，记 err_code / err_msg。
"""

from .parser import dex_has_class

RULE_ID = "sso_spy"
RULE_NAME = "SSO 抓包（调试）"
RULE_DESC = "记录 QQ 发出的 OIDB/SSO 请求到 zzz/sso.log（调试）"
RULE_ALIASES = ["sso_spy", "ssospy", "sso抓包", "SSO抓包", "抓OIDB", "oidb抓包"]
RULE_ENABLED = True

MSG_CLS = "Lcom/tencent/qphone/base/remote/ToServiceMsg;"
HELPER = "Lcom/tencent/qqnt/patch/modules/misc/SsoSpyHelper;"


def build_sso_spy_rules(dex_data_dict):
    rules = []
    if not dex_has_class(dex_data_dict, MSG_CLS):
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

    # ---- v15：头像上传走 native kernel BDH（不走 ToServiceMsg），补三个挂钩点 ----
    bdh = "Lcom/tencent/qqnt/kernel/nativeinterface/IKernelBdhUploadService$CppProxy;"
    if dex_has_class(dex_data_dict, bdh):
        rules.append({
            "name": f"SSO 抓包 - BDH uploadFile ({bdh})",
            "target_class": bdh,
            "target_method": "uploadFile(Lcom/tencent/qqnt/kernel/nativeinterface/BdhUploadReq;Lcom/tencent/qqnt/kernel/nativeinterface/IKernelBdhUploadCompleteCallback;)J",
            "type": "INSERT_BEFORE",
            "smali": """
    const-string v0, "sso_spy"
    invoke-static {v0}, Lcom/tencent/qqnt/patch/PatchBridge;->isEnabled(Ljava/lang/String;)Z
    move-result v0
    if-eqz v0, :cond_sso_spy_bdh
    invoke-static {p1}, Lcom/tencent/qqnt/patch/modules/misc/SsoSpyHelper;->onBdhUpload(Ljava/lang/Object;)V
    :cond_sso_spy_bdh
""",
        })

    prof = "Lcom/tencent/qqnt/kernel/nativeinterface/IKernelProfileService$CppProxy;"
    if dex_has_class(dex_data_dict, prof):
        rules.append({
            "name": f"SSO 抓包 - setHeader ({prof})",
            "target_class": prof,
            "target_method": "setHeader(Ljava/lang/String;Lcom/tencent/qqnt/kernel/nativeinterface/IOperateCallback;)V",
            "type": "INSERT_BEFORE",
            "smali": """
    const-string v0, "sso_spy"
    invoke-static {v0}, Lcom/tencent/qqnt/patch/PatchBridge;->isEnabled(Ljava/lang/String;)Z
    move-result v0
    if-eqz v0, :cond_sso_spy_hdr
    invoke-static {p1}, Lcom/tencent/qqnt/patch/modules/misc/SsoSpyHelper;->onSetHeader(Ljava/lang/Object;)V
    :cond_sso_spy_hdr
""",
        })
        rules.append({
            "name": f"SSO 抓包 - updateProfileData ({prof})",
            "target_class": prof,
            "target_method": "updateProfileData(Ljava/lang/String;[BLcom/tencent/qqnt/kernel/nativeinterface/IOperateCallback;)V",
            "type": "INSERT_BEFORE",
            "smali": """
    const-string v0, "sso_spy"
    invoke-static {v0}, Lcom/tencent/qqnt/patch/PatchBridge;->isEnabled(Ljava/lang/String;)Z
    move-result v0
    if-eqz v0, :cond_sso_spy_upd
    invoke-static {p1, p2}, Lcom/tencent/qqnt/patch/modules/misc/SsoSpyHelper;->onUpdateProfileData(Ljava/lang/Object;Ljava/lang/Object;)V
    :cond_sso_spy_upd
""",
        })

    # 群头像 / 群封面上传响应（GroupFace.UploadRsp）：记 err_code / err_msg，确认固定图替换后到底报什么错
    troop_helper = "Lcom/tencent/mobileqq/troop/helper/a;"
    if dex_has_class(dex_data_dict, troop_helper):
        rules.append({
            "name": f"SSO 抓包 - 群头像/封面上传响应 ({troop_helper}->d)",
            "target_class": troop_helper,
            "target_method": "d(Lcom/tencent/mobileqq/transfile/FileMsg;Ltencent/trpc/qqgroup/GroupFace$UploadRsp;Lcom/tencent/mobileqq/troop/avatar/TroopUploadingThread$b;)V",
            "type": "INSERT_BEFORE",
            "smali": """
    const-string v0, "sso_spy"
    invoke-static {v0}, Lcom/tencent/qqnt/patch/PatchBridge;->isEnabled(Ljava/lang/String;)Z
    move-result v0
    if-eqz v0, :cond_sso_spy_troop_rsp
    invoke-static {p1, p2}, Lcom/tencent/qqnt/patch/modules/misc/SsoSpyHelper;->onTroopUploadRsp(Ljava/lang/Object;Ljava/lang/Object;)V
    :cond_sso_spy_troop_rsp
""",
        })

    return rules


def resolve_rules(dex_data_dict, meta=None):
    return build_sso_spy_rules(dex_data_dict)
