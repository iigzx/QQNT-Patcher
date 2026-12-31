package com.tencent.qqnt.patch.modules.misc;

import android.app.Activity;

import com.tencent.qqnt.patch.AppContext;
import com.tencent.qqnt.patch.IPatchModule;
import com.tencent.qqnt.patch.config.ConfigManager;
import com.tencent.qqnt.patch.ui.SettingDialogBuilder;
import com.tencent.qqnt.patch.util.PLog;
import com.tencent.qqnt.patch.util.ToastHelper;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 绕过签名验证（移植自 TCQT SignSpoof）。
 *
 * QQ 给「第三方 App 分享 / 授权登录」做签名校验时，会读对方 App 的签名 MD5 上报服务端比对。
 * 打开开关后，若对方包名在内置/自定义映射表里，就用表里记录的「原厂签名 MD5」顶掉真实值。
 *
 * 注入点（rule 在方法开头插入 onShareSign 调用，返回非 null 直接 return）：
 *   com.tencent.mobileqq.forward.bt.d(Context, String)String  —— 分享校验（oidb_0xd55 check_app_sign_req）
 *   com.tencent.open.virtual.h.g(String)String[]              —— 开放平台授权登录签名
 */
public class SignSpoofModule implements IPatchModule {

    public static final String FEATURE_ID = "share_sign_spoof";
    private static final String TAG = "SignSpoof";
    private static final String KEY_CUSTOM_MAP = "zzz_sign_spoof_map";

    /** 与 TCQT 一致的内置映射：包名 -> 原厂签名 MD5（小写） */
    private static final Map<String, String> BUILT_IN_SIGN_MAP = new LinkedHashMap<>();

    static {
        BUILT_IN_SIGN_MAP.put("tv.danmaku.bili", "7194d531cbe7960a22007b9f6bdaa38b");           // B站
        BUILT_IN_SIGN_MAP.put("cn.kuwo.player", "bf9ff4ffb4c558a34ee3fd52c223ebf5");            // 酷我
        BUILT_IN_SIGN_MAP.put("com.zhihu.android", "5c4f618536eaf9ae0e2628c5af1693bc");         // 知乎
        BUILT_IN_SIGN_MAP.put("com.xingin.xhs", "6cfca61d9d1eca56844806706ba18cf7");            // 小红书
        BUILT_IN_SIGN_MAP.put("com.netease.cloudmusic", "da6b069da1e2982db3e386233f68d76d");    // 网易云
        BUILT_IN_SIGN_MAP.put("com.coolapk.market", "03722d493a5a6f991b9bb8a8f2006a17");         // 酷安
        BUILT_IN_SIGN_MAP.put("com.tencent.androidqqmail", "b7a2083459d01bb79c3d813242dc1f68"); // QQ邮箱
    }

    @Override
    public String getId() {
        return FEATURE_ID;
    }

    @Override
    public String getName() {
        return "绕过签名验证";
    }

    @Override
    public String getCategory() {
        return CATEGORY_ADVANCED;
    }

    @Override
    public String getSubName() {
        return "绕过从其他APP分享或授权登录时的签名校验（内置7个常见APP，可自定义）";
    }

    @Override
    public boolean defaultEnabled() {
        return false;
    }

    @Override
    public boolean hasConfig() {
        return true;
    }

    // =====================================================================
    // 运行时查询
    // =====================================================================

    private static Map<String, String> parseCustomMap() {
        String text = ConfigManager.getString(KEY_CUSTOM_MAP, "");
        if (text == null || text.trim().isEmpty()) {
            return null;
        }
        Map<String, String> map = new HashMap<>();
        for (String raw : text.split("\\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            String[] parts = line.split("[,，\\s　]+");
            if (parts.length >= 2) {
                String pkg = parts[0].trim();
                String md5 = parts[1].trim();
                if (!pkg.isEmpty() && !md5.isEmpty()) {
                    map.put(pkg, md5.toLowerCase());
                }
            }
        }
        return map;
    }

    public static String lookupSignMd5(String pkg) {
        if (pkg == null) return null;
        pkg = pkg.trim();
        if (pkg.isEmpty()) return null;
        Map<String, String> custom = parseCustomMap();
        if (custom != null) {
            String v = custom.get(pkg);
            if (v != null) return v;
        }
        return BUILT_IN_SIGN_MAP.get(pkg);
    }

    /**
     * 分享校验入口：返回 null 表示走原逻辑，返回非 null 则顶替签名 MD5。
     */
    public static String onShareSign(String pkg) {
        if (!ConfigManager.isModuleEnabled(FEATURE_ID, false)) return null;
        String md5 = lookupSignMd5(pkg);
        if (md5 == null) return null;
        PLog.i(TAG, "分享签名伪装: pkg=" + pkg + " -> " + md5);
        return md5;
    }

    /**
     * 授权登录入口：返回 null 走原逻辑；否则返回 [signMd5, MD5("pkg_sign_timestamp"), timestamp]。
     * 与 TCQT 的 composeAuthSign 一致：Hex(MD5(pkg + "_" + signMd5 + "_" + timestamp))
     */
    public static String[] onAuthSign(String pkg) {
        if (!ConfigManager.isModuleEnabled(FEATURE_ID, false)) return null;
        String md5 = lookupSignMd5(pkg);
        if (md5 == null) return null;
        String timestamp = String.valueOf(System.currentTimeMillis() / 1000L);
        String composed = composeAuthSign(pkg, md5, timestamp);
        PLog.i(TAG, "授权登录签名伪装: pkg=" + pkg + " -> " + md5 + " ts=" + timestamp);
        return new String[]{md5, composed, timestamp};
    }

    private static String composeAuthSign(String pkg, String signMd5, String extra) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("MD5");
            md.update((pkg + "_" + signMd5 + "_" + extra).getBytes("UTF-8"));
            return bytesToHex(md.digest());
        } catch (Throwable t) {
            PLog.e(TAG, "composeAuthSign 失败", t);
            return "";
        }
    }

    /** 与 QQ 的 HexUtil.bytes2HexStr 一致：大写十六进制 */
    private static String bytesToHex(byte[] bytes) {
        if (bytes == null) return "";
        char[] hex = new char[]{'0', '1', '2', '3', '4', '5', '6', '7',
                '8', '9', 'A', 'B', 'C', 'D', 'E', 'F'};
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(hex[(b >> 4) & 0x0F]).append(hex[b & 0x0F]);
        }
        return sb.toString();
    }

    // =====================================================================
    // 配置界面：自定义映射（一行一条「包名,签名MD5」）
    // =====================================================================

    @Override
    public void onConfigClick(Activity activity, Runnable onSaved) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;

        final SettingDialogBuilder dlg = SettingDialogBuilder.build(activity, "自定义签名映射");
        dlg.setSubTitle("一行一条「包名,原厂签名MD5」，内置 7 个可被覆盖");
        dlg.addInput("例如 com.tencent.mm,<md5>", ConfigManager.getString(KEY_CUSTOM_MAP, ""),
                false, false, null);

        dlg.setPositiveButton("保存", d -> {
            String v = dlg.getInputValue(0);
            ConfigManager.setString(KEY_CUSTOM_MAP, v == null ? "" : v);
            d.dismiss();
            ToastHelper.show(activity, "签名映射已保存");
            if (onSaved != null) onSaved.run();
        });
        dlg.setNegativeButton("取消", null);
        dlg.show();
    }

    public static Map<String, String> getBuiltInMap() {
        return new LinkedHashMap<>(BUILT_IN_SIGN_MAP);
    }
}
