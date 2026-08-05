package com.heisenberg.quant.server.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Swagger / OpenAPI 配置。
 *
 * 启动后访问：
 * - Swagger UI: http://localhost:8080/swagger-ui.html
 * - API Docs:  http://localhost:8080/v3/api-docs
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI quantOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("QuantX API")
                        .description("A 股多因子量化交易系统 API 文档")
                        .version("1.0.0")
                        .contact(new Contact()
                                .name("QuantX Team")
                                .email("admin@quantx.com"))
                        .license(new License()
                                .name("MIT")
                                .url("https://opensource.org/licenses/MIT")));
    }
}
