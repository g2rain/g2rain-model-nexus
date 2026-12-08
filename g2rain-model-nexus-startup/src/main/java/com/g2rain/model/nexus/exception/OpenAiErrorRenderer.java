package com.g2rain.model.nexus.exception;

import com.g2rain.common.exception.BusinessException;
import com.g2rain.common.exception.ExceptionProcessor;
import com.g2rain.common.exception.protocol.OpenAiErrorBody;
import com.g2rain.common.model.Result;
import com.g2rain.common.utils.Strings;
import com.g2rain.common.web.PrincipalContextHolder;
import com.g2rain.model.nexus.config.ModelNexusWebProperties;
import com.g2rain.model.nexus.protocol.UpstreamException;
import com.g2rain.web.exception.ErrorRenderer;
import com.g2rain.web.exception.RenderedError;
import com.g2rain.web.exception.RequestPathMatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.Ordered;

/**
 * 把协议错误路径（配置项 {@code g2rain.model-nexus.protocol-error-path-patterns}，缺省 {@code /v1/**}）上的业务异常渲染为 OpenAI 错误体。
 *
 * <p>未命中路径时不处理，由缺省渲染器返回平台 {@code Result}。</p>
 *
 * @author alpha
 * @since 2026/12/7
 */
public class OpenAiErrorRenderer implements ErrorRenderer {

    private final ExceptionProcessor exceptionProcessor;

    private final RequestPathMatcher paths;

    /**
     * @param exceptionProcessor 本地化并组装 {@code Result}
     * @param properties         协议错误路径
     */
    public OpenAiErrorRenderer(ExceptionProcessor exceptionProcessor, ModelNexusWebProperties properties) {
        this.exceptionProcessor = exceptionProcessor;
        this.paths = new RequestPathMatcher(properties.getProtocolErrorPathPatterns());
    }

    @Override
    public boolean supports(HttpServletRequest request) {
        return paths.matches(request);
    }

    @Override
    public RenderedError render(BusinessException ex, HttpServletRequest request) {
        Result<Void> localized = exceptionProcessor.process(ex, PrincipalContextHolder.getAcceptLanguage());
        OpenAiErrorBody body = OpenAiErrorBody.of(localized);
        if (ex instanceof UpstreamException upstream && Strings.isNotBlank(upstream.getUpstreamCode())) {
            body = body.withCode(upstream.getUpstreamCode());
        }
        return new RenderedError(ex.getErrorKind().httpStatus(), body);
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
