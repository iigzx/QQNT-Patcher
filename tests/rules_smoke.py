#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""规则插件离线冒烟：不依赖真 dex，只用伪造的类描述符字节流验证 resolve_rules 的命中/不命中。

覆盖本次重构过的 4 个插件（都从 parser.dex_has_class 取判定）+ sso_spy 的 5 个挂钩点。
CI 里紧跟 scan_files.py --check 跑，防止改规则时把条件写反。
"""
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
if ROOT not in sys.path:
    sys.path.insert(0, ROOT)

from rules.engine import discover_rule_plugins

REQUIRED_KEYS = ("name", "target_class", "target_method", "type", "smali")


def _dex(*descs):
    """把若干类描述符拼成假的 dex_data_dict（dex_has_class 只做 bytes 包含判断）。"""
    return {"d%d" % i: ("\x00%s\x00" % d).encode() for i, d in enumerate(descs)}


def _rules(plugins, pid, dex, meta=None):
    for p in plugins:
        if p.plugin_id == pid:
            return p.resolve(dex, meta or {"version": "9.2.50", "version_code": 12670})
    raise AssertionError("rule plugin not found: " + pid)


def main():
    plugins = discover_rule_plugins(reload=True)
    ids = {p.plugin_id for p in plugins}
    problems = []

    def check(pid, dex, expect_count, note):
        try:
            rules = _rules(plugins, pid, dex)
        except Exception as e:  # noqa: BLE001 - 冒烟脚本要把异常变成失败项
            problems.append("%s: resolve_rules 抛异常 %r" % (pid, e))
            return
        if len(rules) != expect_count:
            problems.append("%s: %s 期望 %d 条规则，实际 %d" % (pid, note, expect_count, len(rules)))
        for r in rules:
            for k in REQUIRED_KEYS:
                if k not in r or not r[k]:
                    problems.append("%s: 规则缺少字段 %s -> %r" % (pid, k, r.get("name")))

    for pid in ("avatar_no_crop", "profile_cover_no_crop", "remove_media_limit", "sso_spy",
                "share_sign_spoof", "detailed_message_count"):
        if pid not in ids:
            problems.append("缺少规则插件: " + pid)

    # 空 dex：除了 share_sign_spoof 需要真 dex 解析外，其余都应 0 条
    for pid in ("avatar_no_crop", "profile_cover_no_crop", "remove_media_limit", "sso_spy",
                "detailed_message_count"):
        check(pid, {}, 0, "空 dex")

    PHOTO = "Lcom/tencent/mobileqq/activity/photo/PhotoCropActivity;"
    check("avatar_no_crop", _dex(PHOTO), 1, "命中 PhotoCropActivity")
    check("profile_cover_no_crop", _dex(PHOTO), 1, "命中 PhotoCropActivity")

    check("remove_media_limit", _dex(
        "Lcom/tencent/qqnt/qbasealbum/select/viewmodel/SelectedMediaViewModel;"),
        1, "只命中相册可选判断")

    check("sso_spy", _dex("Lcom/tencent/qphone/base/remote/ToServiceMsg;"), 2, "只命中 ToServiceMsg")
    check("sso_spy", _dex(
        "Lcom/tencent/qphone/base/remote/ToServiceMsg;",
        "Lcom/tencent/qqnt/kernel/nativeinterface/IKernelBdhUploadService$CppProxy;",
        "Lcom/tencent/qqnt/kernel/nativeinterface/IKernelProfileService$CppProxy;"),
        5, "命中全部 5 个挂钩点")
    check("share_sign_spoof", {}, 0, "空 dex（需真 dex 才判定方法）")

    check("detailed_message_count", _dex(
        "Lcom/tencent/mobileqq/quibadge/QUIBadge;"),
        1, "只命中 QUIBadge.updateNum")
    check("detailed_message_count", _dex(
        "Lcom/tencent/mobileqq/quibadge/QUIBadge;",
        "Lcom/tencent/mobileqq/activity/framebusiness/controllerinject/FrameControllerInjectImpl;",
        "Lcom/tencent/qqmini/sdk/core/utils/CustomWidgetUtil;",
        "Lcom/tencent/mobileqq/activity/miniaio/c;",
        "Lcom/tencent/mobileqq/activity/miniaio/d;"),
        5, "命中全部 5 个挂钩点")

    if problems:
        print("[FAIL] rules_smoke:")
        for p in problems:
            print("  - " + p)
        return 1
    print("[OK]   rules_smoke: 6 个规则插件的命中/不命中判定符合预期")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
