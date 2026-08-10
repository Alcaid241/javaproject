/** 文件职责：为 Knife4j/OpenAPI 调试页面声明全局 JWT Bearer 认证方式。 */
package com.javaai.langchain4j.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {
  private static final String JWT_SCHEME = "bearerAuth";

  @Bean
  public OpenAPI applicationOpenApi() {
    SecurityScheme bearerScheme =
        new SecurityScheme()
            .name("Authorization")
            .type(SecurityScheme.Type.HTTP)
            .scheme("bearer")
            .bearerFormat("JWT")
            .description("填写登录接口返回的 JWT；无需手动添加 Bearer 前缀");
    return new OpenAPI()
        .info(new Info().title("Java AI LangChain4j API").version("1.0"))
        .components(new Components().addSecuritySchemes(JWT_SCHEME, bearerScheme))
        .addSecurityItem(new SecurityRequirement().addList(JWT_SCHEME));
  }
}
