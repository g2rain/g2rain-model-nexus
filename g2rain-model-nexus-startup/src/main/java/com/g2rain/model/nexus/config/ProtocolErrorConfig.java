package com.g2rain.model.nexus.config;

import com.g2rain.common.exception.ExceptionProcessor;
import com.g2rain.model.nexus.exception.OpenAiErrorRenderer;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 注册协议错误渲染器，并启用其路径配置。
 *
 * @author alpha
 * @since 2026/12/7
 */
@Configuration
@EnableConfigurationProperties({ModelNexusWebProperties.class, UpstreamProperties.class})
public class ProtocolErrorConfig {

    /**
     * @param exceptionProcessor 本地化并组装 {@code Result}
     * @param properties         协议错误路径
     * @return OpenAI 错误渲染器
     */
    @Bean
    public OpenAiErrorRenderer openAiErrorRenderer(ExceptionProcessor exceptionProcessor,
                                                   ModelNexusWebProperties properties) {
        return new OpenAiErrorRenderer(exceptionProcessor, properties);
    }
}
