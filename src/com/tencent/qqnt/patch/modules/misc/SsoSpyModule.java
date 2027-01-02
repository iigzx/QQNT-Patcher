package com.tencent.qqnt.patch.modules.misc;

import com.tencent.qqnt.patch.IPatchModule;

/**
 * 抓包（调试开关）：把 QQ 发出的 SSO / BDH / ProfileService 请求写到 zzz/sso.log。
 *
 * 四个挂钩点（见 rules/sso_spy_rules.py）：
 *   ToServiceMsg.setServiceCmd / putWupBuffer  —— MSF 长链上的 OIDB 命令
 *   IKernelBdhUploadService$CppProxy.uploadFile —— native BDH 上传（头像上传走这里）
 *   IKernelProfileService$CppProxy.setHeader / updateProfileData —— 设头像 / 改资料
 * 只写日志不改行为；默认关；日志上限 16 MB。属于诊断工具，挂在「高级」分类。
 */
public class SsoSpyModule implements IPatchModule {

    public static final String FEATURE_ID = "sso_spy";

    @Override
    public String getId() {
        return FEATURE_ID;
    }

    @Override
    public String getName() {
        return "SSO 抓包（调试）";
    }

    @Override
    public String getCategory() {
        return CATEGORY_ADVANCED;
    }

    @Override
    public String getSubName() {
        return "诊断：把 SSO / BDH / ProfileService 请求写进 zzz/sso.log（默认关，抓完记得关掉）";
    }

    @Override
    public boolean defaultEnabled() {
        return false;
    }
}
