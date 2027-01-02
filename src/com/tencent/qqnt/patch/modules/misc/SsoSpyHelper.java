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
 * SSO 抓包（诊断用）：把 QQ 发出的请求（cmd + payload 十六进制）落盘到 zzz/sso.log。
 *
 * 挂钩点（rule INSERT_BEFORE，全部 try/catch 不抛）：
 *   ToServiceMsg.setServiceCmd(String)                 —— 记 cmd
 *   ToServiceMsg.putWupBuffer(byte[])                  —— 记 payload（此时 this 上已有 cmd）
 *   IKernelBdhUploadService$CppProxy.uploadFile(req)   —— BDH 上传（头像走这条）
 *   IKernelProfileService$CppProxy.setHeader(path)     —— 设头像
 *   IKernelProfileService$CppProxy.updateProfileData() —— 改资料
 * 用途：QQ 的 OIDB 走 MSF 长链、头像上传走 native BDH，HTTP 抓包（ProxyPin）都看不到，这里能拿到真实参数。
 *
 * 只写文本、不动逻辑；由开关 sso_spy 控制（默认关）。
 */
public final class SsoSpyHelper {

    private static final String TAG = "SsoSpy";
    private static final String LOG_FILE = "sso.log";
    /**
     * 命令白名单：null = 全记（不留过滤）。头像上传/设头像的 cmd 名不在任何固定前缀里
     * （PicUp.DataUp / LongConn.OffPicUp / ImgStore.* / OidbSvc.* 都有），留空全录靠 MAX_LOG_BYTES 兜底。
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
     * BDH 上传：头像上传走 native kernel 的 BDH 通道（不经过 ToServiceMsg/MSF SSO），
     * 挂在 IKernelBdhUploadService$CppProxy.uploadFile(BdhUploadReq, cb) 上，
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

    /**
     * 群头像 / 群封面上传响应：挂在 troop/helper/a.d(FileMsg, GroupFace$UploadRsp, TroopUploadingThread$b) 之前，
     * 记服务端回来的 err_code / err_msg / result / seq / file_name（反射 PB 字段再调 get()）。
     * 用途：确认「固定图替换后群封面上传到底报什么错」。
     */
    public static void onTroopUploadRsp(Object fileMsg, Object rsp) {
        try {
            if (rsp == null) return;
            // 挂钩点在 troop/helper/a.d 入口，此时 a.d 还没做 mergeFrom(FileMsg.bdhExtendInfo) ⇒ rsp 全是默认值。
            // 这里自己先 merge 一遍（和 a.d 里同一个 mergeFrom 调用，重复 merge 同字节无害），才能读到真实 err_code。
            int merged = -1;
            try {
                if (fileMsg != null) {
                    java.lang.reflect.Field extF = fileMsg.getClass().getField("bdhExtendInfo");
                    Object ext = extF.get(fileMsg);
                    if (ext instanceof byte[] && ((byte[]) ext).length > 0) {
                        rsp.getClass().getMethod("mergeFrom", byte[].class).invoke(rsp, (Object) ext);
                        merged = ((byte[]) ext).length;
                    } else {
                        merged = 0;
                    }
                }
            } catch (Throwable t) {
                PLog.d(TAG, "onTroopUploadRsp merge: " + t);
            }
            StringBuilder sb = new StringBuilder();
            sb.append(FMT.format(new Date())).append(" TROOP uploadRsp");
            sb.append(" ext_len=").append(merged);
            sb.append(" err_code=").append(pbGet(rsp, "err_code"));
            sb.append(" err_msg=").append(pbGet(rsp, "err_msg"));
            sb.append(" result=").append(pbGet(rsp, "result"));
            sb.append(" seq=").append(pbGet(rsp, "seq"));
            sb.append(" file_name=").append(pbGet(rsp, "file_name"));
            writeLine(sb.toString());
        } catch (Throwable t) {
            PLog.d(TAG, "onTroopUploadRsp: " + t);
        }
    }

    private static String pbGet(Object rsp, String field) {
        try {
            java.lang.reflect.Field f = rsp.getClass().getField(field);
            Object v = f.get(rsp);
            if (v == null) return "null";
            Object r = v.getClass().getMethod("get").invoke(v);
            return String.valueOf(r);
        } catch (Throwable t) {
            return "?";
        }
    }

    /** 日志文件上限：超过就停止写入（不再追加，也不清空），防止长期开着把存储写满。 */
    private static final long MAX_LOG_BYTES = 16L * 1024 * 1024;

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
