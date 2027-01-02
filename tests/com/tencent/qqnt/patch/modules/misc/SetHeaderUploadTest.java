package com.tencent.qqnt.patch.modules.misc;

/** Offline regression test: 从 BDH cmd=3000 的 bizInfo 里分辨 群头像 / 群封面（sub_cmd）。 */
public class SetHeaderUploadTest {

    public static void main(String[] args) {
        // 2027-01-02 17:27:31 实测（群头像）：sub_cmd=1
        assertEquals(1, SetHeaderUploadHelper.parseGroupSubCmd(hex("086510f9f7b4f5031a040801120028033000")), "群头像 sub_cmd");
        // 2027-01-02 17:27:49 实测（群封面，带 clip_info）：sub_cmd=0
        assertEquals(0, SetHeaderUploadHelper.parseGroupSubCmd(hex("086510f9f7b4f5031a0f0800120b080010eb0118b80820cd0628033000")), "群封面 sub_cmd");
        assertEquals(-1, SetHeaderUploadHelper.parseGroupSubCmd(null), "null biz");
        assertEquals(-1, SetHeaderUploadHelper.parseGroupSubCmd(new byte[0]), "empty biz");
        System.out.println("PASS: SetHeaderUploadTest (all scenarios passed)");
    }

    private static byte[] hex(String s) {
        byte[] out = new byte[s.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(s.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }

    private static void assertEquals(int expected, int actual, String msg) {
        if (expected != actual) throw new AssertionError("ASSERT FAILED: " + msg + " (expected=" + expected + ", actual=" + actual + ")");
    }
}
