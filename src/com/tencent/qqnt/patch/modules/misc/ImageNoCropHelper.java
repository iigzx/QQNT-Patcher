package com.tencent.qqnt.patch.modules.misc;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

import com.tencent.qqnt.patch.util.PLog;
import com.tencent.qqnt.patch.util.StorageHelper;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

/**
 * 上传原图不裁剪（头像 / 资料卡自定义封面）。
 *
 * 挂钩点：com.tencent.mobileqq.activity.photo.PhotoCropActivity.doOnCreate(Bundle)Z（rule INSERT_BEFORE）。
 * 若命中对应流程且开关打开：
 *   1) 把 PhotoConst.SINGLE_PHOTO_PATH 的原图直接拷到 PhotoConst.TARGET_PATH（不缩放、不压缩）
 *   2) 调 PhotoUtils.sendPhoto(activity, intent, [target], 0, false) —— 与“裁剪完成后”走同一条后续链路
 *   3) finish() 并让 doOnCreate 直接返回 true（不再建裁剪界面）
 * 失败（拿不到原图 / 反射失败）返回 false → 回落到系统原生裁剪界面。
 *
 * 注意：PhotoCropActivity 在 Manifest 里声明 android:process=":peak"（独立进程）。
 * PLog 的缓冲区是进程内静态 ArrayDeque，导出按钮在 main 进程 ⇒ :peak 里写的 PLog 不会出现在
 * latest.log。因此这里额外把每一步写进 zzz/nocrop.log（append，两个进程同一个文件）。
 */
public final class ImageNoCropHelper {

    private static final String TAG = "ImageNoCrop";
    private static final String LOG_FILE = "nocrop.log";

    private ImageNoCropHelper() {}

    /** 头像流程（相册选择 / 拍照） */
    public static boolean skipAvatar(Activity activity) {
        try {
            Intent intent = activity != null ? activity.getIntent() : null;
            if (intent == null) return false;
            if (!isAvatarFlow(intent)) {
                log(activity, "skipAvatar: 非头像流程（不处理） " + describe(activity, intent));
                return false;
            }
            return doSkip(activity, intent, "avatar_no_crop");
        } catch (Throwable t) {
            log(activity, "skipAvatar 异常: " + t);
            return false;
        }
    }

    /** 资料卡自定义封面流程 */
    public static boolean skipProfileCover(Activity activity) {
        try {
            Intent intent = activity != null ? activity.getIntent() : null;
            if (intent == null) return false;
            if (!isCoverFlow(intent)) {
                log(activity, "skipProfileCover: 非封面流程（不处理） " + describe(activity, intent));
                return false;
            }
            return doSkip(activity, intent, "profile_cover_no_crop");
        } catch (Throwable t) {
            log(activity, "skipProfileCover 异常: " + t);
            return false;
        }
    }

    /** 群头像（10:25 实测：enter_from=50, Business_Origin=103, dst=.../troopphoto/tmp/..._photo.tmp） */
    public static boolean skipTroopAvatar(Activity activity) {
        try {
            Intent intent = activity != null ? activity.getIntent() : null;
            if (intent == null) return false;
            if (!isTroopAvatarFlow(intent)) {
                log(activity, "skipTroopAvatar: 非群头像流程（不处理） " + describe(activity, intent));
                return false;
            }
            return doSkip(activity, intent, "troop_avatar_no_crop");
        } catch (Throwable t) {
            log(activity, "skipTroopAvatar 异常: " + t);
            return false;
        }
    }

    /** 群封面（10:25 实测：enter_from=50, Business_Origin=102, dst=.../troopphoto/tmp/..._photo.tmp） */
    public static boolean skipTroopCover(Activity activity) {
        try {
            Intent intent = activity != null ? activity.getIntent() : null;
            if (intent == null) return false;
            if (!isTroopCoverFlow(intent)) {
                log(activity, "skipTroopCover: 非群封面流程（不处理） " + describe(activity, intent));
                return false;
            }
            return doSkip(activity, intent, "troop_cover_no_crop");
        } catch (Throwable t) {
            log(activity, "skipTroopCover 异常: " + t);
            return false;
        }
    }

    /** 群头像 / 群封面共有的判据：enter_from=50 且目标路径在 troopphoto/ 下 */
    private static boolean isTroopFlow(Intent it) {
        if (it.getIntExtra("enter_from", 0) != 50) return false;
        String dst = it.getStringExtra("PhotoConst.TARGET_PATH");
        return dst != null && dst.contains("troopphoto/");
    }

    private static boolean isTroopAvatarFlow(Intent it) {
        return isTroopFlow(it) && it.getIntExtra("Business_Origin", -1) == 103;
    }

