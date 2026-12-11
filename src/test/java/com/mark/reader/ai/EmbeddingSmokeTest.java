package com.mark.reader.ai;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EmbeddingSmokeTest {

    @Test
    @EnabledIfEnvironmentVariable(named = "SILICONFLOW_API_KEY", matches = ".+")
    void embed_should_return_1024_dimensions() {
        RestClient restClient = RestClient.builder()
                .baseUrl("https://api.siliconflow.cn/v1")
                .defaultHeader("Authorization", "Bearer " + System.getenv("SILICONFLOW_API_KEY"))
                .build();
        EmbeddingClient client = new SiliconFlowEmbeddingClient(restClient, "BAAI/bge-m3");

        float[] vector = client.embed("修仙小说，主角有个小绿瓶");

        assertEquals(1024, vector.length);
    }


}
