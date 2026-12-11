package com.mark.reader.config;

import com.mark.reader.ai.EmbeddingClient;
import com.mark.reader.ai.SiliconFlowEmbeddingClient;
import com.mark.reader.exception.EmbeddingUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import java.util.List;

@Configuration
public class EmbeddingConfig {

    private static final Logger log = LoggerFactory.getLogger(EmbeddingConfig.class);

    @Bean
    public EmbeddingClient embeddingClient(
            RestClient.Builder builder,
            @Value("${mark.reader.embedding.base-url}") String baseUrl,
            @Value("${mark.reader.embedding.api-key:}") String apiKey,
            @Value("${mark.reader.embedding.model}") String model){

        if(apiKey == null || apiKey.isBlank()){
            log.warn("未配置 SILICONFLOW_API_KEY，向量化功能不可用；其余功能不受影响");
            return new UnavailableEmbeddingClient();
        }

        RestClient client = builder.clone()  //baseUrl() 是改 Builder 自身的状态,不clone会将spring AI正在使用的那个baseUrl改成硅基流动的
                .baseUrl(baseUrl)
                .defaultHeader("Authorization", "Bearer " + apiKey)
                .build();
        return new SiliconFlowEmbeddingClient(client, model);
    }

    /** 未配置 key 时的占位实现：启动不报错，调用时才报错。 */
    private static final class UnavailableEmbeddingClient implements EmbeddingClient {
        @Override
        public float[] embed(String text) {
            throw new EmbeddingUnavailableException("向量化未启用：缺少 SILICONFLOW_API_KEY");
        }
        @Override
        public List<float[]> embedBatch(List<String> texts) {
            throw new EmbeddingUnavailableException("向量化未启用：缺少 SILICONFLOW_API_KEY");
        }
    }
}
