package com.tencent.qqnt.patch.modules.misc;

import android.app.Activity;

import com.tencent.qqnt.patch.IPatchModule;
import com.tencent.qqnt.patch.config.ConfigManager;
import com.tencent.qqnt.patch.ui.NativeSettingHelper;
import com.tencent.qqnt.patch.ui.SettingDialogBuilder;
import com.tencent.qqnt.patch.util.ToastHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * 固定原图直传（默认关）。
 * 打开后，换头像/群头像/群封面/资料卡封面时，改用 zzz 下的固定原图上传：
 *   - 个人头像（BDH cmd=90）→ IKernelProfileService.setHeader(源图) 直传（绕开 JPEG 重编码，保留 alpha）；
 *   - 群头像 / 群封面（BDH cmd=3000）→ 把上传请求的 filePath 换成源图（kernel 无群头像 setter）；
 *     群封面固定图要 ≥1080x610（实测 804x804 被服务端拒、1080x1080 成功），偏小会写日志提示；
 *   - 资料卡封面（BDH cmd=21）→ 同法换 filePath。
 * 源图路径可在设置里改（留空用默认名）；日志写 zzz/setheader.log。
 * 实测：个人头像 1080x1080 PNG 493KB 通过（onResult 0），5846x5846 5.49MB 报 1004022。
 */
public class SetHeaderUploadModule implements IPatchModule {

    public static final String FEATURE_ID = "set_header_upload";

    @Override
    public String getId() {
        return FEATURE_ID;
    }

    @Override
    public String getName() {
        return "固定原图直传（setHeader）";
    }

    @Override
    public String getCategory() {
        return CATEGORY_ADVANCED;
    }

    @Override
    public String getSubName() {
        return "换头像/群头像/群封面/资料卡封面时改用固定原图（默认 zzz/set_header.png 等），日志 zzz/setheader.log";
    }

    @Override
    public boolean defaultEnabled() {
        return false;
    }

    @Override
    public boolean hasConfig() {
        return true;
    }

    @Override
    public List<Object> getSubSettingItems(ClassLoader cl, Activity activity, Runnable onRefresh) {
        List<Object> items = new ArrayList<>();
        items.add(NativeSettingHelper.createClickable(
                cl, "  ↳ 固定原图路径", "配置", true, false,
                v -> onConfigClick(activity, onRefresh)
        ));
        return items;
    }

    @Override
    public void onConfigClick(Activity activity, Runnable onSaved) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;

        final SettingDialogBuilder dlg = SettingDialogBuilder.build(activity, "固定原图路径");
        dlg.setSubTitle("留空用默认名（zzz/ 目录）；也可填绝对路径或 zzz 下的文件名");
        dlg.addTip("默认名：头像 set_header.png｜群头像 set_group_avatar.png｜群封面 set_group_cover.png｜资料卡封面 set_profile_cover.png\n"
                + "实测头像 1080×1080 PNG 493KB 通过，5846×5846 会报 1004022 尺寸超限", null);
        dlg.addInput("个人头像（留空 = zzz/set_header.png）", ConfigManager.getSetHeaderAvatarSrc(), true, false, null);
        dlg.addInput("群头像（留空 = zzz/set_group_avatar.png）", ConfigManager.getSetHeaderGroupAvatarSrc(), true, false, null);
        dlg.addInput("群封面（留空 = zzz/set_group_cover.png）", ConfigManager.getSetHeaderGroupCoverSrc(), true, false, null);
        dlg.addInput("资料卡封面（留空 = zzz/set_profile_cover.png）", ConfigManager.getSetHeaderProfileCoverSrc(), true, false, null);
        dlg.setPositiveButton("保存", d -> {
            ConfigManager.setSetHeaderAvatarSrc(dlg.getInputValue(0));
            ConfigManager.setSetHeaderGroupAvatarSrc(dlg.getInputValue(1));
            ConfigManager.setSetHeaderGroupCoverSrc(dlg.getInputValue(2));
            ConfigManager.setSetHeaderProfileCoverSrc(dlg.getInputValue(3));
            d.dismiss();
            ToastHelper.show(activity, "固定原图路径已保存");
            if (onSaved != null) onSaved.run();
        });
        dlg.setNegativeButton("取消", null);
        dlg.show();
    }
}
