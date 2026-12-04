package dev.luigrocha.finance.common.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI financeOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Personal Finance API")
                .version("v1")
                .description("Credit-card statement import (PDF), categorization rules, budgets and monthly dashboard.")
                .license(new License().name("MIT")));
    }
}
