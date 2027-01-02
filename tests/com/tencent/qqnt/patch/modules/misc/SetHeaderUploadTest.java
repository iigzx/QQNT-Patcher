package com.tencent.qqnt.patch.modules.misc;

/** Offline regression test: 从 BDH cmd=3000 的 bizInfo 里分辨 群头像 / 群封面（sub_cmd），以及群封面 clip_info 补齐。 */
public class SetHeaderUploadTest {

    // 2027-01-02 19:51 实测：群头像（sub_cmd=1）、group 封面（sub_cmd=0，clip_info 空 → 失败那次）
    private static final String BIZ_AVATAR = "086510f9f7b4f5031a040801120028033000";
    private static final String BIZ_COVER_EMPTY_CLIP = "086510f9f7b4f5031a040800120028033000";
    // 2027-01-02 17:27 实测（群封面，带 clip_info=0,235,1080,845 → 成功那次）
    private static final String BIZ_COVER_WITH_CLIP = "086510f9f7b4f5031a0f0800120b080010eb0118b80820cd0628033000";
    // BIZ_COVER_EMPTY_CLIP + 804x804 固定图补 clip 后的期望值（clip=0,175,804,629）
    private static final String BIZ_COVER_PATCHED = "086510f9f7b4f5031a0f0800120b080010af0118a40620f50428033000";

    public static void main(String[] args) {
        assertEquals(1, SetHeaderUploadHelper.parseGroupSubCmd(hex(BIZ_AVATAR)), "群头像 sub_cmd");
        assertEquals(0, SetHeaderUploadHelper.parseGroupSubCmd(hex(BIZ_COVER_WITH_CLIP)), "群封面 sub_cmd");
        assertEquals(-1, SetHeaderUploadHelper.parseGroupSubCmd(null), "null biz");
        assertEquals(-1, SetHeaderUploadHelper.parseGroupSubCmd(new byte[0]), "empty biz");

        // 群封面居中裁剪框：方形 804x804 → 按 1080:610 裁 454 高
        assertRect(new int[] { 0, 175, 804, 629 }, SetHeaderUploadHelper.coverClipRect(804, 804), "804x804");
        assertRect(new int[] { 0, 0, 1080, 610 }, SetHeaderUploadHelper.coverClipRect(1080, 610), "1080x610 原样");
        assertRect(new int[] { 0, 235, 1080, 845 }, SetHeaderUploadHelper.coverClipRect(1080, 1080), "1080x1080");
        assertRect(new int[] { 229, 0, 3770, 2000 }, SetHeaderUploadHelper.coverClipRect(4000, 2000), "4000x2000 裁宽");
        assertRect(null, SetHeaderUploadHelper.coverClipRect(0, 0), "无效尺寸");

        // 只有「sub_cmd=0 + clip 空」才补
        assertEquals(null, SetHeaderUploadHelper.patchGroupCoverClip(hex(BIZ_AVATAR), 804, 804), "群头像不补 clip");
        assertEquals(null, SetHeaderUploadHelper.patchGroupCoverClip(hex(BIZ_COVER_WITH_CLIP), 804, 804), "已有 clip 不动");
        assertEquals(null, SetHeaderUploadHelper.patchGroupCoverClip(null, 804, 804), "null biz");
        assertEquals(null, SetHeaderUploadHelper.patchGroupCoverClip(hex(BIZ_COVER_EMPTY_CLIP), 0, 0), "尺寸拿不到不补");

        byte[] patched = SetHeaderUploadHelper.patchGroupCoverClip(hex(BIZ_COVER_EMPTY_CLIP), 804, 804);
        assertTrue(patched != null, "封面 clip 空应补");
        assertEquals(BIZ_COVER_PATCHED, hexStr(patched), "补 clip 后的 biz 字节");
        assertEquals(0, SetHeaderUploadHelper.parseGroupSubCmd(patched), "补完 sub_cmd 还是 0");

        System.out.println("PASS: SetHeaderUploadTest (all scenarios passed)");
    }

    private static byte[] hex(String s) {
        byte[] out = new byte[s.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(s.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }

    private static String hexStr(byte[] b) {
        StringBuilder sb = new StringBuilder(b.length * 2);
        for (byte x : b) sb.append(Character.forDigit((x >> 4) & 0xF, 16)).append(Character.forDigit(x & 0xF, 16));
        return sb.toString();
    }

    private static void assertRect(int[] expected, int[] actual, String msg) {
        if (expected == null) {
            assertTrue(actual == null, msg + " 应为 null");
            return;
        }
        assertTrue(actual != null, msg + " 不应为 null");
        assertEquals(expected.length, actual.length, msg + " 长度");
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], actual[i], msg + " [" + i + "]");
        }
    }

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) throw new AssertionError("ASSERT FAILED: " + msg);
    }

    private static void assertEquals(Object expected, Object actual, String msg) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError("ASSERT FAILED: " + msg + " (expected=" + expected + ", actual=" + actual + ")");
        }
    }

    private static void assertEquals(int expected, int actual, String msg) {
        if (expected != actual) throw new AssertionError("ASSERT FAILED: " + msg + " (expected=" + expected + ", actual=" + actual + ")");
    }
}
