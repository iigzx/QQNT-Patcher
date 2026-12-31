package com.tencent.qqnt.patch.modules.misc;

import android.content.Context;
import com.tencent.qqnt.patch.AppContext;
import com.tencent.qqnt.patch.IPatchModule;
import com.tencent.qqnt.patch.config.ConfigManager;
import com.tencent.qqnt.patch.util.PrivateStorageHelper;

/**
 * 允许三方APP（例如 MT 管理器）通过系统存储（SAF）访问 QQ 私有目录。
 * 开关打开 = 启用 manifest 里默认 disabled 的 ZzzDocumentsProvider 组件。
 */
public class PrivateStorageAccessModule implements IPatchModule {

    public static final String FEATURE_ID = "priv_storage";

    @Override
    public String getId() {
        return FEATURE_ID;
    }

    @Override
    public String getName() {
        return "允许三方APP访问私有存储";
    }

    @Override
    public String getSubName() {
        return "允许 MT 管理器等通过系统存储访问 QQ 私有目录";
    }

    @Override
    public String getCategory() {
        return CATEGORY_ADVANCED;
    }

    @Override
    public boolean defaultEnabled() {
        return false;
    }

    @Override
    public void onInit(Context context) {
        PrivateStorageHelper.apply(context, isEnabled());
    }

    @Override
    public void setEnabled(boolean enabled) {
        ConfigManager.setModuleEnabled(FEATURE_ID, enabled);
        PrivateStorageHelper.apply(AppContext.get(), enabled);
    }
}
