package com.cxshield.backend.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * SCRUM-601: Phục vụ file ghi âm góp ý đã lưu local trên Spring Boot backend
 * tại {@code /uploads/voices/**} (nằm trong thư mục {@code ./uploads/voices}).
 * Không dùng Supabase Storage.
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    @Value("${cxshield.uploads.voices-dir:./uploads/voices}")
    private String voiceUploadDir;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        Path directory = Paths.get(
                voiceUploadDir == null || voiceUploadDir.isBlank() ? "./uploads/voices" : voiceUploadDir)
                .toAbsolutePath().normalize();
        String location = directory.toUri().toString();
        if (!location.endsWith("/")) {
            location += "/";
        }
        registry.addResourceHandler("/uploads/voices/**")
                .addResourceLocations(location);
    }
}
