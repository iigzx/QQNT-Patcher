package com.tencent.qqnt.patch.util;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;

/**
 * 「允许三方APP访问私有存储」开关的落地实现：
 * 通过 PackageManager.setComponentEnabledSetting 启停 ZzzDocumentsProvider
 * （manifest 里该 provider 默认 android:enabled=false，不开启就不会被系统发现）。
 */
public class PrivateStorageHelper {

    private static final String TAG = "PrivateStorage";

    public static boolean isProviderDeclared(Context context) {
        if (context == null) {
            return false;
        }
        try {
            context.getPackageManager().getProviderInfo(
                    new ComponentName(context, ZzzDocumentsProvider.class), 0);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean isEnabled(Context context) {
        if (context == null) {
            return false;
        }
        try {
            int state = context.getPackageManager().getComponentEnabledSetting(
                    new ComponentName(context, ZzzDocumentsProvider.class));
            return state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void apply(Context context, boolean enabled) {
        if (context == null) {
            return;
        }
        try {
            ComponentName cn = new ComponentName(context, ZzzDocumentsProvider.class);
            int state = enabled
                    ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    : PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
            context.getPackageManager().setComponentEnabledSetting(cn, state, PackageManager.DONT_KILL_APP);
            PLog.i(TAG, "私有存储文档提供器 -> " + (enabled ? "启用" : "停用"));
        } catch (Throwable t) {
            PLog.e(TAG, "切换文档提供器状态失败", t);
        }
    }
}
