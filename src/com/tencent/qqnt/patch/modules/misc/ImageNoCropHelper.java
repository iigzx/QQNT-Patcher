package com.tencent.qqnt.patch.modules.misc;

import android.app.Activity;
import android.content.Intent;

import com.tencent.qqnt.patch.util.PLog;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;

/**
 * 上传原图不裁剪（头像 / 资料卡自定义封面）。
 *
 * 挂钩点：com.tencent.mobileqq.activity.photo.PhotoCropActivity.doOnCreate(Bundle)Z（rule INSERT_BEFORE）。
 * 若命中对应流程且开关打开：
 *   1) 把 PhotoConst.SINGLE_PHOTO_PATH 的原图直接拷到 PhotoConst.TARGET_PATH（不缩放、不压缩）
 *   2) 调 PhotoUtils.sendPhoto(activity, intent, [target], 0, false) —— 与“裁剪完成后”走同一条后续链路
 *   3) finish() 并让 doOnCreate 直接返回 true（不再建裁剪界面）
 * 失败（拿不到原图 / 反射失败）返回 false → 回落到系统原生裁剪界面。
 */
public final class ImageNoCropHelper {

    private static final String TAG = "ImageNoCrop";

    private ImageNoCropHelper() {}

    /** 头像流程（相册选择 / 拍照） */
    public static boolean skipAvatar(Activity activity) {
        try {
            Intent intent = activity != null ? activity.getIntent() : null;
            if (intent == null) return false;
            if (!isAvatarFlow(intent)) return false;
            return doSkip(activity, intent, "avatar_no_crop");
        } catch (Throwable t) {
            PLog.e(TAG, "skipAvatar 异常: " + t, t);
            return false;
        }
    }

    /** 资料卡自定义封面流程 */
    public static boolean skipProfileCover(Activity activity) {
        try {
            Intent intent = activity != null ? activity.getIntent() : null;
            if (intent == null) return false;
            if (!isCoverFlow(intent)) return false;
            return doSkip(activity, intent, "profile_cover_no_crop");
        } catch (Throwable t) {
            PLog.e(TAG, "skipProfileCover 异常: " + t, t);
            return false;
        }
    }

    /**
     * ProfileEditBusinessApiImpl.startPhotoPicker / startCropPhoto 打的标记：
     * AVATAR_TO_CIRCLE_PUBLISH_ALBUM / AVATAR_TO_CIRCLE_PUBLISH_PHOTO / AVATAR_TO_EXPERIENCE_FROM_TYPE
     */
    private static boolean isAvatarFlow(Intent it) {
        if (it.hasExtra("AVATAR_TO_EXPERIENCE_FROM_TYPE")) return true;
        if (it.getBooleanExtra("AVATAR_TO_CIRCLE_PUBLISH_ALBUM", false)) return true;
        if (it.getBooleanExtra("AVATAR_TO_CIRCLE_PUBLISH_PHOTO", false)) return true;
        return false;
    }

    /** CustomCoverFragment 打标记：action_cover_pick_gallery=true / enter_from=44 */
    private static boolean isCoverFlow(Intent it) {
        if (it.getBooleanExtra("action_cover_pick_gallery", false)) return true;
        return it.getIntExtra("enter_from", 0) == 44;
    }

    private static boolean doSkip(Activity activity, Intent intent, String feature) {
        String src = intent.getStringExtra("PhotoConst.SINGLE_PHOTO_PATH");
        if (src == null || src.isEmpty()) {
            PLog.d(TAG, "[" + feature + "] 没有 SINGLE_PHOTO_PATH，回落原生裁剪");
            return false;
        }
        File srcFile = new File(src);
        if (!srcFile.isFile() || srcFile.length() <= 0L) {
            PLog.d(TAG, "[" + feature + "] 原图不存在: " + src);
            return false;
        }

        String target = intent.getStringExtra("PhotoConst.TARGET_PATH");
        if (target == null || target.isEmpty()) {
            target = new File(activity.getCacheDir(), "nocrop_" + System.currentTimeMillis() + ".jpg")
                    .getAbsolutePath();
        }
        File targetFile = new File(target);
        File parent = targetFile.getParentFile();
        if (parent != null && !parent.exists()) {
            //noinspection ResultOfMethodCallIgnored
            parent.mkdirs();
        }

        if (!copyFile(srcFile, targetFile)) {
            PLog.e(TAG, "[" + feature + "] 复制原图失败: " + src + " -> " + target);
            return false;
        }

        ArrayList<String> paths = new ArrayList<>();
        paths.add(target);

        if (!invokeSendPhoto(activity, intent, paths)) {
            return false;
        }

        PLog.i(TAG, "[" + feature + "] 跳过裁剪，原图上传: " + src + " -> " + target
                + " (" + targetFile.length() + " B)");
        try {
            activity.finish();
        } catch (Throwable ignored) {}
        return true;
    }

    private static boolean invokeSendPhoto(Activity activity, Intent intent, ArrayList<String> paths) {
        try {
            Class<?> utils = Class.forName("com.tencent.mobileqq.activity.photo.PhotoUtils");
            java.lang.reflect.Method m = utils.getMethod(
                    "sendPhoto", Activity.class, Intent.class, ArrayList.class, int.class, boolean.class);
            m.invoke(null, activity, intent, paths, 0, false);
            return true;
        } catch (Throwable t) {
            PLog.e(TAG, "PhotoUtils.sendPhoto 调用失败: " + t, t);
            return false;
        }
    }

    private static boolean copyFile(File src, File dst) {
        InputStream in = null;
        OutputStream out = null;
        try {
            in = new FileInputStream(src);
            out = new FileOutputStream(dst);
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            out.flush();
            return true;
        } catch (Throwable t) {
            PLog.e(TAG, "copyFile 异常: " + t, t);
            return false;
        } finally {
            try { if (in != null) in.close(); } catch (Throwable ignored) {}
            try { if (out != null) out.close(); } catch (Throwable ignored) {}
        }
    }
}
