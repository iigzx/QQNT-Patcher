# -*- coding: utf-8 -*-
"""头像覆盖层（本地叠图）

在头像 View 的 dispatchDraw 里「super 之后」插一脚，由 AvatarOverlayHelper 把
zzz/avatar_overlay.png 用 Canvas.drawBitmap 叠一层（此时 p1 还是 Canvas）。

挂钩点（REGEX_REPLACE，只命中 dispatchDraw 的 invoke-super 那一行）：
  1. Lcom/tencent/mobileqq/proavatar/QQProAvatarView; -> dispatchDraw(Canvas)V  (classes4.dex)
     super = Landroid/widget/FrameLayout;->dispatchDraw
  2. Lcom/tencent/widget/RecentDynamicAvatarView;     -> dispatchDraw(Canvas)V  (classes17.dex)
     super = Landroid/widget/ImageView;->dispatchDraw

★ 为什么不在方法末尾 return-void 插：QQProAvatarView.dispatchDraw 后半段把 p1 复用成 boolean，
末尾的 p1 已经不是 Canvas（传给 helper 会被 instanceof 挡掉）。super 调用那一刻 p1 一定是 Canvas。
只用 p0/p1 两个参数寄存器，不占任何 v 寄存器 ⇒ 不动 .registers。

开关：avatar_overlay（默认关）；图不存在时 helper 直接 return。
"""

RULE_ID = "avatar_overlay"
RULE_NAME = "头像覆盖层（本地叠图）"
RULE_DESC = "把上层图片（zzz/avatar_overlay.png）叠在头像上，仅本机可见"
RULE_ALIASES = ["avatar_overlay", "avatar_cover", "头像覆盖层", "头像叠图", "头像上层"]
RULE_ENABLED = True

HELPER = "Lcom/tencent/qqnt/patch/modules/misc/AvatarOverlayHelper;"

_SIG = "dispatchDraw(Landroid/graphics/Canvas;)V"

# (target_class, superclass desc, tag)
_TARGETS = [
    ("Lcom/tencent/mobileqq/proavatar/QQProAvatarView;",
     "Landroid/widget/FrameLayout;", "proavatar"),
    ("Lcom/tencent/widget/RecentDynamicAvatarView;",
     "Landroid/widget/ImageView;", "recent"),
]


def _has(dex_data_dict, cls):
    b = cls.encode()
    for _, dex_bytes in dex_data_dict.items():
        if b in dex_bytes:
            return True
    return False


def build_avatar_overlay_rules(dex_data_dict):
    rules = []
    for cls, super_cls, tag in _TARGETS:
        if not _has(dex_data_dict, cls):
            continue
        super_line = (
            r"invoke-super \{p0, p1\}, "
            + super_cls
            + r"->dispatchDraw\(Landroid/graphics/Canvas;\)V"
        )
        rules.append({
            "name": f"头像覆盖层 - {tag} dispatchDraw super 后叠图",
            "target_class": cls,
            "target_method": _SIG,
            "type": "REGEX_REPLACE",
            "regex": "(" + super_line + r"\s*\n)",
            "smali": (
                r"\1"
                "    invoke-static {p0, p1}, " + HELPER
                + "->onDispatchDraw(Ljava/lang/Object;Ljava/lang/Object;)V\n"
            ),
        })
    return rules


def resolve_rules(dex_data_dict, meta=None):
    return build_avatar_overlay_rules(dex_data_dict)
