package com.heisenberg.quant.data.realtime;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TickSourceConfig {

    @Bean
    public TickSource tickSource() {
        // 生产环境可替换为真实 Level-2 源（如中泰 / 恒生 SDK 适配）
        return new MockTickSource();
    }
}
