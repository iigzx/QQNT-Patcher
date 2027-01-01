package com.tencent.qqnt.patch.modules.misc;

import com.tencent.qqnt.patch.IPatchModule;

/**
 * 头像覆盖层（本地叠图）：把上层图放到 zzz/avatar_overlay.png，头像绘制时盖在上面一层。
 * 只在本机生效（服务端/别人看不到），与 FunBox「先上传再替换」的观感一致但完全本地。
 */
public class AvatarOverlayModule implements IPatchModule {

    public static final String FEATURE_ID = "avatar_overlay";

    @Override
    public String getId() {
        return FEATURE_ID;
    }

    @Override
    public String getName() {
        return "头像覆盖层（本地叠图）";
    }

    @Override
    public String getCategory() {
        return CATEGORY_MISC;
    }

    @Override
    public String getSubName() {
        return "把 zzz/avatar_overlay.png 叠在头像上层（仅本机可见；上传烘焙见 avatar_overlay_bake）";
    }

    @Override
    public boolean defaultEnabled() {
        return false;
    }
}
