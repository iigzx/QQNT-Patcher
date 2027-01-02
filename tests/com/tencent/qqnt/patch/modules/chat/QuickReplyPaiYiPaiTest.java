package com.tencent.qqnt.patch.modules.chat;

/** Offline regression test: 快捷回拍按 PaiYiPaiHandler 发送方法的形参顺序排实参。 */
public class QuickReplyPaiYiPaiTest {

    public static void main(String[] args) {
        // 9.2.50: D2(II)→(int chatType, String toUin, String friendUin)
        Class<?>[] modern = new Class<?>[]{int.class, String.class, String.class};
        Object[] a = QuickReplyPaiYiPaiModule.buildSendArgs(modern, "111", "222", 1);
        assertEqualsInt(3, a.length, "modern arg count");
        assertEqualsInt(1, ((Integer) a[0]).intValue(), "modern chatType first");
        assertEquals("111", (String) a[1], "modern toUin");
        assertEquals("222", (String) a[2], "modern friendUin");

        // 旧版: (String toUin, String friendUin, int chatType)
        Class<?>[] legacy = new Class<?>[]{String.class, String.class, int.class};
        Object[] b = QuickReplyPaiYiPaiModule.buildSendArgs(legacy, "111", "222", 2);
        assertEqualsInt(3, b.length, "legacy arg count");
        assertEquals("111", (String) b[0], "legacy toUin");
        assertEquals("222", (String) b[1], "legacy friendUin");
        assertEqualsInt(2, ((Integer) b[2]).intValue(), "legacy chatType last");

        System.out.println("PASS: QuickReplyPaiYiPaiTest (all scenarios passed)");
    }

    private static void assertEquals(String expected, String actual, String msg) {
        if (!expected.equals(actual)) throw new AssertionError("ASSERT FAILED: " + msg + " (expected=" + expected + ", actual=" + actual + ")");
    }

    private static void assertEqualsInt(int expected, int actual, String msg) {
        if (expected != actual) throw new AssertionError("ASSERT FAILED: " + msg + " (expected=" + expected + ", actual=" + actual + ")");
    }
}
