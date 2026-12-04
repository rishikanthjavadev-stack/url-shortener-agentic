package com.rishi.shortener.common;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final RateLimitInterceptor rateLimit;
    private final ApiKeyInterceptor apiKey;

    public WebConfig(RateLimitInterceptor rateLimit, ApiKeyInterceptor apiKey) {
        this.rateLimit = rateLimit;
        this.apiKey = apiKey;
    }

    // Rate limit runs first so that guessing API keys is throttled too.
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(rateLimit).addPathPatterns("/api/**");
        registry.addInterceptor(apiKey).addPathPatterns("/api/**");
    }
}
