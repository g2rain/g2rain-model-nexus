package com.g2rain.model.nexus.schema;

import com.g2rain.common.utils.Strings;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.annotation.JsonSerialize;

import java.util.Objects;

/**
 * OpenAI Chat Completions 消息内容块（text / image_url / video_url）。
 * <p>
 * JSON 与 OpenAI 一致：{@code {"type":"image_url","image_url":{"url":"…"}}}。
 *
 * @param type 块类型：{@link #TYPE_TEXT} / {@link #TYPE_IMAGE_URL} / {@link #TYPE_VIDEO_URL}
 * @param text 文本内容（仅 text）
 * @param url  媒体地址（仅 image_url / video_url）
 * @author alpha
 * @since 2026/12/17
 */
@JsonSerialize(using = ContentPart.Serializer.class)
public record ContentPart(String type, @Nullable String text, @Nullable String url) {

    /**
     * JSON 字段：块类型。
     */
    public static final String KEY_TYPE = "type";

    /**
     * JSON 字段：文本内容。
     */
    public static final String KEY_TEXT = "text";

    /**
     * JSON 字段：媒体地址。
     */
    public static final String KEY_URL = "url";

    /**
     * 文本块。
     */
    public static final String TYPE_TEXT = "text";

    /**
     * 图片块（OpenAI {@code image_url}）。
     */
    public static final String TYPE_IMAGE_URL = "image_url";

    /**
     * 视频块（兼容接口 {@code video_url}）。
     */
    public static final String TYPE_VIDEO_URL = "video_url";

    /**
     * @param text 文本
     * @return text 内容块
     */
    public static ContentPart text(String text) {
        return new ContentPart(TYPE_TEXT, text, null);
    }

    /**
     * @param url 图片地址（本期仅 data URL）
     * @return image_url 内容块
     */
    public static ContentPart imageUrl(String url) {
        return new ContentPart(TYPE_IMAGE_URL, null, url);
    }

    /**
     * @param url 视频地址
     * @return video_url 内容块
     */
    public static ContentPart videoUrl(String url) {
        return new ContentPart(TYPE_VIDEO_URL, null, url);
    }

    /**
     * 从 JSON 节点解析内容块。
     *
     * @param node 内容块节点
     * @return 内容块；节点为空时返回 null
     */
    public static @Nullable ContentPart fromJson(@Nullable JsonNode node) {
        if (Objects.isNull(node) || node.isNull()) {
            return null;
        }
        String type = textValue(node.get(KEY_TYPE));
        if (TYPE_TEXT.equals(type)) {
            return text(textValue(node.get(KEY_TEXT)));
        }
        if (TYPE_IMAGE_URL.equals(type)) {
            return imageUrl(nestedUrl(node, TYPE_IMAGE_URL));
        }
        if (TYPE_VIDEO_URL.equals(type)) {
            return videoUrl(nestedUrl(node, TYPE_VIDEO_URL));
        }
        return new ContentPart(type, textValue(node.get(KEY_TEXT)), nestedUrl(node, type));
    }

    private static @Nullable String nestedUrl(JsonNode node, String field) {
        JsonNode nested = node.get(field);
        if (Objects.isNull(nested) || nested.isNull()) {
            return null;
        }
        return textValue(nested.get(KEY_URL));
    }

    private static @Nullable String textValue(@Nullable JsonNode node) {
        if (Objects.isNull(node) || node.isNull() || !node.isString()) {
            return null;
        }
        return node.asString();
    }

    /**
     * OpenAI 形态序列化。
     */
    static final class Serializer extends ValueSerializer<ContentPart> {

        @Override
        public void serialize(ContentPart value, JsonGenerator gen, SerializationContext serializers) {
            gen.writeStartObject();
            gen.writeStringProperty(KEY_TYPE, value.type());
            if (TYPE_TEXT.equals(value.type())) {
                if (Objects.nonNull(value.text())) {
                    gen.writeStringProperty(KEY_TEXT, value.text());
                }
            } else if (TYPE_IMAGE_URL.equals(value.type())) {
                writeUrlObject(gen, TYPE_IMAGE_URL, value.url());
            } else if (TYPE_VIDEO_URL.equals(value.type())) {
                writeUrlObject(gen, TYPE_VIDEO_URL, value.url());
            } else if (Strings.isNotBlank(value.text())) {
                gen.writeStringProperty(KEY_TEXT, value.text());
            }
            gen.writeEndObject();
        }

        private static void writeUrlObject(JsonGenerator gen, String field, @Nullable String url) {
            gen.writeObjectPropertyStart(field);
            if (Objects.nonNull(url)) {
                gen.writeStringProperty(KEY_URL, url);
            }
            gen.writeEndObject();
        }
    }
}
