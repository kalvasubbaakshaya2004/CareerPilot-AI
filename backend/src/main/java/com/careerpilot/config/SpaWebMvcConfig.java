package com.careerpilot.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

import java.io.IOException;
import java.time.Duration;

/**
 * Serves the packaged React production bundle from classpath:/static/ on the same origin as the API.
 * Deep links (e.g. /app/dashboard, /reset-password) forward to index.html, while /api/**, /actuator/**,
 * OpenAPI docs, and missing file-extension paths return real HTTP errors instead of index.html.
 */
@Configuration
public class SpaWebMvcConfig implements WebMvcConfigurer {

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/assets/**")
                .addResourceLocations("classpath:/static/assets/")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());

        registry.addResourceHandler("/**")
                .addResourceLocations("classpath:/static/")
                .setCacheControl(CacheControl.noCache().mustRevalidate())
                .resourceChain(true)
                .addResolver(new SpaPathResourceResolver());
    }

    private static final class SpaPathResourceResolver extends PathResourceResolver {

        @Override
        protected Resource getResource(String resourcePath, Resource location) throws IOException {
            String normalized = resourcePath == null ? "" : resourcePath.replaceAll("^/+", "");

            if (isReservedBackendPath(normalized)) {
                return null;
            }

            Resource requested = location.createRelative(normalized);
            if (!normalized.isEmpty() && requested.exists() && requested.isReadable()) {
                return requested;
            }

            // Never rewrite missing static files (e.g. .js, .css, .svg, .map, .png) to index.html.
            if (looksLikeStaticAsset(normalized)) {
                return null;
            }

            Resource indexHtml = new ClassPathResource("static/index.html");
            return indexHtml.exists() && indexHtml.isReadable() ? indexHtml : null;
        }

        private boolean isReservedBackendPath(String path) {
            return path.equals("api") || path.startsWith("api/")
                    || path.equals("actuator") || path.startsWith("actuator/")
                    || path.equals("swagger-ui.html") || path.startsWith("swagger-ui/")
                    || path.equals("v3") || path.startsWith("v3/api-docs");
        }

        private boolean looksLikeStaticAsset(String path) {
            if (path.isEmpty()) {
                return false;
            }
            int lastSlash = path.lastIndexOf('/');
            String lastSegment = lastSlash >= 0 ? path.substring(lastSlash + 1) : path;
            return lastSegment.contains(".");
        }
    }
}
