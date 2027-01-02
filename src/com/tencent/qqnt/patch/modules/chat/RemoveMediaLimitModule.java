package com.tencent.qqnt.patch.modules.chat;

import com.tencent.qqnt.patch.IPatchModule;

/**
 * 移除媒体选择数量限制（移植自 TCQT RemoveMediaLimit）。
 * 相册/空间选择器的「还能再选」判断恒 true；空间上传数量配置取大值。
 */
public class RemoveMediaLimitModule implements IPatchModule {

    public static final String FEATURE_ID = "remove_media_limit";
    private static final int MEDIA_MAX = 114514;

    @Override
    public String getId() {
        return FEATURE_ID;
    }

    @Override
    public String getName() {
        return "移除媒体选择数量限制";
    }

    @Override
    public String getCategory() {
        return CATEGORY_CHAT;
    }

    @Override
    public String getSubName() {
        return "移除聊天相册 20 张 / 空间相册 50 张的选择上限";
    }

    @Override
    public boolean defaultEnabled() {
        return false;
    }

    /**
     * QzoneConfig.getConfig(String,String,int) 的钩子：命中 PublishMood/MoodPhotoMaxNum 时返回大值，否则 -1 放行。
     */
    public static int onQzoneConfig(String key1, String key2) {
        if ("PublishMood".equals(key1) && "MoodPhotoMaxNum".equals(key2)) {
            return MEDIA_MAX;
        }
        return -1;
    }
}
