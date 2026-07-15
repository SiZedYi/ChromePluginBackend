package com.bugblackbox.backend.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class CorsConfiguration implements WebMvcConfigurer {
  private static final String RENDER_ORIGIN_PATTERN = "https://*.onrender.com";
  private static final String CHROME_EXTENSION_ORIGIN = "chrome-extension://*";

  @Override
  public void addCorsMappings(CorsRegistry registry) {
    registry.addMapping("/api/**")
        .allowedOriginPatterns(RENDER_ORIGIN_PATTERN, CHROME_EXTENSION_ORIGIN)
        .allowedMethods(
            HttpMethod.GET.name(),
            HttpMethod.POST.name(),
            HttpMethod.OPTIONS.name())
        .allowedHeaders("*")
        .maxAge(3600);
  }
}
