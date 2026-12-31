package com.tencent.qqnt.patch.modules.chat;

import com.tencent.qqnt.patch.IPatchModule;

/**
 * 戳一戳无冷却（移植自 TCQT PokeNoCoolDown）。
 * rule 在 PaiYiPaiHandler.B2(String)（canSendReq 冷却判断）开头插入 return true。
 */
public class PokeNoCoolDownModule implements IPatchModule {

    public static final String FEATURE_ID = "poke_no_cool_down";

    @Override
    public String getId() {
        return FEATURE_ID;
    }

    @Override
    public String getName() {
        return "戳一戳无冷却";
    }

    @Override
    public String getCategory() {
        return CATEGORY_CHAT;
    }

    @Override
    public String getSubName() {
        return "移除戳一戳冷却时间限制";
    }

    @Override
    public boolean defaultEnabled() {
        return false;
    }
}
