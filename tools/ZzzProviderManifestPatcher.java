package com.tencent.qqnt.patcher;

import com.reandroid.arsc.chunk.xml.AndroidManifestBlock;
import com.reandroid.arsc.chunk.xml.ResXmlAttribute;
import com.reandroid.arsc.chunk.xml.ResXmlElement;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * 在 AndroidManifest.xml 的 <application> 里注册 ZzzDocumentsProvider
 * （默认 enabled=false，由「允许三方APP访问私有存储」开关在运行期 setComponentEnabledSetting 启用）。
 *
 * 用法: java ZzzProviderManifestPatcher <orig_apk> <in_manifest|-> <out_manifest>
 *   in_manifest 传 "-" 时直接从原包 zip 里读 AndroidManifest.xml（兼容 IconManifestPatcher 已改过的清单）。
 */
public class ZzzProviderManifestPatcher {

    // AOSP 固定公开属性 ID
    private static final int ATTR_NAME = 0x01010003;
    private static final int ATTR_PERMISSION = 0x01010006;
    private static final int ATTR_ENABLED = 0x0101000e;
    private static final int ATTR_EXPORTED = 0x01010010;
    private static final int ATTR_AUTHORITIES = 0x01010018;
    private static final int ATTR_GRANT_URI_PERMISSIONS = 0x0101001b;

    private static final String PROVIDER_CLASS = "com.tencent.qqnt.patch.util.ZzzDocumentsProvider";
    private static final String PROVIDER_AUTHORITY = "com.tencent.mobileqq.MTDataFilesProvider";
    private static final String DOCUMENTS_ACTION = "android.content.action.DOCUMENTS_PROVIDER";
    private static final String PERMISSION_MANAGE_DOCUMENTS = "android.permission.MANAGE_DOCUMENTS";

    public static void main(String[] args) {
        if (args.length < 3) {
            System.err.println("用法: java ZzzProviderManifestPatcher <orig_apk> <in_manifest|-> <out_manifest>");
            System.exit(1);
        }
        try {
            File origApk = new File(args[0]);
            String inManifest = args[1];
            File outManifest = new File(args[2]);

            AndroidManifestBlock manifest;
            if ("-".equals(inManifest)) {
                try (ZipFile zip = new ZipFile(origApk)) {
                    ZipEntry entry = zip.getEntry("AndroidManifest.xml");
                    if (entry == null) {
                        throw new IllegalStateException("APK 缺少 AndroidManifest.xml");
                    }
                    try (InputStream is = zip.getInputStream(entry)) {
                        manifest = AndroidManifestBlock.load(is);
                    }
                }
            } else {
                try (InputStream is = new FileInputStream(inManifest)) {
                    manifest = AndroidManifestBlock.load(is);
                }
            }

            patchManifest(manifest);

            File parent = outManifest.getParentFile();
            if (parent != null) {
                parent.mkdirs();
            }
            try (OutputStream os = new BufferedOutputStream(new FileOutputStream(outManifest))) {
                manifest.writeBytes(os);
            }
            System.out.println("[ZzzProviderManifestPatcher] OK: 已注册文档提供器 " + PROVIDER_CLASS);
        } catch (Throwable t) {
            System.err.println("[ZzzProviderManifestPatcher] FAIL: " + t.getMessage());
            t.printStackTrace();
            System.exit(1);
        }
    }

    private static void patchManifest(AndroidManifestBlock manifest) {
        ResXmlElement app = manifest.getApplicationElement();
        if (app == null) {
            throw new IllegalStateException("AndroidManifest.xml 缺少 <application> 节点");
        }

        // 幂等：移除可能已经存在的同名 provider
        for (ResXmlElement el : new ArrayList<>(app.listElements("provider"))) {
            ResXmlAttribute nameAttr = el.searchAttributeByName("name");
            if (nameAttr != null && PROVIDER_CLASS.equals(nameAttr.getValueAsString())) {
                el.removeSelf();
            }
        }

        ResXmlElement provider = app.newElement();
        provider.setName("provider");
        provider.getOrCreateAndroidAttribute("name", ATTR_NAME).setValueAsString(PROVIDER_CLASS);
        provider.getOrCreateAndroidAttribute("authorities", ATTR_AUTHORITIES).setValueAsString(PROVIDER_AUTHORITY);
        provider.getOrCreateAndroidAttribute("permission", ATTR_PERMISSION).setValueAsString(PERMISSION_MANAGE_DOCUMENTS);
        provider.getOrCreateAndroidAttribute("exported", ATTR_EXPORTED).setValueAsBoolean(true);
        provider.getOrCreateAndroidAttribute("grantUriPermissions", ATTR_GRANT_URI_PERMISSIONS).setValueAsBoolean(true);
        provider.getOrCreateAndroidAttribute("enabled", ATTR_ENABLED).setValueAsBoolean(false);

        ResXmlElement filter = provider.newElement();
        filter.setName("intent-filter");
        ResXmlElement action = filter.newElement();
        action.setName("action");
        action.getOrCreateAndroidAttribute("name", ATTR_NAME).setValueAsString(DOCUMENTS_ACTION);

        manifest.refresh();
    }
}
