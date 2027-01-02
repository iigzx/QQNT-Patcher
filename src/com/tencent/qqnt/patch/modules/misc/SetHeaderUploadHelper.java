package com.tencent.qqnt.patch.modules.misc;

import com.tencent.qqnt.patch.AppContext;
import com.tencent.qqnt.patch.util.PLog;
import com.tencent.qqnt.patch.util.StorageHelper;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 实验：把原图（无损 PNG）通过 IKernelProfileService.setHeader(路径) 直接传，绕开 BDH 上传的 jpg 重编码。
 *
 * 调用链（全反射）：
 *   AppRuntime.getRuntimeService(IKernelService, "") → IKernelService.getWrapperSession()
 *     → IQQNTWrapperSession.getProfileService() → IKernelProfileService.setHeader(path, cb)
 *
 * 触发：BDH uploadFile(BdhUploadReq) 进水时，仅对 commandId == 90（头像）记录并尝试。
 * 源图：zzz/set_header_src.txt 第一行（绝对路径），否则 zzz/set_header_src.png。
 * 结果写 zzz/setheader.log。
 */
public final class SetHeaderUploadHelper {

    private static final String TAG = "SetHeaderUpload";
    private static final String LOG_FILE = "setheader.log";
    private static final String SRC_TXT = "set_header_src.txt";
    private static final String SRC_PNG = "set_header_src.png";
    private static final SimpleDateFormat FMT = new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US);

    /** 同一次系统时间 3 秒内只试一次（避免 BDH 重试回路把 setHeader 连打） */
    private static volatile long sLastTryAt = 0L;
    private static final long MIN_INTERVAL_MS = 3000L;

    private SetHeaderUploadHelper() {}

    public static void onBdhUpload(Object req) {
        try {
            if (req == null) return;
            long cmd = asLong(call(req, "getCommandId"));
            String file = String.valueOf(call(req, "getFilePath"));
            if (cmd != 90L) return;
            long now = System.currentTimeMillis();
            log("BDH avatar upload cmd=" + cmd + " file=" + file);
            if (now - sLastTryAt < MIN_INTERVAL_MS) { log("距上次 setHeader 不足 3s，跳过"); return; }
            sLastTryAt = now;
            final String src = resolveSrcPath();
            if (src == null) { log("找不到源图：zzz/" + SRC_TXT + " 或 zzz/" + SRC_PNG); return; }
            File f = new File(src);
            if (!f.isFile() || f.length() <= 0L) { log("源图不存在: " + src); return; }
            log("源图 " + src + " size=" + f.length() + " dims=" + jpegDims(f));
            Thread t = new Thread(new Runnable() {
                @Override public void run() { trySetHeader(src); }
            }, "ZzzSetHeader");
            t.start();
        } catch (Throwable t) {
            PLog.d(TAG, "onBdhUpload: " + t);
            log("onBdhUpload 异常: " + t);
        }
    }

    private static String resolveSrcPath() {
        try {
            File txt = StorageHelper.getZzzFile(null, SRC_TXT);
            if (txt.isFile() && txt.length() > 0) {
                byte[] b = readAll(txt);
                String s = new String(b, StandardCharsets.UTF_8).trim();
                int nl = s.indexOf('\n');
                if (nl >= 0) s = s.substring(0, nl).trim();
                if (!s.isEmpty()) return s;
            }
            File png = StorageHelper.getZzzFile(null, SRC_PNG);
            if (png.isFile() && png.length() > 0) return png.getAbsolutePath();
        } catch (Throwable t) {
            log("resolveSrcPath 异常: " + t);
        }
        return null;
    }

    private static void trySetHeader(final String src) {
        try {
            Object app = AppContext.getAppRuntime();
            log("app=" + (app == null ? "null" : app.getClass().getName()));
            if (app == null) return;
            Class<?> kernelClz = Class.forName("com.tencent.qqnt.kernel.api.IKernelService");
            Object kernel = app.getClass().getMethod("getRuntimeService", Class.class, String.class)
                    .invoke(app, kernelClz, "");
            log("kernel=" + (kernel == null ? "null" : kernel.getClass().getName()));
            if (kernel == null) return;
            Object session = kernel.getClass().getMethod("getWrapperSession").invoke(kernel);
            log("session=" + (session == null ? "null" : session.getClass().getName()));
            if (session == null) return;
            Object profile = session.getClass().getMethod("getProfileService").invoke(session);
            log("profile=" + (profile == null ? "null" : profile.getClass().getName()));
            if (profile == null) return;

            Class<?> cbClz = Class.forName("com.tencent.qqnt.kernel.nativeinterface.IOperateCallback");
            Object cb = Proxy.newProxyInstance(cbClz.getClassLoader(), new Class<?>[]{cbClz},
                    new java.lang.reflect.InvocationHandler() {
                        @Override public Object invoke(Object proxy, Method method, Object[] args) {
                            log("setHeader.onResult(" + (args == null ? "" : joinArgs(args)) + ")");
                            return null;
                        }
                    });
            Method setHeader = null;
            for (Method m : profile.getClass().getMethods()) {
                if ("setHeader".equals(m.getName()) && m.getParameterTypes().length == 2) {
                    setHeader = m;
                    break;
                }
            }
            if (setHeader == null) { log("找不到 setHeader 方法"); return; }
            log("调用 setHeader(" + src + ") ...");
            setHeader.invoke(profile, src, cb);
            log("setHeader 已返回（回调另记）");
        } catch (Throwable t) {
            log("trySetHeader 异常: " + t);
            PLog.d(TAG, "trySetHeader: " + t);
        }
    }

    private static String joinArgs(Object[] args) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < args.length; i++) {
            if (i > 0) sb.append(", ");
            sb.append(args[i]);
        }
        return sb.toString();
    }

    /** 读 PNG / JPEG 的宽高（读不到返回 "?"）。 */
    private static String jpegDims(File f) {
        try {
            byte[] h = new byte[32];
            java.io.FileInputStream in = new java.io.FileInputStream(f);
            int n;
            try { n = in.read(h); } finally { try { in.close(); } catch (Throwable ignored) {} }
            if (n >= 24 && (h[0] & 0xFF) == 0x89 && h[1] == 'P') {
                int w = ((h[16] & 0xFF) << 24) | ((h[17] & 0xFF) << 16) | ((h[18] & 0xFF) << 8) | (h[19] & 0xFF);
                int hh = ((h[20] & 0xFF) << 24) | ((h[21] & 0xFF) << 16) | ((h[22] & 0xFF) << 8) | (h[23] & 0xFF);
                return w + "x" + hh;
            }
            if (n >= 4 && (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8) {
                int i = 2;
                while (i + 9 < n) {
                    if ((h[i] & 0xFF) != 0xFF) break;
                    int marker = h[i + 1] & 0xFF;
                    int len = ((h[i + 2] & 0xFF) << 8) | (h[i + 3] & 0xFF);
                    if (marker >= 0xC0 && marker <= 0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC) {
                        int hh = ((h[i + 5] & 0xFF) << 8) | (h[i + 6] & 0xFF);
                        int w = ((h[i + 7] & 0xFF) << 8) | (h[i + 8] & 0xFF);
                        return w + "x" + hh;
                    }
                    i += 2 + len;
                }
            }
        } catch (Throwable ignored) {}
        return "?";
    }

    private static Object call(Object o, String name) {
        try {
            return o.getClass().getMethod(name).invoke(o);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static long asLong(Object o) {
        if (o instanceof Number) return ((Number) o).longValue();
        try { return Long.parseLong(String.valueOf(o)); } catch (Throwable ignored) { return -1L; }
    }

    private static byte[] readAll(File f) throws Exception {
        java.io.FileInputStream in = new java.io.FileInputStream(f);
        try {
            byte[] buf = new byte[(int) f.length()];
            int off = 0, n;
            while (off < buf.length && (n = in.read(buf, off, buf.length - off)) > 0) off += n;
            return buf;
        } finally {
            try { in.close(); } catch (Throwable ignored) {}
        }
    }

    private static void log(String msg) {
        PLog.i(TAG, msg);
        FileOutputStream fos = null;
        try {
            File f = StorageHelper.getZzzFile(null, LOG_FILE);
            fos = new FileOutputStream(f, true);
            fos.write((FMT.format(new Date()) + " " + msg + "\n").getBytes(StandardCharsets.UTF_8));
            fos.flush();
        } catch (Throwable ignored) {
        } finally {
            try { if (fos != null) fos.close(); } catch (Throwable ignored) {}
        }
    }
}
