# -*- coding: utf-8 -*-
"""详细消息数量（移植自 QAuxiliary ShowMsgCount / TCQT detailed_message_count）

未读数不再折叠成 99+，显示完整数量。9.2.50 的 5 个注入点：
  1. QUIBadge.updateNum(I)V                      —— 会话列表 / 群通知 / 群聊左上角返回（QUIBadge 全部数字）
  2. FrameControllerInjectImpl.h(IIILQUIBadge;Ljava/lang/String;)V —— 底部「消息」总未读（p3 上限改 Int.MAX_VALUE）
  3. CustomWidgetUtil.updateCustomNoteTxt(TextView;I) —— 小程序菜单键未读数
  4. miniaio/c.updateUnreadCount(IZ)V            —— 隐藏会话右上角
  5. miniaio/d.updateUnreadCount(IZ)V            —— 隐藏会话悬浮消息列表（TextView 分支；QUIBadge 分支走 1）

全部由 DetailedMessageCountModule 决定开关，默认关闭（关闭时行为与官方一致）。
"""

from .parser import dex_has_class

RULE_ID = "detailed_message_count"
RULE_NAME = "详细消息数量"
RULE_DESC = "未读数不再折叠为 99+，显示完整数量（会话列表 / 总未读 / 小程序 / 隐藏会话）"
RULE_ALIASES = [
    "detailed_message_count", "详细消息数量", "显示具体消息数量", "具体消息数量",
    "99+", "未读数", "消息数量", "未读数量",
]
RULE_ENABLED = True

QUIBADGE_CLS = "Lcom/tencent/mobileqq/quibadge/QUIBadge;"
FRAME_CLS = "Lcom/tencent/mobileqq/activity/framebusiness/controllerinject/FrameControllerInjectImpl;"
MINI_WIDGET_CLS = "Lcom/tencent/qqmini/sdk/core/utils/CustomWidgetUtil;"
MINIAIO_C_CLS = "Lcom/tencent/mobileqq/activity/miniaio/c;"
MINIAIO_D_CLS = "Lcom/tencent/mobileqq/activity/miniaio/d;"
MODULE_CLS = "Lcom/tencent/qqnt/patch/modules/chat/DetailedMessageCountModule;"


