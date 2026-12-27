package com.vakedit.server.config

import org.springframework.context.annotation.Configuration
import org.springframework.http.MediaType
import org.springframework.web.servlet.config.annotation.ContentNegotiationConfigurer
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer

@Configuration
class WebFrontendConfig : WebMvcConfigurer {

    override fun addViewControllers(registry: ViewControllerRegistry) {
        registry.addViewController("/").setViewName("forward:/index.html")
        registry.addViewController("/privacy").setViewName("forward:/privacy-policy.html")
        registry.addViewController("/privacy/").setViewName("forward:/privacy-policy.html")
        registry.addViewController("/privacy-policy").setViewName("forward:/privacy-policy.html")
        registry.addViewController("/privacy-policy/").setViewName("forward:/privacy-policy.html")
        registry.addViewController("/delete-account").setViewName("forward:/delete-account.html")
        registry.addViewController("/delete-account/").setViewName("forward:/delete-account.html")
        registry.addViewController("/account-deletion").setViewName("forward:/delete-account.html")
        registry.addViewController("/account-deletion/").setViewName("forward:/delete-account.html")
    }

    override fun configureContentNegotiation(configurer: ContentNegotiationConfigurer) {
        configurer
            .mediaType("wasm", MediaType("application", "wasm"))
            .mediaType("mjs", MediaType("application", "javascript"))
    }
}
