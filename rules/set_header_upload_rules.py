# -*- coding: utf-8 -*-
"""setHeader 直传原图（实验开关，默认关）

目的：验证「绕过 BDH 上传（jpg 重编码）→ 直接调 IKernelProfileService.setHeader(原图路径)」
能否把无损 PNG（带 alpha）当头像传上去。

挂钩点：IKernelBdhUploadService$CppProxy.uploadFile(BdhUploadReq, IKernelBdhUploadCompleteCallback)J
  INSERT_BEFORE → 只对 cmd=90（头像）记一条；另开线程用反射走
  AppRuntime → IKernelService.getWrapperSession() → IQQNTProfileService.setHeader(源图, cb)

开关：set_header_upload（默认关）。源图：zzz/set_header_src.txt（第一行绝对路径）或 zzz/set_header_src.png。
"""

from .parser import dex_has_class

RULE_ID = "set_header_upload"
RULE_NAME = "头像 setHeader 直传原图（实验）"
RULE_DESC = "换头像时额外调用 IKernelProfileService.setHeader(原图) 传无损 PNG（实验）"
RULE_ALIASES = ["set_header_upload", "setheader", "setHeader直传", "头像直传原图"]
RULE_ENABLED = True

BDH_CLS = "Lcom/tencent/qqnt/kernel/nativeinterface/IKernelBdhUploadService$CppProxy;"
BDH_METHOD = ("uploadFile(Lcom/tencent/qqnt/kernel/nativeinterface/BdhUploadReq;"
              "Lcom/tencent/qqnt/kernel/nativeinterface/IKernelBdhUploadCompleteCallback;)J")


def build_set_header_upload_rules(dex_data_dict):
    rules = []
    if not dex_has_class(dex_data_dict, BDH_CLS):
        return rules

    rules.append({
        "name": f"setHeader 直传原图实验 ({BDH_CLS})",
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