def build_detailed_message_count_rules(dex_data_dict):
    rules = []
    if not dex_has_class(dex_data_dict, QUIBADGE_CLS):
        return rules

    # =========================================================================
    # 1) QUIBadge.updateNum(I)V：const/16 v0, 0x63 → 运行期上限（关=99 / 开=Int.MAX_VALUE）
    #    原逻辑：if-le p1, v0, :cond_c（≤99 走 String.valueOf）否则 "99+"
    # =========================================================================
    rules.append({
        "name": f"详细消息数量 - QUIBadge 数字上限 ({QUIBADGE_CLS}->updateNum)",
        "target_class": QUIBADGE_CLS,
        "target_method": "updateNum(I)V",
        "type": "REGEX_REPLACE",
        "regex": r"const/16\s+v0,\s+0x63",
        "smali": "    invoke-static {}, " + MODULE_CLS + "->maxCount()I\n    move-result v0",
    })

    # =========================================================================
    # 2) FrameControllerInjectImpl.h：总未读。p3 = 折叠上限（pswitch_60 分支 p1 > p3 → "p3+"）
    #    开启时把 p3 顶成 Int.MAX_VALUE，等价于 QAuxiliary hookBefore args[2]=MAX_VALUE
    # =========================================================================
    if dex_has_class(dex_data_dict, FRAME_CLS):
        rules.append({
            "name": f"详细消息数量 - 底部消息 Tab 总未读上限 ({FRAME_CLS}->h)",
            "target_class": FRAME_CLS,
            "target_method": "h(IIILcom/tencent/mobileqq/quibadge/QUIBadge;Ljava/lang/String;)V",
            "type": "INSERT_BEFORE",
            "smali": """
    const-string v0, "detailed_message_count"
    invoke-static {v0}, Lcom/tencent/qqnt/patch/PatchBridge;->isEnabled(Ljava/lang/String;)Z
    move-result v0
    if-eqz v0, :cond_dmc_tab
    const p3, 0x7fffffff
    :cond_dmc_tab
""",
        })

    # =========================================================================
    # 3) CustomWidgetUtil.updateCustomNoteTxt(TextView;I)V：小程序菜单键 99+
    #    const/16 v0, 0x63 → 上限（同 1）
    # =========================================================================
    if dex_has_class(dex_data_dict, MINI_WIDGET_CLS):
        rules.append({
            "name": f"详细消息数量 - 小程序未读上限 ({MINI_WIDGET_CLS}->updateCustomNoteTxt)",
            "target_class": MINI_WIDGET_CLS,
            "target_method": "updateCustomNoteTxt(Landroid/widget/TextView;I)V",
            "type": "REGEX_REPLACE",
            "regex": r"const/16\s+v0,\s+0x63",
            "smali": "    invoke-static {}, " + MODULE_CLS + "->maxCount()I\n    move-result v0",
        })

    # =========================================================================
    # 4) miniaio/c.updateUnreadCount(IZ)V：隐藏会话右上角
    #    原：v2 = String.valueOf(p1); if-le p1, v3, :cond_x; v2 = "99+"  → 改 v2 = display(p1)
    #    保留 v3=99 给后面的 RedWidgetUtil.fixTextViewLayout 算宽度（>99 用 30dp）
    # =========================================================================
    if dex_has_class(dex_data_dict, MINIAIO_C_CLS):
        rules.append({
            "name": f"详细消息数量 - 隐藏会话右上角 ({MINIAIO_C_CLS}->updateUnreadCount)",
            "target_class": MINIAIO_C_CLS,
            "target_method": "updateUnreadCount(IZ)V",
            "type": "REGEX_REPLACE",
            "regex": (
                r"const/16\s+v3,\s+0x63\s+"
                r"if-le\s+p1,\s+v3,\s+(:cond_[0-9a-f]+)\s+"
                r"const-string/jumbo\s+v2,\s+\"99\+\""
            ),
            "smali": (
                "    const/16 v3, 0x63\n"
                "    invoke-static {p1}, " + MODULE_CLS + "->display(I)Ljava/lang/String;\n"
                "    move-result-object v2\n"
                "    goto/16 \\1"
            ),
        })

    # =========================================================================
    # 5) miniaio/d.updateUnreadCount(IZ)V：隐藏会话悬浮消息列表（TextView 分支）
    #    原：v3 = String.valueOf(p1); if-le p1, v4, :cond_x; v3 = "99+"  → 改 v3 = display(p1)
    #    （QUIBadge 分支走 setRedNum → QUIBadge.updateNum，已由 1 覆盖）
    # =========================================================================
    if dex_has_class(dex_data_dict, MINIAIO_D_CLS):
        rules.append({
            "name": f"详细消息数量 - 隐藏会话悬浮列表 ({MINIAIO_D_CLS}->updateUnreadCount)",
            "target_class": MINIAIO_D_CLS,
            "target_method": "updateUnreadCount(IZ)V",
            "type": "REGEX_REPLACE",
            "regex": (
                r"const/16\s+v4,\s+0x63\s+"
                r"if-le\s+p1,\s+v4,\s+(:cond_[0-9a-f]+)\s+"
                r"const-string/jumbo\s+v3,\s+\"99\+\""
            ),
            "smali": (
                "    const/16 v4, 0x63\n"
                "    invoke-static {p1}, " + MODULE_CLS + "->display(I)Ljava/lang/String;\n"
                "    move-result-object v3\n"
                "    goto/16 \\1"
            ),
        })

    return rules


def resolve_rules(dex_data_dict, meta=None):
    return build_detailed_message_count_rules(dex_data_dict)
