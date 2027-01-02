package com.tencent.qqnt.patch.modules.chat;

/** Offline regression test: 详细消息数量 —— 99+ 折叠开关与上限计算。 */
public class DetailedMessageCountTest {

    public static void main(String[] args) {
        // 关闭（detailed=false）：与官方一致，>99 折叠为 99+
        assertEquals("0", DetailedMessageCountModule.formatCount(0, false), "关闭 0");
        assertEquals("99", DetailedMessageCountModule.formatCount(99, false), "关闭 99");
        assertEquals("99+", DetailedMessageCountModule.formatCount(100, false), "关闭 100");
        assertEquals("99+", DetailedMessageCountModule.formatCount(1234, false), "关闭 1234");

        // 开启（detailed=true）：恒为完整数字
        assertEquals("99", DetailedMessageCountModule.formatCount(99, true), "开启 99");
        assertEquals("100", DetailedMessageCountModule.formatCount(100, true), "开启 100");
        assertEquals("1234", DetailedMessageCountModule.formatCount(1234, true), "开启 1234");
        assertEquals("123456", DetailedMessageCountModule.formatCount(123456, true), "开启 123456");

        // 无配置上下文 ⇒ 默认关闭 ⇒ 上限 99
        assertEqualsInt(99, DetailedMessageCountModule.maxCount(), "默认 maxCount");

        System.out.println("PASS: DetailedMessageCountTest (all scenarios passed)");
    }

    private static void assertEquals(String expected, String actual, String msg) {
        if (!expected.equals(actual)) throw new AssertionError("ASSERT FAILED: " + msg + " (expected=" + expected + ", actual=" + actual + ")");
    }

    private static void assertEqualsInt(int expected, int actual, String msg) {
        if (expected != actual) throw new AssertionError("ASSERT FAILED: " + msg + " (expected=" + expected + ", actual=" + actual + ")");
    }
}
