package com.tencent.qqnt.patch.modules.misc;

import com.tencent.qqnt.patch.util.PLog;
import com.tencent.qqnt.patch.util.StorageHelper;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * SSO 抓包（调试用）：把 QQ 发出的 ToServiceMsg 的 cmd + payload 十六进制落盘到 zzz/sso.log。
 *
 * 挂钩点（rule INSERT_BEFORE，全部 try/catch 不抛）：
 *   com.tencent.qphone.base.remote.ToServiceMsg.setServiceCmd(String)  —— 记 cmd
 *   com.tencent.qphone.base.remote.ToServiceMsg.putWupBuffer(byte[])   —— 记 payload（此时 this 上已有 cmd）
 * 用途：QQ 的 OIDB（如 OidbSvc.0xdfa_0 设个性头像）走 MSF 长链，HTTP 抓包看不到，这里能看到真实参数。
 *
 * 只写文本、不动逻辑；由开关 sso_spy 控制（默认关）。
 */
public final class SsoSpyHelper {

    private static final String TAG = "SsoSpy";
    private static final String LOG_FILE = "sso.log";
    /**
     * 前缀过滤。null = 全记（v14：头像上传走 PicUp.DataUp / LongConn.OffPicUp / ImgStore.* 这类 cmd，
     * 之前的白名单把它们滤掉了 —— 现在留空全录，靠文件大小上限兜底）。
     */
    private static final String[] FILTER = null;
    /** 每条 payload 最多写多少字节（十六进制） */
    private static final int MAX_BYTES = 512;

    private static final SimpleDateFormat FMT = new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US);

    private SsoSpyHelper() {}

    public static void onSetCmd(Object msg, String cmd) {
        try {
            if (msg == null || cmd == null) return;
            if (!want(cmd)) return;
            writeLine(FMT.format(new Date()) + " CMD " + cmd + " (" + msg.getClass().getSimpleName() + ")");
        } catch (Throwable t) {
            PLog.d(TAG, "onSetCmd: " + t);
        }
    }

    public static void onPutBuffer(Object msg, byte[] buf) {
        try {
            if (msg == null) return;
            String cmd = "";
            try {
                cmd = (String) msg.getClass().getMethod("getServiceCmd").invoke(msg);
            } catch (Throwable ignored) {}
            if (cmd == null) cmd = "";
            if (!want(cmd)) return;
            StringBuilder sb = new StringBuilder();
            sb.append(FMT.format(new Date())).append(" BUF ").append(cmd)
                    .append(" len=").append(buf == null ? -1 : buf.length);
            if (buf != null) {
                int n = Math.min(buf.length, MAX_BYTES);
                sb.append(" hex=");
                for (int i = 0; i < n; i++) {
                    int v = buf[i] & 0xFF;
                    if (v < 0x10) sb.append('0');
                    sb.append(Integer.toHexString(v));
                }
                if (buf.length > n) sb.append("...(truncated)");
            }
            writeLine(sb.toString());
        } catch (Throwable t) {
            PLog.d(TAG, "onPutBuffer: " + t);
        }
    }

    /**
     * BDH 上传（v15）：头像上传走 native kernel 的 BDH 通道（不是 ToServiceMsg/MSF SSO），
     * 这里挂在 IKernelBdhUploadService$CppProxy.uploadFile(BdhUploadReq, cb) 上，
     * 反射读 BdhUploadReq 的 commandId / filePath / uuid / bizInfo / extInfo / upKey。
     */
    public static void onBdhUpload(Object req) {
        try {
            if (req == null) return;
            StringBuilder sb = new StringBuilder();
            sb.append(FMT.format(new Date())).append(" BDH uploadFile");
            sb.append(" cmd=").append(String.valueOf(call(req, "getCommandId")));
            sb.append(" file=").append(String.valueOf(call(req, "getFilePath")));
            sb.append(" uuid=").append(String.valueOf(call(req, "getUuid")));
            sb.append(" prio=").append(String.valueOf(call(req, "getPriority")));
            sb.append(" to=").append(String.valueOf(call(req, "getUploadTimeout")));
            sb.append(" upKey=").append(hex((byte[]) call(req, "getUpKey"), 128));
            sb.append(" biz=").append(hex((byte[]) call(req, "getBizInfo"), 512));
            sb.append(" ext=").append(hex((byte[]) call(req, "getExtInfo"), 256));
            writeLine(sb.toString());
        } catch (Throwable t) {
            PLog.d(TAG, "onBdhUpload: " + t);
        }
    }

    /** IKernelProfileService$CppProxy.setHeader(String path, cb)：设置头像入口 */
    public static void onSetHeader(Object path) {
        try {
            writeLine(FMT.format(new Date()) + " PROF setHeader path=" + String.valueOf(path));
        } catch (Throwable t) {
            PLog.d(TAG, "onSetHeader: " + t);
        }
    }

    /** IKernelProfileService$CppProxy.updateProfileData(String callFrom, byte[] pb, cb) */
    public static void onUpdateProfileData(Object callFrom, Object pb) {
        try {
            writeLine(FMT.format(new Date()) + " PROF updateProfileData from=" + String.valueOf(callFrom)
                    + " len=" + (pb instanceof byte[] ? ((byte[]) pb).length : -1)
                    + " hex=" + hex(pb instanceof byte[] ? (byte[]) pb : null, 512));
        } catch (Throwable t) {
            PLog.d(TAG, "onUpdateProfileData: " + t);
        }
    }

    private static Object call(Object o, String name) {
        try {
            return o.getClass().getMethod(name).invoke(o);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String hex(byte[] b, int max) {
        if (b == null) return "null";
        StringBuilder sb = new StringBuilder();
        int n = Math.min(b.length, max);
        for (int i = 0; i < n; i++) {
            int v = b[i] & 0xFF;
            if (v < 0x10) sb.append('0');
            sb.append(Integer.toHexString(v));
        }
        if (b.length > n) sb.append("...(truncated)");
        return sb.toString();
    }

    private static boolean want(String cmd) {
        if (cmd == null || cmd.isEmpty()) return false;
        if (FILTER == null) return true;
        for (String k : FILTER) {
            if (cmd.contains(k)) return true;
        }
        return false;
    }

    private static final long MAX_LOG_BYTES = 40L * 1024 * 1024;

    private static synchronized void writeLine(String line) {
        FileOutputStream fos = null;
        OutputStreamWriter w = null;
        try {
            File f = StorageHelper.getZzzFile(null, LOG_FILE);
            if (f.length() > MAX_LOG_BYTES) return;
            fos = new FileOutputStream(f, true);
            w = new OutputStreamWriter(fos, StandardCharsets.UTF_8);
            w.write(line);
            w.write('\n');
            w.flush();
        } catch (Throwable ignored) {
        } finally {
            try { if (w != null) w.close(); } catch (Throwable ignored) {}
            try { if (fos != null) fos.close(); } catch (Throwable ignored) {}
        }
    }
}
