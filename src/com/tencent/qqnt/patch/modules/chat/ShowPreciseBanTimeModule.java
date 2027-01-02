package com.tencent.qqnt.patch.modules.chat;

import com.tencent.qqnt.patch.IPatchModule;

/**
 * 显示精准禁言时间（移植自 TCQT ShowPreciseBanTime）。
 * rule 在 TroopGagUtils.remainingTimeToStringCountDown(J) 开头插入：
 *   调用 format(J) 覆盖返回值。
 */
public class ShowPreciseBanTimeModule implements IPatchModule {

    public static final String FEATURE_ID = "show_precise_ban_time";

    @Override
    public String getId() {
        return FEATURE_ID;
    }

    @Override
    public String getName() {
        return "显示精准禁言时间";
    }

    @Override
    public String getCategory() {
        return CATEGORY_CHAT;
    }

    @Override
    public String getSubName() {
        return "禁言时输入框显示精确剩余时间（X天X时X分X秒）";
    }

    @Override
    public boolean defaultEnabled() {
        return false;
    }

    /**
     * 把秒数格式化成 "X天X时X分X秒"（与 TCQT 一致；<=0 返回 "0秒"）。
     */
    public static String format(long seconds) {
        if (seconds <= 0) {
            return "0秒";
        }
        long days = seconds / (24 * 3600);
        long hours = (seconds % (24 * 3600)) / 3600;
        long minutes = (seconds % 3600) / 60;
        long secs = seconds % 60;
        StringBuilder sb = new StringBuilder();
        if (days > 0) sb.append(days).append("天");
        if (hours > 0) sb.append(hours).append("时");
        if (minutes > 0) sb.append(minutes).append("分");
        if (secs > 0 || sb.length() == 0) sb.append(secs).append("秒");
        return sb.toString();
    }
}
