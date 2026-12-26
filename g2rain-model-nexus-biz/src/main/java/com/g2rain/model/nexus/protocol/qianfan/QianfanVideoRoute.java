package com.g2rain.model.nexus.protocol.qianfan;


import org.jspecify.annotations.Nullable;

import java.util.Locale;

/**
 * 千帆视频模型系列：各系列的提交 / 查询路径与参考图角色不同，按模型名前缀选择。
 *
 * @author alpha
 * @since 2026/12/26
 */
enum QianfanVideoRoute {

    /**
     * 蒸汽机：图生视频，图片不区分角色。
     */
    MUSESTEAMER("musesteamer-", "/video/generations", "/video/generations", null, null, true),

    /**
     * ERNIE-Wizshot-ME-2.0：图片统一作为分镜图。
     */
    WIZSHOT_ME_2("ernie-wizshot-me-2.0", "/v2/mm/ernie", "/v2/mm/ernie/tasks", "shot_image", "shot_image", true),

    /**
     * ERNIE-Wizshot-R1：参考素材生视频，图片不区分角色，在提示词中以「图片 1」指代。
     */
    WIZSHOT_R1("ernie-wizshot-r1", "/v2/mm/ernie", "/v2/mm/ernie/tasks", null, null, true),

    /**
     * Qianfan-Video-V4：文生视频、首帧图生视频、参考图生视频。
     */
    QIANFAN_VIDEO_V4("qianfan-video-v4", "/beta/video/generations/qianfan-video/m-series",
        "/beta/video/generations/qianfan-video/m-series", "first_frame", "reference_image", false);

    private final String modelPrefix;

    private final String submitPath;

    private final String queryPath;

    private final @Nullable String firstFrameRole;

    private final @Nullable String referenceRole;

    private final boolean imageRequired;

    QianfanVideoRoute(String modelPrefix, String submitPath, String queryPath,
                      @Nullable String firstFrameRole, @Nullable String referenceRole, boolean imageRequired) {
        this.modelPrefix = modelPrefix;
        this.submitPath = submitPath;
        this.queryPath = queryPath;
        this.firstFrameRole = firstFrameRole;
        this.referenceRole = referenceRole;
        this.imageRequired = imageRequired;
    }

    /**
     * 按模型名前缀（忽略大小写）匹配系列。
     *
     * @param modelName 目录中的模型名
     * @return 匹配的系列；没有则为 {@code null}
     */
    static @Nullable QianfanVideoRoute of(String modelName) {
        String name = modelName.trim().toLowerCase(Locale.ROOT);
        for (QianfanVideoRoute route : values()) {
            if (name.startsWith(route.modelPrefix)) {
                return route;
            }
        }
        return null;
    }

    String submitPath() {
        return submitPath;
    }

    String queryPath() {
        return queryPath;
    }

    @Nullable String firstFrameRole() {
        return firstFrameRole;
    }

    @Nullable String referenceRole() {
        return referenceRole;
    }

    /**
     * 是否必须带参考图（不支持纯文生视频）。
     */
    boolean imageRequired() {
        return imageRequired;
    }
}
