package com.tencent.qqnt.patch.modules.chat;

import com.tencent.qqnt.patch.IPatchModule;
import com.tencent.qqnt.patch.PatchBridge;

/**
 * 详细消息数量（移植自 QAuxiliary ShowMsgCount / TCQT detailed_message_count）。
 * 未读数不再折叠为 99+，显示完整数量。
 *
 * rule 注入点（9.2.50）：
 *   QUIBadge.updateNum(I)                       —— 会话列表 / 群通知 / 群聊左上角返回
 *   FrameControllerInjectImpl.h(...)            —— 底部「消息」总未读（上限传 Int.MAX_VALUE）
 *   CustomWidgetUtil.updateCustomNoteTxt(...)   —— 小程序菜单键
 *   miniaio/c、miniaio/d 的 updateUnreadCount   —— 隐藏会话右上角 / 悬浮消息列表
 */
public class DetailedMessageCountModule implements IPatchModule {

    public static final String FEATURE_ID = "detailed_message_count";
    public static final int DEFAULT_MAX = 99;

    @Override
    public String getId() {
        return FEATURE_ID;
    }

    @Override
    public String getName() {
        return "详细消息数量";
    }

    @Override
    public String getCategory() {
        return CATEGORY_CHAT;
    }

    @Override
    public String getSubName() {
        return "未读数超过 99 时不再折叠显示 99+，显示完整数量（会话列表/总未读/小程序/隐藏会话）";
    }

    @Override
    public boolean defaultEnabled() {
        return false;
    }

    /** 折叠上限：关闭 = 99（官方行为），开启 = Int.MAX_VALUE（任何计数都不折叠）。 */
    public static int maxCount() {
        return PatchBridge.isEnabled(FEATURE_ID) ? Integer.MAX_VALUE : DEFAULT_MAX;
    }

    /** 未读数文本：开启 = 完整数字，关闭 = 超过 99 显示 "99+"。 */
    public static String display(int count) {
        return formatCount(count, PatchBridge.isEnabled(FEATURE_ID));
    }

    /** 纯函数（可单测）：detailed=true 时恒返回完整数字。 */
    public static String formatCount(int count, boolean detailed) {
        if (detailed || count <= DEFAULT_MAX) {
            return String.valueOf(count);
        }
        return "99+";
    }
}
