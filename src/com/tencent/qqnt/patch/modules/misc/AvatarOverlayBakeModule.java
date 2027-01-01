package com.tencent.qqnt.patch.modules.misc;

import com.tencent.qqnt.patch.IPatchModule;

/**
 * 头像覆盖层 · 上传烘焙：换头像时把 zzz/avatar_overlay.png 合成进待上传的头像图
 * （BDH uploadFile 之前，方图裁切 + 覆盖层铺满）⇒ 上传到 QQ 服务器的就是「底图+覆盖层」，
 * 别人也能看到（不依赖本地叠加，本地叠加是 avatar_overlay）。
 */
public class AvatarOverlayBakeModule implements IPatchModule {

    public static final String FEATURE_ID = "avatar_overlay_bake";

    @Override
    public String getId() {
        return FEATURE_ID;
    }

    @Override
    public String getName() {
        return "头像覆盖层·上传烘焙";
    }

    @Override
    public String getCategory() {
        return CATEGORY_MISC;
    }

    @Override
    public String getSubName() {
        return "换头像时把 avatar_overlay.png 合成进上传图（别人也能看到）";
    }

    @Override
    public boolean defaultEnabled() {
        return false;
    }
}
