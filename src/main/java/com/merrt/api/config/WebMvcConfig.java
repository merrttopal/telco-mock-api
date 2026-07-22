package com.merrt.api.config;

import com.merrt.api.common.web.MockScenarioInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final MockScenarioInterceptor mockScenarioInterceptor;

    public WebMvcConfig(MockScenarioInterceptor mockScenarioInterceptor) {
        this.mockScenarioInterceptor = mockScenarioInterceptor;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // Assets (CSS, JS, Fonts) - Cache for 1 year
        registry.addResourceHandler("/assets/**")
                .addResourceLocations("classpath:/static/assets/")
                .setCachePeriod(31536000);

        // UI Root and Favicon - Cache for 1 hour but revalidate
        registry.addResourceHandler("/index.html", "/", "/favicon.ico")
                .addResourceLocations("classpath:/static/")
                .setCachePeriod(3600);
    }

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        // Since we are now under /telco-api context, "/" refers to /telco-api/
        registry.addViewController("/").setViewName("forward:/index.html");
        registry.addViewController("/api-console").setViewName("forward:/index.html");
        registry.addViewController("/api-console.html").setViewName("forward:/index.html");
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(mockScenarioInterceptor)
                .addPathPatterns(
                        "/_meta/**",
                        "/auth/**",
                        "/tmf-api/**",
                        "/pcm/**",
                        "/cpq/**",
                        "/payment/**",
                        "/billing/**",
                        "/customer/**",
                        "/inventory/**",
                        "/agreement/**",
                        "/service/**",
                        "/domainconfig/**"
                )
                .excludePathPatterns(
                        "/swagger-ui/**",
                        "/swagger-ui.html",
                        "/v3/api-docs/**"
                );
    }
}
