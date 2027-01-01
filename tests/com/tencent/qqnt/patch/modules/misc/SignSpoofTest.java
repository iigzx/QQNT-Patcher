package com.tencent.qqnt.patch.modules.misc;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.AssetManager;
import android.content.res.Resources;

import com.tencent.qqnt.patch.AppContext;
import com.tencent.qqnt.patch.config.ConfigManager;
import com.tencent.qqnt.patch.config.FeatureConfig;

import java.security.MessageDigest;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Offline regression test for sign spoof (share_sign_spoof). */
public class SignSpoofTest {

    private static SharedPreferences sPrefs;

    public static void main(String[] args) throws Exception {
        MockContext ctx = new MockContext();
        sPrefs = ctx.getOrCreatePrefs("zzz_patcher_config");
        AppContext.init(ctx);
        FeatureConfig.ensureLoaded();

        testBuiltInMap();
        testDisabledReturnsNull();
        testEnabledShareSign();
        testCustomMapOverridesBuiltIn();
        testAuthSignComposition();

        System.out.println("PASS: SignSpoofTest (all scenarios passed)");
    }

    private static void reset() {
        sPrefs.edit().clear().commit();
        ConfigManager.setString("zzz_sign_spoof_map", "");
        ConfigManager.setModuleEnabled(SignSpoofModule.FEATURE_ID, false);
    }

    private static void testBuiltInMap() {
        Map<String, String> m = SignSpoofModule.getBuiltInMap();
        assertEquals(7, m.size(), "built-in map size");
        assertEquals("7194d531cbe7960a22007b9f6bdaa38b", m.get("tv.danmaku.bili"), "bilibili md5");
        assertTrue(SignSpoofModule.lookupSignMd5("tv.danmaku.bili") != null, "lookup built-in");
    }

    private static void testDisabledReturnsNull() {
        reset();
        assertTrue(SignSpoofModule.onShareSign("tv.danmaku.bili") == null, "disabled -> share null");
        assertTrue(SignSpoofModule.onAuthSign("tv.danmaku.bili") == null, "disabled -> auth null");
    }

    private static void testEnabledShareSign() {
        reset();
        ConfigManager.setModuleEnabled(SignSpoofModule.FEATURE_ID, true);
        assertEquals("7194d531cbe7960a22007b9f6bdaa38b",
                SignSpoofModule.onShareSign("tv.danmaku.bili"), "enabled -> built-in md5");
        assertTrue(SignSpoofModule.onShareSign("com.example.unknown") == null, "unknown pkg -> null");
        assertTrue(SignSpoofModule.onShareSign(null) == null, "null pkg -> null");
        assertTrue(SignSpoofModule.onShareSign("") == null, "empty pkg -> null");
    }

    private static void testCustomMapOverridesBuiltIn() {
        reset();
        ConfigManager.setModuleEnabled(SignSpoofModule.FEATURE_ID, true);
        ConfigManager.setString("zzz_sign_spoof_map",
                "com.example.custom, ABCDEF0123456789ABCDEF0123456789\n"
                        + "tv.danmaku.bili, 00000000000000000000000000000000\n");
        assertEquals("abcdef0123456789abcdef0123456789",
                SignSpoofModule.onShareSign("com.example.custom"), "custom pkg md5 (lowercased)");
        assertEquals("00000000000000000000000000000000",
                SignSpoofModule.onShareSign("tv.danmaku.bili"), "custom overrides built-in");
        assertTrue(SignSpoofModule.onShareSign("com.zhihu.android") != null, "non-overridden built-in still works");
    }

    private static void testAuthSignComposition() throws Exception {
        reset();
        ConfigManager.setModuleEnabled(SignSpoofModule.FEATURE_ID, true);
        String[] out = SignSpoofModule.onAuthSign("tv.danmaku.bili");
        assertTrue(out != null && out.length == 3, "auth -> 3 elements");
        String md5 = "7194d531cbe7960a22007b9f6bdaa38b";
        assertEquals(md5, out[0], "auth[0] = md5");
        assertTrue(out[2].matches("\\d+"), "auth[2] = unix seconds");
        String expected = md5Hex("tv.danmaku.bili" + "_" + md5 + "_" + out[2]).toUpperCase();
        assertEquals(expected, out[1], "auth[1] = MD5(pkg_md5_ts) uppercase hex");
    }

