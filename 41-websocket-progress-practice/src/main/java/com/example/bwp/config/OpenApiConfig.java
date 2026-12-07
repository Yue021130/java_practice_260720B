package com.example.bwp.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * springdoc-openapi 配置：线上 API 文档。
 * 开发环境访问 /swagger-ui.html；生产可用
 * springdoc.swagger-ui.enabled=false 关闭。
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI dqpOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("第39章 生产级延迟队列 API")
                        .description("订单超时自动取消：Redis ZSET 延迟队列 + @Scheduled 消费 + 优雅停机")
                        .version("v1.0"));
    }
}
