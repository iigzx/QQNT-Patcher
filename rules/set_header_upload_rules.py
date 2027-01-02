# -*- coding: utf-8 -*-
"""固定原图直传（默认关）—— 头像 / 群头像 / 群封面 / 资料卡封面 四条上传换成 zzz 下的固定原图

挂钩点：IKernelBdhUploadService$CppProxy.uploadFile(BdhUploadReq, IKernelBdhUploadCompleteCallback)J
  INSERT_BEFORE → SetHeaderUploadHelper.onBdhUpload(req)，按 commandId 分派：
    · 90   （个人头像）→ 另开线程反射走 AppRuntime → IKernelService.getWrapperSession()
             → IQQNTSession.getProfileService() → IKernelProfileService.setHeader(源图, cb)
             （绕开 BDH 的 jpg 重编码，保留 alpha；2027-01-02 实测 onResult 0 成功）
    · 3000 （群头像 / 群封面）→ kernel 没有群头像 setter（IKernelGroupService 无 set/upload 头像），
             改成把 BdhUploadReq.filePath 换成源图；用 bizInfo 里的 sub_cmd 区分（1=群头像，0=群封面）
             群封面固定图要 ≥1080x610（实测 804x804 被服务端拒、1080x1080 成功；clip_info 不是门槛）→ 尺寸偏小记一条日志提示
    · 21   （资料卡封面 .profilecard/IMG*.jpg）→ 同法换 filePath

开关：set_header_upload（默认关）。源图路径可在模块配置里改，留空用 zzz/ 下默认名：
set_header.png / set_group_avatar.png / set_group_cover.png / set_profile_cover.png。
"""

from .parser import dex_has_class

RULE_ID = "set_header_upload"
RULE_NAME = "固定原图直传（setHeader）"
RULE_DESC = "换头像/群头像/群封面/资料卡封面时改用 zzz 下的固定原图上传（头像走 setHeader，其余换 filePath）"
RULE_ALIASES = ["set_header_upload", "setheader", "setHeader直传", "头像直传原图", "固定原图直传"]
RULE_ENABLED = True

BDH_CLS = "Lcom/tencent/qqnt/kernel/nativeinterface/IKernelBdhUploadService$CppProxy;"
BDH_METHOD = ("uploadFile(Lcom/tencent/qqnt/kernel/nativeinterface/BdhUploadReq;"
              "Lcom/tencent/qqnt/kernel/nativeinterface/IKernelBdhUploadCompleteCallback;)J")


def build_set_header_upload_rules(dex_data_dict):
    rules = []
    if not dex_has_class(dex_data_dict, BDH_CLS):
        return rules

    rules.append({
        "name": f"头像原图直传 setHeader ({BDH_CLS})",
        "target_class": BDH_CLS,
        "target_method": BDH_METHOD,
        "type": "INSERT_BEFORE",
        "smali": """
    const-string v0, "set_header_upload"
    invoke-static {v0}, Lcom/tencent/qqnt/patch/PatchBridge;->isEnabled(Ljava/lang/String;)Z
    move-result v0
    if-eqz v0, :cond_set_header_pass
    invoke-static {p1}, Lcom/tencent/qqnt/patch/modules/misc/SetHeaderUploadHelper;->onBdhUpload(Ljava/lang/Object;)V
    :cond_set_header_pass
""",
    })
    return rules


def resolve_rules(dex_data_dict, meta=None):
    return build_set_header_upload_rules(dex_data_dict)
