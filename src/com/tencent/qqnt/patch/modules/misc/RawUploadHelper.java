package com.tencent.qqnt.patch.modules.misc;

import android.graphics.Bitmap;

import com.tencent.qqnt.patch.PatchBridge;
import com.tencent.qqnt.patch.util.PLog;
import com.tencent.qqnt.patch.util.StorageHelper;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * 头像「上传原图」：把客户端的 JPEG 重编码/缩放那一步换成「原文件原样拷到压缩目标路径」。
 *
 * 挂钩点（rules/avatar_no_crop_rules.py 第 2 条，INSERT_BEFORE）：
 *   com.tencent.mobileqq.pic.compress.f.f(String dest, Bitmap, int, String tag, CompressInfo)Z
 *   —— PicTypeNormal / PicTypeLong 压缩完写 JPEG 的唯一出口。
 *   头像上传链：ProfileCardUtil$1.run → ICompressOperator.start → compress.c.a → d() → f.f
 *
 * 行为：栈里出现头像/附近人/群头像的上传方（ProfileCardUtil / NearbyPeoplePhotoUploadProcessor /
 *   TroopUploadingThread）时，把 CompressInfo.D（原图路径）字节原样拷到 dest 并返回 true
 *   （调用方以为压缩成功，后续 H 就是原图）。原图有 EXIF 旋转（非 0/1）时交回原生压缩。
 * 失败 / 非目标流程 → 返回 false，走 QQ 原生压缩。
 * 日志：zzz/nocrop.log（与 ImageNoCropHelper 同一个文件，跨进程可见）。
 */
public final class RawUploadHelper {

    private static final String TAG = "RawUpload";
    private static final String LOG_FILE = "nocrop.log";

    /** 已经打过日志的 dest，避免同一路径反复刷屏 */
    private static final Set<String> sLogged = new HashSet<>();

    private RawUploadHelper() {}

    /**
     * 在 compress.f.f 入口调用。返回 true = 已处理（原图已拷到 dest），调用方直接 return true。
     */
    public static boolean tryKeepOriginal(String dest, Bitmap bitmap, Object compressInfo) {
        try {
            if (dest == null || dest.isEmpty() || compressInfo == null) return false;
            String flow = detectFlow();
            if (flow == null) {
                logOnce("skip:" + dest, "[raw_upload] 非目标流程（不处理） dest=" + dest + " stack=" + stackBrief());
                return false;
            }
            if (!isFlowToggleOn(flow)) {
                logOnce("off:" + dest + ":" + flow, "[raw_upload] 流程 " + flow + " 的开关未开，走原生压缩");
                return false;
            }
            String src = strField(compressInfo, "D");
            if (src == null || src.isEmpty()) {
                logOnce("nosrc:" + dest, "[raw_upload] 拿不到原图路径（CompressInfo.D 空） dest=" + dest);
                return false;
            }
            File srcFile = new File(src);
            if (!srcFile.isFile() || srcFile.length() <= 0L) {
                logOnce("missing:" + dest, "[raw_upload] 原图不存在: " + src);
                return false;
            }
            File dstFile = new File(dest);
            if (srcFile.getAbsolutePath().equals(dstFile.getAbsolutePath())) return true;
            int orient = exifOrientation(src);
            if (orient != 0 && orient != 1) {
                logOnce("exif:" + dest, "[raw_upload] 原图带 EXIF 旋转 " + orient + "，交回原生压缩: " + src);
                return false;
            }
            File parent = dstFile.getParentFile();
            if (parent != null && !parent.exists()) {
                //noinspection ResultOfMethodCallIgnored
                parent.mkdirs();
            }
            if (!copyFile(srcFile, dstFile)) {
                logOnce("copyfail:" + dest, "[raw_upload] 复制失败: " + src + " -> " + dest);
                return false;
            }
            log("[raw_upload] 跳过压缩，原图上传 (" + flow + "): " + src + " -> " + dest
                    + " (" + dstFile.length() + " B) stack=" + stackBrief());
            return true;
        } catch (Throwable t) {
            PLog.d(TAG, "tryKeepOriginal: " + t);
            log("[raw_upload] 异常: " + t);
            return false;
        }
    }

    /** 从调用栈判断是不是头像类上传（返回流程名；不是则 null） */
    private static String detectFlow() {
        try {
            StackTraceElement[] st = Thread.currentThread().getStackTrace();
            for (StackTraceElement e : st) {
                String cn = e.getClassName();
                if (cn == null) continue;
                if (cn.contains("ProfileCardUtil")) return "avatar";
                if (cn.contains("NearbyPeoplePhotoUploadProcessor")) return "nearby";
                if (cn.contains("TroopUploadingThread")) return "troop";
                if (cn.contains("FriendProfilePhotoHelper")) return "profile_cover";
            }
        } catch (Throwable ignored) {}
        return null;
    }

    /** 该流程要哪些开关任一开着才处理（头像=avatar_no_crop；群=两个群开关任一；资料卡封面=profile_cover_no_crop） */
    private static boolean isFlowToggleOn(String flow) {
        if ("avatar".equals(flow) || "nearby".equals(flow)) {
            return PatchBridge.isEnabled("avatar_no_crop");
        }
        if ("troop".equals(flow)) {
            return PatchBridge.isEnabled("troop_avatar_no_crop") || PatchBridge.isEnabled("troop_cover_no_crop");
        }
        if ("profile_cover".equals(flow)) {
            return PatchBridge.isEnabled("profile_cover_no_crop");
        }
        return false;
    }

    private static String stackBrief() {
        try {
            StackTraceElement[] st = Thread.currentThread().getStackTrace();
            StringBuilder sb = new StringBuilder();
            int n = 0;
            for (StackTraceElement e : st) {
                String cn = e.getClassName();
                if (cn == null || cn.startsWith("com.tencent.qqnt.patch")) continue;
                if (sb.length() > 0) sb.append(" <- ");
                String simple = cn;
                int dot = cn.lastIndexOf('.');
                if (dot >= 0 && dot + 1 < cn.length()) simple = cn.substring(dot + 1);
                sb.append(simple).append('.').append(e.getMethodName());
                if (++n >= 5) break;
            }
            return sb.toString();
        } catch (Throwable t) {
            return "?";
        }
    }

    private static String strField(Object obj, String name) {
        try {
            Field f = obj.getClass().getField(name);
            Object v = f.get(obj);
            return (v instanceof String) ? (String) v : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 读 EXIF Orientation（0/1 = 无旋转；读不到也当 0） */
    private static int exifOrientation(String path) {
        try {
            Class<?> ec = Class.forName("android.media.ExifInterface");
            Object exif = ec.getConstructor(String.class).newInstance(path);
            java.lang.reflect.Field tag = ec.getField("TAG_ORIENTATION");
            Object tagVal = tag.get(null);
            java.lang.reflect.Method m = ec.getMethod("getAttributeInt", String.class, int.class);
            Object r = m.invoke(exif, tagVal, 1);
            if (r instanceof Integer) return (Integer) r;
        } catch (Throwable ignored) {}
        return 0;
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
            return false;
        } finally {
            try { if (in != null) in.close(); } catch (Throwable ignored) {}
            try { if (out != null) out.close(); } catch (Throwable ignored) {}
        }
    }

    private static void logOnce(String key, String msg) {
        if (sLogged.contains(key)) return;
        if (sLogged.size() > 64) sLogged.clear();
        sLogged.add(key);
        log(msg);
    }

    private static void log(String msg) {
        PLog.i(TAG, msg);
        FileOutputStream fos = null;
        try {
            File f = StorageHelper.getZzzFile(null, LOG_FILE);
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
}
