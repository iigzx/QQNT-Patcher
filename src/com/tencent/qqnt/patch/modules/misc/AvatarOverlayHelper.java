package com.tencent.qqnt.patch.modules.misc;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.View;

import com.tencent.qqnt.patch.PatchBridge;
import com.tencent.qqnt.patch.util.PLog;
import com.tencent.qqnt.patch.util.StorageHelper;

import java.io.File;

/**
 * 头像覆盖层（本地叠一层图）：参考 FunBox「先传图到作者服务器、再替换头像」的做法，
 * 这里完全本地化 —— 把上层图放到 zzz/avatar_overlay.png，绘制头像时在 super 之后
 * 用 Canvas.drawBitmap 叠一层（拉伸到整个 view）。
 *
 * 挂钩点（rule REGEX_REPLACE，替换 dispatchDraw 末尾的 return-void）：
 *   com.tencent.mobileqq.proavatar.QQProAvatarView.dispatchDraw(Canvas)      （classes4.dex）
 *   com.tencent.widget.RecentDynamicAvatarView.dispatchDraw(Canvas)          （classes17.dex）
 *
 * v17 追加「烘焙上传」onBdhUpload()：换头像时 BDH uploadFile 之前，把覆盖层合成进
 * 待上传的头像图（photo/*_portrait_*.jpg），覆盖层随头像上传到 QQ 服务器 ⇒ 所有人可见。
 * 开关 avatar_overlay_bake（默认关）。
 *
 * 只读文件、try/catch 全吞；开关 avatar_overlay（默认关）。
 */
public final class AvatarOverlayHelper {

    private static final String TAG = "AvatarOverlay";
    private static final String FILE_NAME = "avatar_overlay.png";
    private static final Paint PAINT = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

    private static Bitmap sBitmap;
    private static long sStamp = -1L;
    private static Rect sDst;
    private static int sDstW = -1;
    private static int sDstH = -1;

    private AvatarOverlayHelper() {}

    /** dispatchDraw 末尾调用：view = this，canvas = p1 */
    public static void onDispatchDraw(Object viewObj, Object canvasObj) {
        try {
            if (viewObj == null || canvasObj == null) return;
            if (!PatchBridge.isEnabled("avatar_overlay")) return;
            if (!(viewObj instanceof View) || !(canvasObj instanceof Canvas)) return;
            View v = (View) viewObj;
            int w = v.getWidth();
            int h = v.getHeight();
            if (w <= 0 || h <= 0) return;
            Bitmap bmp = ensureBitmap();
            if (bmp == null) return;
            if (sDst == null || sDstW != w || sDstH != h) {
                sDst = new Rect(0, 0, w, h);
                sDstW = w;
                sDstH = h;
            }
            ((Canvas) canvasObj).drawBitmap(bmp, null, sDst, PAINT);
        } catch (Throwable t) {
            PLog.d(TAG, "onDispatchDraw: " + t);
        }
    }

    /** 烘焙日志（独立小文件，方便判据） */
    private static void logBake(String line) {
        java.io.FileOutputStream fos = null;
        try {
            java.io.File f = StorageHelper.getZzzFile(null, "avatar_overlay.log");
            fos = new java.io.FileOutputStream(f, true);
            String ts = new java.text.SimpleDateFormat("MM-dd HH:mm:ss.SSS", java.util.Locale.US)
                    .format(new java.util.Date());
            fos.write((ts + " " + line + "\n").getBytes("UTF-8"));
            fos.flush();
        } catch (Throwable ignored) {
        } finally {
            try { if (fos != null) fos.close(); } catch (Throwable ignored) {}
        }
    }

    /**
     * BDH uploadFile(BdhUploadReq) 之前调用：如果是头像上传（filePath 含 "portrait"），
     * 把 zzz/avatar_overlay.png 合成进该文件（方图裁切 → 覆盖层铺满），再让 native 传这份烘焙图。
     * ⇒ 上传到 QQ 服务器的已经是「底图+覆盖层」的单张图，别人也能看到。
     */
    public static void onBdhUpload(Object req) {
        try {
            if (req == null) return;
            if (!PatchBridge.isEnabled("avatar_overlay_bake")) return;
            String path = null;
            try {
                path = (String) req.getClass().getMethod("getFilePath").invoke(req);
            } catch (Throwable ignored) {}
            if (path == null || !path.contains("portrait")) return;
            java.io.File f = new java.io.File(path);
            if (!f.isFile() || f.length() <= 0) return;
            java.io.File ovFile = StorageHelper.getZzzFile(null, FILE_NAME);
            if (ovFile == null || !ovFile.isFile() || ovFile.length() <= 0) return;

            Bitmap base = BitmapFactory.decodeFile(path);
            Bitmap ov = BitmapFactory.decodeFile(ovFile.getAbsolutePath());
            if (base == null || ov == null) {
                logBake("bake skip decode base=" + (base != null) + " ov=" + (ov != null) + " " + path);
                return;
            }
            int w = base.getWidth(), h = base.getHeight();
            int s = Math.min(w, h);
            int ox = (w - s) / 2, oy = (h - s) / 2;
            Bitmap out = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(out);
            c.drawBitmap(base, new Rect(ox, oy, ox + s, oy + s), new Rect(0, 0, s, s), PAINT);
            c.drawBitmap(ov, null, new Rect(0, 0, s, s), PAINT);

            java.io.File tmp = new java.io.File(path + ".ovbake");
            java.io.FileOutputStream fos = new java.io.FileOutputStream(tmp);
            try {
                out.compress(Bitmap.CompressFormat.JPEG, 95, fos);
            } finally {
                try { fos.close(); } catch (Throwable ignored) {}
            }
            if (!tmp.renameTo(f)) {
                // 兜底：拷回来再删
                java.io.FileInputStream in = new java.io.FileInputStream(tmp);
                java.io.FileOutputStream out2 = new java.io.FileOutputStream(f, false);
                try {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) out2.write(buf, 0, n);
                } finally {
                    try { in.close(); } catch (Throwable ignored) {}
                    try { out2.close(); } catch (Throwable ignored) {}
                }
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
            logBake("bake ok " + w + "x" + h + " -> " + s + "x" + s + " " + f.getName()
                    + " " + f.length() + "B");
        } catch (Throwable t) {
            PLog.d(TAG, "onBdhUpload: " + t);
            logBake("bake err " + t);
        }
    }

    private static Bitmap ensureBitmap() {
        try {
            File f = StorageHelper.getZzzFile(null, FILE_NAME);
            if (f == null || !f.exists() || f.length() <= 0) {
                sBitmap = null;
                sStamp = -1L;
                return null;
            }
            long st = f.lastModified() * 31L + f.length();
            if (sBitmap != null && st == sStamp) return sBitmap;
            Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath());
            sBitmap = b;
            sStamp = st;
            PLog.i(TAG, "overlay=" + f.getAbsolutePath() + " -> "
                    + (b == null ? "decode-fail" : (b.getWidth() + "x" + b.getHeight())));
            return b;
        } catch (Throwable t) {
            PLog.d(TAG, "ensureBitmap: " + t);
            return null;
        }
    }
}