    private static String md5Hex(String s) throws Exception {
        MessageDigest md = MessageDigest.getInstance("MD5");
        byte[] d = md.digest(s.getBytes("UTF-8"));
        StringBuilder sb = new StringBuilder();
        for (byte b : d) sb.append(String.format("%02x", b));
        return sb.toString();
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
        if (expected != actual) {
            throw new AssertionError("ASSERT FAILED: " + msg + " (expected=" + expected + ", actual=" + actual + ")");
        }
    }

    private static final class MockContext extends Context {
        private final Map<String, Prefs> prefs = new ConcurrentHashMap<>();

        Prefs getOrCreatePrefs(String name) {
            return prefs.computeIfAbsent(name, k -> new Prefs());
        }

        @Override public Context getApplicationContext() { return this; }
        @Override public String getPackageName() { return "com.tencent.mobileqq"; }
        @Override public ClassLoader getClassLoader() { return MockContext.class.getClassLoader(); }
        @Override public AssetManager getAssets() { return null; }
        @Override public Resources getResources() { return null; }
        @Override public SharedPreferences getSharedPreferences(String name, int mode) { return getOrCreatePrefs(name); }
    }

    private static final class Prefs implements SharedPreferences {
        private final Map<String, Object> map = new ConcurrentHashMap<>();

        @Override public Map<String, ?> getAll() { return new HashMap<>(map); }
        @Override public String getString(String key, String defValue) {
            Object v = map.get(key);
            return (v instanceof String) ? (String) v : defValue;
        }
        @Override @SuppressWarnings("unchecked")
        public Set<String> getStringSet(String key, Set<String> defValues) {
            Object v = map.get(key);
            return (v instanceof Set) ? (Set<String>) v : defValues;
        }
        @Override public int getInt(String key, int defValue) {
            Object v = map.get(key);
            return (v instanceof Integer) ? (Integer) v : defValue;
        }
        @Override public long getLong(String key, long defValue) {
            Object v = map.get(key);
            return (v instanceof Long) ? (Long) v : defValue;
        }
        @Override public float getFloat(String key, float defValue) {
            Object v = map.get(key);
            return (v instanceof Float) ? (Float) v : defValue;
        }
        @Override public boolean getBoolean(String key, boolean defValue) {
            Object v = map.get(key);
            return (v instanceof Boolean) ? (Boolean) v : defValue;
        }
        @Override public boolean contains(String key) { return map.containsKey(key); }
        @Override public Editor edit() { return new EditorImpl(); }
        @Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {}
        @Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {}

        private final class EditorImpl implements Editor {
            private final Map<String, Object> pending = new HashMap<>();
            private final Set<String> removals = new HashSet<>();
            private boolean clear = false;

            @Override public Editor putString(String k, String v) { pending.put(k, v); return this; }
            @Override public Editor putStringSet(String k, Set<String> v) { pending.put(k, v); return this; }
            @Override public Editor putInt(String k, int v) { pending.put(k, v); return this; }
            @Override public Editor putLong(String k, long v) { pending.put(k, v); return this; }
            @Override public Editor putFloat(String k, float v) { pending.put(k, v); return this; }
            @Override public Editor putBoolean(String k, boolean v) { pending.put(k, v); return this; }
            @Override public Editor remove(String k) { removals.add(k); return this; }
            @Override public Editor clear() { clear = true; return this; }
            @Override public boolean commit() { apply(); return true; }
            @Override public void apply() {
                if (clear) map.clear();
                for (String k : removals) map.remove(k);
                for (Map.Entry<String, Object> e : pending.entrySet()) {
                    if (e.getValue() == null) map.remove(e.getKey());
                    else map.put(e.getKey(), e.getValue());
                }
            }
        }
    }
}
