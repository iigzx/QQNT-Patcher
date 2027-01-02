package com.tencent.qqnt.patch.modules.misc;

import com.tencent.qqnt.patch.AppContext;
import com.tencent.qqnt.patch.config.ConfigManager;
import com.tencent.qqnt.patch.util.MiniProto;
import com.tencent.qqnt.patch.util.PLog;
import com.tencent.qqnt.patch.util.StorageHelper;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 头像原图直传：把原图（无损 PNG）通过 IKernelProfileService.setHeader(路径) 直接传，绕开 BDH 上传的 jpg 重编码。
 *
 * 调用链（全反射）：
 *   AppRuntime.getRuntimeService(IKernelService, "") → IKernelService.getWrapperSession()
 *     → IQQNTWrapperSession.getProfileService() → IKernelProfileService.setHeader(path, cb)
 *
 * 触发：BDH uploadFile(BdhUploadReq) 进来时按 commandId 分派：
 *   90   → 个人头像：IKernelProfileService.setHeader(源图) 直传；
 *   3000 → 群头像 / 群封面（kernel 没有群 setter）：把 BdhUploadReq.filePath 换成源图；
 *   21   → 资料卡封面：同样换 filePath。
 * 源图（均可在设置里改路径，留空用 zzz/ 下的默认名）：
 *   个人头像 set_header.png / 群头像 set_group_avatar.png / 群封面 set_group_cover.png / 资料卡封面 set_profile_cover.png。
 * 实测：个人头像 1080x1080 PNG 493KB 通过（5846x5846 5.49MB 报 1004022）。
 * 结果写 zzz/setheader.log。
 */
public final class SetHeaderUploadHelper {

