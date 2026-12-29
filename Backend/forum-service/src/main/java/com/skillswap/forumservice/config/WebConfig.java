package com.skillswap.forumservice.config;

import com.skillswap.forumservice.security.AuthorNameSync;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Branche la synchronisation des noms d'auteur sur toutes les routes du forum. */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final AuthorNameSync authorNameSync;

    public WebConfig(AuthorNameSync authorNameSync) {
        this.authorNameSync = authorNameSync;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authorNameSync).addPathPatterns("/api/forum/**");
    }
}
