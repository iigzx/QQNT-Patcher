package com.tencent.qqnt.patch.modules.misc;

/** Offline regression test: 从 BDH cmd=3000 的 bizInfo 里分辨 群头像 / 群封面（sub_cmd），以及群封面固定图尺寸门槛。 */
public class SetHeaderUploadTest {

    // 2027-01-02 19:51 实测：群头像（sub_cmd=1）、group 封面（sub_cmd=0，clip_info 空）
    private static final String BIZ_AVATAR = "086510f9f7b4f5031a040801120028033000";
    private static final String BIZ_COVER_EMPTY_CLIP = "086510f9f7b4f5031a040800120028033000";
    // 2027-01-02 17:27:49 实测（群封面，带 clip_info）
    private static final String BIZ_COVER_WITH_CLIP = "086510f9f7b4f5031a0f0800120b080010eb0118b80820cd0628033000";

    public static void main(String[] args) {
        assertEquals(1, SetHeaderUploadHelper.parseGroupSubCmd(hex(BIZ_AVATAR)), "群头像 sub_cmd");
        assertEquals(0, SetHeaderUploadHelper.parseGroupSubCmd(hex(BIZ_COVER_WITH_CLIP)), "群封面 sub_cmd");
        assertEquals(0, SetHeaderUploadHelper.parseGroupSubCmd(hex(BIZ_COVER_EMPTY_CLIP)), "群封面(空 clip) sub_cmd");
        assertEquals(-1, SetHeaderUploadHelper.parseGroupSubCmd(null), "null biz");
        assertEquals(-1, SetHeaderUploadHelper.parseGroupSubCmd(new byte[0]), "empty biz");

        // 群封面固定图尺寸门槛：实测 804x804 被服务端拒，1080x1080 成功（clip_info 不是门槛）
        assertTrue(SetHeaderUploadHelper.coverSizeTooSmall(804, 804), "804x804 应为偏小");
        assertTrue(!SetHeaderUploadHelper.coverSizeTooSmall(1080, 1080), "1080x1080 应通过");
        assertTrue(!SetHeaderUploadHelper.coverSizeTooSmall(1080, 610), "1080x610 应通过");
        assertTrue(SetHeaderUploadHelper.coverSizeTooSmall(1079, 1080), "宽 1079 偏小");
        assertTrue(SetHeaderUploadHelper.coverSizeTooSmall(1080, 609), "高 609 偏小");
        assertTrue(SetHeaderUploadHelper.coverSizeTooSmall(0, 0), "无效尺寸偏小");
        assertTrue(!SetHeaderUploadHelper.coverSizeTooSmall(2923, 2923), "2923x2923 应通过");

        System.out.println("PASS: SetHeaderUploadTest (all scenarios passed)");
    }

    private static byte[] hex(String s) {
        byte[] out = new byte[s.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(s.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) throw new AssertionError("ASSERT FAILED: " + msg);
    }

    private static void assertEquals(int expected, int actual, String msg) {
        if (expected != actual) throw new AssertionError("ASSERT FAILED: " + msg + " (expected=" + expected + ", actual=" + actual + ")");
    }
}
