package com.tencent.qqnt.patch.modules.misc;

import android.content.Intent;

import com.tencent.qqnt.patch.IPatchModule;

import java.io.Serializable;

/**
 * 禁用热补丁加载（移植自 TCQT DisableHotPatch）。
 * rule 在 TinkerLoader.tryLoad(TinkerApplication) 开头直接返回 buildSkipIntent()，
 * 让 Tinker 认为补丁加载失败（intent_return_code = -3），从而跳过热补丁（不删已有补丁文件）。
 */
public class DisableHotPatchModule implements IPatchModule {

    public static final String FEATURE_ID = "disable_hot_patch";
    private static final int INTENT_PATCH_EXCEPTION = -3;

    @Override
    public String getId() {
        return FEATURE_ID;
    }

    @Override
    public String getName() {
        return "禁用热补丁加载";
    }

    @Override
    public String getCategory() {
        return CATEGORY_ADVANCED;
    }

    @Override
    public String getSubName() {
        return "跳过 Tinker 热补丁加载（不删已有补丁文件）";
    }

    @Override
    public boolean defaultEnabled() {
        return false;
    }

    /**
     * 等价于 TCQT 的 Intent().putExtra("intent_return_code", -3) + 两个异常 extra。
     */
    public static Intent buildSkipIntent() {
        Intent intent = new Intent();
        intent.putExtra("intent_return_code", INTENT_PATCH_EXCEPTION);
        Serializable ex = new UnsupportedOperationException("hot patch disabled");
        intent.putExtra("intent_patch_exception", ex);
        intent.putExtra("intent_patch_interpret_exception", ex);
        return intent;
    }
}
