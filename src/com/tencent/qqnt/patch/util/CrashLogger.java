package com.tencent.qqnt.patch.util;

import android.content.Context;

import com.tencent.qqnt.patch.AppContext;

/**
 * 兜底未捕获异常日志：把栈写进 zzz/latest.log（PLog），再交还 QQ 自己的 handler。
 * 目的：QQ 自己的崩溃处理链（QQCrashHandleListener -> qqProcessExit）只写加密 xlog，
 *       logcat / exit-info 都看不到任何栈，只能自己接。
 */
public class CrashLogger implements Thread.UncaughtExceptionHandler {

    private final Thread.UncaughtExceptionHandler mPrev;

    private CrashLogger(Thread.UncaughtExceptionHandler prev) {
        mPrev = prev;
    }

    public static synchronized void install() {
        try {
            Thread.UncaughtExceptionHandler cur = Thread.getDefaultUncaughtExceptionHandler();
            if (cur instanceof CrashLogger) return;
            CrashLogger h = new CrashLogger(cur);
            Thread.setDefaultUncaughtExceptionHandler(h);
            PLog.i("Crash", "已挂载未捕获异常日志钩子 (prev="
                    + (cur == null ? "null" : cur.getClass().getName()) + ")");
        } catch (Throwable t) {
            PLog.w("Crash", "安装崩溃日志钩子失败: " + t.getMessage());
        }
    }

    @Override
    public void uncaughtException(Thread t, Throwable e) {
        try {
            PLog.e("Crash", "未捕获异常 thread=" + (t != null ? t.getName() : "?") + " ex=" + e, e);
            Context ctx = AppContext.get();
            if (ctx != null) {
                PLog.dumpToFile(ctx);
            }
        } catch (Throwable ignored) {}
        if (mPrev != null) {
            mPrev.uncaughtException(t, e);
        }
    }
}
