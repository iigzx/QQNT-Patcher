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
