package com.mark.reader.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

/**
 * HTTP 客户端配置：统一网络调用的超时策略。
 * <p>
 * 单独成类而不是塞进 {@link AppConfig}，是因为超时这类「基础设施参数」与业务装配无关，
 * 将来若有多个外部调用方，只需要共享这里的 Builder，不必重复设置超时。
 */
@Configuration
public class RestClientConfig {

    /**
     * RestClient 构建器 Bean。
     * <p>
     * 使用 {@link SimpleClientHttpRequestFactory}（JDK 自带的 HttpURLConnection 实现），
     * 不引入额外依赖，对「读一本书的摘要」这种低频、单次请求足够。
     * <p>
     * 两个超时值刻意不对称：
     * <ul>
     *   <li>连接超时 3 秒：连不上说明网络或服务地址有问题，没必要让用户干等；</li>
     *   <li>读超时 10 秒：大模型推理耗时远高于普通接口，设得太短会在模型刚开始输出时就断开，
     *       白白浪费一次请求。注意 {@code FallbackSummaryGenerator} 的 3 秒只决定用户等多久后
     *       拿到本地摘要，并不真正中断底层请求（见其类注释），所以读超时才是请求本身的上限。</li>
     * </ul>
     *
     * @return 带超时配置的 RestClient 构建器
     */
    @Bean
    public RestClient.Builder restClientBuilder(){
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(10));
        return RestClient.builder().requestFactory(factory);
    }
}
