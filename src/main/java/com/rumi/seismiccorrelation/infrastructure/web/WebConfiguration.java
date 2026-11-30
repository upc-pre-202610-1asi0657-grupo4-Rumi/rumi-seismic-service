package com.rumi.seismiccorrelation.infrastructure.web;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

/**
 * Resolves the parameters annotated with {@link CurrentGatewayUser} from the gateway headers.
 */
@Configuration
public class WebConfiguration implements WebMvcConfigurer {

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new HandlerMethodArgumentResolver() {
            @Override
            public boolean supportsParameter(MethodParameter parameter) {
                return parameter.hasParameterAnnotation(CurrentGatewayUser.class)
                        && GatewayUser.class.equals(parameter.getParameterType());
            }

            @Override
            public GatewayUser resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
                                               NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
                return GatewayUser.from(webRequest.getHeader(GatewayUser.USER_ID_HEADER),
                        webRequest.getHeader(GatewayUser.ROLE_HEADER),
                        webRequest.getHeader(GatewayUser.BUILDING_IDS_HEADER));
            }
        });
    }
}