    private static boolean isTroopCoverFlow(Intent it) {
        return isTroopFlow(it) && it.getIntExtra("Business_Origin", -1) == 102;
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

    /** CustomCoverFragment / ProfileCardCoverMorePart / ProfileEditBusinessApiImpl.chooseFromGallery 打标记：
     *  action_cover_pick_gallery=true 且 enter_from=44 */
    private static boolean isCoverFlow(Intent it) {
        if (it.getBooleanExtra("action_cover_pick_gallery", false)) return true;
        return it.getIntExtra("enter_from", 0) == 44;
    }

    private static boolean doSkip(Activity activity, Intent intent, String feature) {
        log(activity, "[" + feature + "] 命中: " + describe(activity, intent));

        String src = intent.getStringExtra("PhotoConst.SINGLE_PHOTO_PATH");
        if (src == null || src.isEmpty()) {
            log(activity, "[" + feature + "] 没有 SINGLE_PHOTO_PATH，回落原生裁剪");
            return false;
        }
        File srcFile = new File(src);
        if (!srcFile.isFile() || srcFile.length() <= 0L) {
            log(activity, "[" + feature + "] 原图不存在: " + src);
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

        if (!copyFile(srcFile, targetFile, activity, feature)) {
            log(activity, "[" + feature + "] 复制原图失败: " + src + " -> " + target);
            return false;
        }

        ArrayList<String> paths = new ArrayList<>();
        paths.add(target);

        if (!invokeSendPhoto(activity, intent, paths)) {
            log(activity, "[" + feature + "] PhotoUtils.sendPhoto 调用失败，回落原生裁剪");
            return false;
        }

        log(activity, "[" + feature + "] 跳过裁剪，原图上传: " + src + " -> " + target
                + " (" + targetFile.length() + " B)");
        try {
            activity.finish();
        } catch (Throwable ignored) {}
        return true;
    }

    /** 把 intent 里的关键 extra 逐条列出来（诊断用：流程为什么命中 / 为什么没命中） */
    private static String describe(Activity activity, Intent it) {
        StringBuilder sb = new StringBuilder();
        if (activity != null) {
            sb.append("act=").append(activity.getClass().getSimpleName()).append(" pid=");
            try {
                sb.append(android.os.Process.myPid());
            } catch (Throwable ignored) {}
            sb.append(" ");
        }
        sb.append("enter_from=").append(it.getIntExtra("enter_from", -1));
        sb.append(" cover_gallery=").append(it.getBooleanExtra("action_cover_pick_gallery", false));
        sb.append(" avatarType=").append(it.getIntExtra("AVATAR_TO_EXPERIENCE_FROM_TYPE", -1));
        sb.append(" circleAlbum=").append(it.getBooleanExtra("AVATAR_TO_CIRCLE_PUBLISH_ALBUM", false));
        sb.append(" circlePhoto=").append(it.getBooleanExtra("AVATAR_TO_CIRCLE_PUBLISH_PHOTO", false));
        sb.append(" FROM_WHERE=").append(it.getStringExtra("FROM_WHERE"));
        sb.append(" SOURCE_FROM=").append(it.getStringExtra("PhotoConst.SOURCE_FROM"));
        sb.append(" origin=").append(it.getIntExtra("Business_Origin", -1));
        sb.append(" clip=").append(it.getIntExtra("PhotoConst.CLIP_WIDTH", -1)).append("x")
                .append(it.getIntExtra("PhotoConst.CLIP_HEIGHT", -1));
        sb.append(" target=").append(it.getIntExtra("PhotoConst.TARGET_WIDTH", -1)).append("x")
                .append(it.getIntExtra("PhotoConst.TARGET_HEIGHT", -1));
        sb.append(" src=").append(it.getStringExtra("PhotoConst.SINGLE_PHOTO_PATH"));
        sb.append(" dst=").append(it.getStringExtra("PhotoConst.TARGET_PATH"));
        Bundle b = null;
        try {
            b = it.getExtras();
        } catch (Throwable ignored) {}
        sb.append(" keys=").append(b == null ? "null" : b.keySet().toString());
        return sb.toString();
    }

    private static void log(Activity activity, String msg) {
        PLog.i(TAG, msg);
        appendLogFile(activity, msg);
    }

    /** 追加一行到 zzz/nocrop.log（跨进程可见，不走 PLog 的内存缓冲） */
    private static void appendLogFile(Activity activity, String msg) {
        FileOutputStream fos = null;
        try {
            File f = StorageHelper.getZzzFile(activity, LOG_FILE);
            String line = new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US).format(new Date())
                    + " " + msg + "\n";
            fos = new FileOutputStream(f, true);
            fos.write(line.getBytes("UTF-8"));
            fos.flush();
        } catch (Throwable ignored) {
        } finally {
            try { if (fos != null) fos.close(); } catch (Throwable ignored) {}
        }
    }

    private static boolean invokeSendPhoto(Activity activity, Intent intent, ArrayList<String> paths) {
        try {
            Class<?> utils = Class.forName("com.tencent.mobileqq.activity.photo.PhotoUtils");
            java.lang.reflect.Method m = utils.getMethod(
                    "sendPhoto", Activity.class, Intent.class, ArrayList.class, int.class, boolean.class);
            m.invoke(null, activity, intent, paths, 0, false);
            return true;
        } catch (Throwable t) {
            log(activity, "PhotoUtils.sendPhoto 异常: " + t);
            return false;
        }
    }

    private static boolean copyFile(File src, File dst, Activity activity, String feature) {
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
            log(activity, "[" + feature + "] copyFile 异常: " + t);
            return false;
        } finally {
            try { if (in != null) in.close(); } catch (Throwable ignored) {}
            try { if (out != null) out.close(); } catch (Throwable ignored) {}
        }
    }
}