    private static final String TAG = "SetHeaderUpload";
    private static final String LOG_FILE = "setheader.log";
    private static final String SRC_PNG = "set_header.png";
    private static final String SRC_GROUP_AVATAR = "set_group_avatar.png";
    private static final String SRC_GROUP_COVER = "set_group_cover.png";
    private static final String SRC_PROFILE_COVER = "set_profile_cover.png";
    private static final SimpleDateFormat FMT = new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US);

    /** QQ 群封面默认裁剪框 1080x610（2027-01-02 17:27 实测成功请求里的 clip_info=0,235,1080,845 就是这个比例）。 */
    private static final int COVER_W = 1080;
    private static final int COVER_H = 610;

    /** 同一次系统时间 3 秒内只试一次（避免 BDH 重试回路把 setHeader 连打） */
    private static volatile long sLastTryAt = 0L;
    private static final long MIN_INTERVAL_MS = 3000L;

    private SetHeaderUploadHelper() {}

    public static void onBdhUpload(Object req) {
        try {
            if (req == null) return;
            long cmd = asLong(call(req, "getCommandId"));
            String file = String.valueOf(call(req, "getFilePath"));
            if (cmd == 90L) { onAvatarUpload(cmd, file); return; }
            if (cmd == 3000L) { onTroopUpload(req, cmd, file); return; }
            if (cmd == 21L) { onProfileCoverUpload(req, cmd, file); return; }
        } catch (Throwable t) {
            PLog.d(TAG, "onBdhUpload: " + t);
            log("onBdhUpload 异常: " + t);
        }
    }

    /** 个人头像（cmd=90）：走 IKernelProfileService.setHeader(src) 直传。 */
    private static void onAvatarUpload(long cmd, String file) {
        try {
            long now = System.currentTimeMillis();
            log("BDH avatar upload cmd=" + cmd + " file=" + file);
            if (now - sLastTryAt < MIN_INTERVAL_MS) { log("距上次 setHeader 不足 3s，跳过"); return; }
            sLastTryAt = now;
            final String src = resolveSrcPath();
            if (src == null) { log("找不到源图：zzz/" + SRC_PNG); return; }
            File f = new File(src);
            if (!f.isFile() || f.length() <= 0L) { log("源图不存在: " + src); return; }
            log("源图 " + src + " size=" + f.length() + " dims=" + jpegDims(f));
            Thread t = new Thread(new Runnable() {
                @Override public void run() { trySetHeader(src); }
            }, "ZzzSetHeader");
            t.start();
        } catch (Throwable t) {
            PLog.d(TAG, "onAvatarUpload: " + t);
            log("onAvatarUpload 异常: " + t);
        }
    }

    /**
     * 群头像 / 群封面（cmd=3000）：kernel 没有群头像 setter（IKernelGroupService 213 个方法里只有 getGroupPortrait/getGroupAvatarWall），
     * 所以改成「在上传前把 BdhUploadReq.filePath 换成固定原图」。
     * 用 bizInfo 区分是头像还是封面：GroupFace.UploadReq proto 的 field3(NewGroupFaceInfo) 里 field1=sub_cmd，1=群头像、0=群封面。
     */
    private static void onTroopUpload(Object req, long cmd, String file) {
        try {
            if (file == null || !file.contains("troopphoto/")) {
                log("BDH cmd=" + cmd + " 文件不在 troopphoto/ 下，跳过: " + file);
                return;
            }
            Object bizObj = call(req, "getBizInfo");
            byte[] biz = (bizObj instanceof byte[]) ? (byte[]) bizObj : null;
            int sub = parseGroupSubCmd(biz);
            String label; String configured; String defName;
            if (sub == 1) { label = "群头像"; configured = ConfigManager.getSetHeaderGroupAvatarSrc(); defName = SRC_GROUP_AVATAR; }
            else if (sub == 0) { label = "群封面"; configured = ConfigManager.getSetHeaderGroupCoverSrc(); defName = SRC_GROUP_COVER; }
            else { log("BDH cmd=" + cmd + " sub_cmd=" + sub + " 无法区分群头像/群封面，跳过 file=" + file); return; }
            String src = swapUploadFile(req, cmd, label, file, configured, defName);
            if (sub == 0 && src != null) patchCoverClipInReq(req, biz, src);
        } catch (Throwable t) {
            log("onTroopUpload 异常: " + t);
        }
    }

    /**
     * 群封面（sub_cmd=0）必须带 clip_info：2027-01-02 19:51 实测两次 clip_info 为空的群封面都失败
     * （biz=…1a0408001200…），17:27 成功那次带 clip_info=0,235,1080,845（1080x610）。
     * 我们「跳过裁剪」的流程不会写 key_clip_info，clip_info 就是空的 ⇒ 这里按 1080:610 给固定图补一个居中裁剪框。
     */
    private static void patchCoverClipInReq(Object req, byte[] biz, String src) {
        try {
            int[] d = imageDims(new File(src));
            int w = d == null ? 0 : d[0];
            int h = d == null ? 0 : d[1];
            byte[] patched = patchGroupCoverClip(biz, w, h);
            if (patched == null) {
                log("[群封面] biz 的 clip_info 无需补（已有或算不出尺寸 " + w + "x" + h + "），保持原 biz");
                return;
            }
            int[] r = coverClipRect(w, h);
            req.getClass().getField("bizInfo").set(req, patched);
            log("[群封面] 补 clip_info=" + r[0] + "," + r[1] + "," + r[2] + "," + r[3]
                    + " (" + w + "x" + h + " → 1080:610) biz=" + hex(patched));
        } catch (Throwable t) {
            log("[群封面] 补 clip_info 失败: " + t);
        }
    }

    /** 群封面居中裁剪框 {left, top, right, bottom}：按 1080:610 取能塞进图里的最大居中矩形；尺寸无效返回 null。 */
    public static int[] coverClipRect(int imgW, int imgH) {
        if (imgW <= 0 || imgH <= 0) return null;
        double ratio = (double) COVER_W / (double) COVER_H;
        int cw;
        int ch;
        if (imgW >= (double) imgH * ratio) {
            ch = imgH;
            cw = (int) Math.round(imgH * ratio);
            if (cw > imgW) cw = imgW;
        } else {
            cw = imgW;
            ch = (int) Math.round(imgW / ratio);
            if (ch > imgH) ch = imgH;
        }
        int left = (imgW - cw) / 2;
        int top = (imgH - ch) / 2;
        return new int[] { left, top, left + cw, top + ch };
    }

    /**
     * 只处理「sub_cmd=0（群封面）+ clip_info 为空」的 biz：补上 1080:610 居中裁剪框，返回新的 bizInfo；
     * 其它情况（不是群封面 / 已有 clip / 图尺寸拿不到）返回 null，调用方保持原 biz 不动。
     */
    public static byte[] patchGroupCoverClip(byte[] biz, int imgW, int imgH) {
        if (biz == null) return null;
        if (parseGroupSubCmd(biz) != 0) return null;
        byte[] info = MiniProto.getBytes(biz, 3);
        if (info == null) return null;
        byte[] clip = MiniProto.getBytes(info, 2);
        if (clip != null && clip.length > 0) return null;
        int[] r = coverClipRect(imgW, imgH);
        if (r == null) return null;
        ByteArrayOutputStream c = new ByteArrayOutputStream();
        writeVarintField(c, 1, r[0]);
        writeVarintField(c, 2, r[1]);
        writeVarintField(c, 3, r[2]);
        writeVarintField(c, 4, r[3]);
        byte[] newInfo = MiniProto.setBytes(info, 2, c.toByteArray());
        return MiniProto.setBytes(biz, 3, newInfo);
    }

    private static void writeVarintField(ByteArrayOutputStream out, int field, int value) {
        MiniProto.writeVarint(out, ((long) field << 3) | 0);
        MiniProto.writeVarint(out, value);
    }

    private static String hex(byte[] b) {
        if (b == null) return "null";
        StringBuilder sb = new StringBuilder(b.length * 2);
        for (byte x : b) sb.append(Character.forDigit((x >> 4) & 0xF, 16)).append(Character.forDigit(x & 0xF, 16));
        return sb.toString();
    }

    /** 从 cmd=3000 的 bizInfo（GroupFace.UploadReq proto）里取 sub_cmd：field3.field1；1=群头像、0=群封面，取不到返回 -1。 */
    public static int parseGroupSubCmd(byte[] biz) {
        if (biz == null) return -1;
        byte[] info = MiniProto.getBytes(biz, 3);
        if (info == null) return -1;
        return (int) MiniProto.getVarint(info, 1);
    }

    /** 资料卡封面（cmd=21，.profilecard/IMG*.jpg）：同样在上传前把 filePath 换成固定原图。 */
    private static void onProfileCoverUpload(Object req, long cmd, String file) {
        try {
            if (file == null || !file.contains(".profilecard/")) {
                log("BDH cmd=" + cmd + " 文件不在 .profilecard/ 下，跳过: " + file);
                return;
            }
            swapUploadFile(req, cmd, "资料卡封面", file, ConfigManager.getSetHeaderProfileCoverSrc(), SRC_PROFILE_COVER);
        } catch (Throwable t) {
            log("onProfileCoverUpload 异常: " + t);
        }
    }

    /** 把 BdhUploadReq.filePath（public 字段）改指向固定原图；找不到固定图就保持原上传。返回生效的固定图路径（否则 null）。 */
    private static String swapUploadFile(Object req, long cmd, String label, String origFile,
                                         String configured, String defName) {
        String src = resolveSrcFile(configured, defName);
        if (src == null) {
            log("[" + label + "] 固定图不存在（配置=\"" + (configured == null ? "" : configured)
                    + "\"，默认 zzz/" + defName + "），保持原上传: " + origFile);
            return null;
        }
        if (origFile != null && origFile.equals(src)) { log("[" + label + "] 上传的就是固定图，跳过"); return src; }
        try {
            java.lang.reflect.Field f = req.getClass().getField("filePath");
            f.set(req, src);
            File sf = new File(src);
            log("[" + label + "] BDH cmd=" + cmd + " 固定图替换上传文件: " + origFile + " -> " + src
                    + " (" + sf.length() + " B, " + jpegDims(sf) + ")");
            return src;
        } catch (Throwable t) {
            log("[" + label + "] 改 filePath 失败: " + t);
            return null;
        }
    }

    /** configured 为空 → zzz/<defName>；绝对路径直接用；否则当 zzz 下文件名。 */
    private static String resolveSrcFile(String configured, String defName) {
        try {
            String p = configured == null ? "" : configured.trim();
            File f;
            if (p.isEmpty()) f = StorageHelper.getZzzFile(null, defName);
            else if (p.startsWith("/")) f = new File(p);
            else f = StorageHelper.getZzzFile(null, p);
            if (f.isFile() && f.length() > 0) return f.getAbsolutePath();
        } catch (Throwable t) {
            log("resolveSrcFile 异常: " + t);
        }
        return null;
    }

    private static String resolveSrcPath() {
        return resolveSrcFile(ConfigManager.getSetHeaderAvatarSrc(), SRC_PNG);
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

    /** 读 PNG / JPEG 的宽高 {w,h}；读不到返回 null。 */
    private static int[] imageDims(File f) {
        try {
            byte[] h = new byte[32];
            java.io.FileInputStream in = new java.io.FileInputStream(f);
            int n;
            try { n = in.read(h); } finally { try { in.close(); } catch (Throwable ignored) {} }
            if (n >= 24 && (h[0] & 0xFF) == 0x89 && h[1] == 'P') {
                int w = ((h[16] & 0xFF) << 24) | ((h[17] & 0xFF) << 16) | ((h[18] & 0xFF) << 8) | (h[19] & 0xFF);
                int hh = ((h[20] & 0xFF) << 24) | ((h[21] & 0xFF) << 16) | ((h[22] & 0xFF) << 8) | (h[23] & 0xFF);
                return new int[] { w, hh };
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
                        return new int[] { w, hh };
                    }
                    i += 2 + len;
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    /** 读 PNG / JPEG 的宽高（读不到返回 "?"）。 */
    private static String jpegDims(File f) {
        int[] d = imageDims(f);
        return d == null ? "?" : d[0] + "x" + d[1];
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
