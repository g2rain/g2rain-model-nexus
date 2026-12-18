package com.g2rain.model.nexus.enums;

import com.g2rain.common.utils.Strings;
import com.g2rain.model.nexus.support.SupportConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.StringJoiner;

/**
 * 模型多模态能力。
 *
 * @author alpha
 * @since 2026/12/17
 */
@Schema(description = "模型多模态能力")
public enum ModelCapability {

    @Schema(description = "图片输入")
    VISION("vision"),

    @Schema(description = "视频输入")
    VIDEO("video");

    /**
     * {@link SupportConstants#HEADER_REQUIRE} 取值中多个能力的分隔符。
     */
    private static final String REQUIRE_DELIMITER = ",";

    private final String code;

    ModelCapability(String code) {
        this.code = code;
    }

    /**
     * @return 协议侧小写能力码
     */
    public String code() {
        return code;
    }

    /**
     * 按协议 code 解析能力（忽略大小写）；空白或无法识别返回 null。
     *
     * @param raw 原始能力字符串
     * @return 匹配的枚举，或 null
     */
    public static @Nullable ModelCapability ofCode(@Nullable String raw) {
        if (Strings.isBlank(raw)) {
            return null;
        }
        String key = Strings.trim(raw);
        return Arrays.stream(values()).filter(capability ->
            Strings.equalsIgnoreCase(capability.code, key)
        ).findFirst().orElse(null);
    }

    /**
     * 解析 {@link SupportConstants#HEADER_REQUIRE} 取值（逗号分隔）；未知项忽略，去重保序。
     *
     * @param raw 请求头原始值
     * @return 能力列表；空白时为空列表
     */
    public static List<ModelCapability> parseRequire(@Nullable String raw) {
        if (Strings.isBlank(raw)) {
            return List.of();
        }

        List<ModelCapability> list = new ArrayList<>();
        String[] tokens = raw.split(REQUIRE_DELIMITER);
        for (String token : tokens) {
            ModelCapability capability = ofCode(token);
            if (Objects.nonNull(capability) && !list.contains(capability)) {
                list.add(capability);
            }
        }
        return list;
    }

    /**
     * 能力列表 → {@link SupportConstants#HEADER_REQUIRE} 取值，与 {@link #parseRequire} 对称。
     * <p>例：{@code [VISION, VIDEO]} → {@code "vision,video"}。</p>
     *
     * @param capabilities 能力列表；不能为空
     * @return 逗号分隔的能力码
     */
    public static String joinRequire(List<ModelCapability> capabilities) {
        StringJoiner joiner = new StringJoiner(REQUIRE_DELIMITER);
        for (ModelCapability capability : capabilities) {
            joiner.add(capability.code);
        }
        return joiner.toString();
    }
}
