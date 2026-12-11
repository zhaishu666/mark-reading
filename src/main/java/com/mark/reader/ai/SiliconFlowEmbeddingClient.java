package com.mark.reader.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.mark.reader.exception.EmbeddingUnavailableException;
import com.networknt.org.apache.commons.validator.routines.DomainValidator;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.ArrayList;
import java.util.List;


/**
 * 硅基流动 embedding 客户端。分批发送，最多 16 条一批。
 * <p>
 * 一次调用会经过四步：
 * <ol>
 *   <li>{@link #embedBatch(List)} 把输入按 {@link #BATCH_SIZE} 切成若干批；</li>
 *   <li>{@link #callOnce(List)} 为每批构造请求，POST 到相对路径 {@code /embeddings}；</li>
 *   <li>RestClient 用 Jackson 把请求 record 序列化成 JSON，再把响应 JSON 反序列化成响应 record；</li>
 *   <li>校验响应条数后，把每条向量收集成 {@code List<float[]>} 返回。</li>
 * </ol>
 * <p>
 * 类底部的 {@code EmbeddingRequest}/{@code EmbeddingResponse} 不是 Spring AI 的类型，
 * 而是本类声明的“线上协议 DTO”：组件名直接对应 JSON 字段名，不能随意改名。
 * 文件顶部 import 的 Spring AI 同名类型在类体内部会被嵌套 record 遮蔽，实际未被使用，
 * 因此 {@code new EmbeddingRequest(model, slice)} 调用的是本类的 record 构造器。
 */
public class SiliconFlowEmbeddingClient implements EmbeddingClient {

    private static final int BATCH_SIZE = 16;

    private final RestClient restClient;
    private final String model;

    /**
     * @param restClient 由外部装配，需提前配置好 base-url（如 {@code https://api.siliconflow.cn/v1}）
     *                   和 Authorization 头；本类只负责拼相对路径 {@code /embeddings}
     * @param model      向量模型名，例如 {@code BAAI/bge-m3}
     */
    public SiliconFlowEmbeddingClient(RestClient restClient, String model) {
        this.restClient = restClient;
        this.model = model;
    }

    /**
     * 单条文本向量化：复用分批逻辑，结果只有一条。
     * 空文本在发请求前就拒绝，避免浪费一次网络调用。
     */
    @Override
    public float[] embed(String text) {
        if (text == null || text.isEmpty()) {
            throw new IllegalArgumentException("待向量化的文本不能为空");
        }
        return embedBatch(List.of(text)).get(0);
    }

    /**
     * 批量向量化。按 {@link #BATCH_SIZE} 分批请求，再把各批结果按批次顺序拼起来。
     */
    @Override
    public List<float[]> embedBatch(List<String> texts) {
        // 空入参直接返回空列表，不发出无意义的 HTTP 请求
        if (texts == null || texts.isEmpty()) {
            return List.of();
        }
        List<float[]> result = new ArrayList<>(texts.size());
        int textSize = texts.size();
        // subList 是原列表的视图，不会复制元素；每批单独调用一次接口
        for (int from = 0; from < textSize; from += BATCH_SIZE) {
            int to = Math.min(from + BATCH_SIZE, textSize);
            result.addAll(callOnce(texts.subList(from, to)));
        }
        return result;
    }

    /**
     * 发送一批文本，返回与 {@code slice} 一一对应的向量。
     */
    private List<float[]> callOnce(List<String> slice) {
        EmbeddingResponse response;
        try {
            // 1. 构造请求体。record 的组件名就是 JSON 字段名，Jackson 通过
            //    model()/input() 访问器序列化成 {"model":"...","input":[...]}
            response = restClient.post()
                    .uri("/embeddings")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new EmbeddingRequest(model, slice))
                    // 2. retrieve() 先检查 HTTP 状态码：4xx/5xx 在这里抛
                    //    RestClientResponseException，2xx 才继续读取响应体
                    .retrieve()
                    // 3. 响应 JSON 由 Jackson 反序列化成 EmbeddingResponse，
                    //    数组里的每个元素再映射成 Item
                    .body(EmbeddingResponse.class);
        } catch (RestClientResponseException e){
            // 4xx / 5xx：401=key 错，429=限流，500=服务端
            throw new EmbeddingUnavailableException(
                    "向量化服务返回" + e.getStatusCode().value()
                    + ": " + e.getResponseBodyAsString(), e);
        }catch (RestClientException e){
            throw new EmbeddingUnavailableException("向量化服务不可达或超时", e);
        }

        // 4. 响应为空或没有 data，视为服务端不可用
        if(response == null || response.data() == null){
            throw new EmbeddingUnavailableException("向量化返回为空");
        }
        // 5. 条数必须和本批输入一致，否则调用方拿到的向量会和文本错位
        if(response.data().size() != slice.size()){
            throw new EmbeddingUnavailableException(
                    "向量化返回条数不匹配, 请求" + slice.size() + "条, 返回" + response.data().size() + " 条"
            );
        }
        // 6. 当前按服务端返回顺序收集，没有按 Item.index 排序。
        //    OpenAI 兼容接口通常按 index 升序返回，但协议并不保证；
        //    如果线上出现乱序，应改成按 index 排序后再 add（TODO：先记录，暂不处理）。
        List<float[]> vectors = new ArrayList<>(slice.size());
        for (EmbeddingResponse.Item item : response.data()){
            vectors.add(item.embedding());
        }
        return vectors;
    }

    /**
     * {@code /embeddings} 的请求体（线上协议 DTO）。
     * <p>
     * record 会自动生成 {@code EmbeddingRequest(String, List<String>)} 构造器和
     * {@code model()}/{@code input()} 访问器，Jackson 用它们完成 JSON 序列化。
     * 组件名就是 JSON key，所以这里必须叫 {@code model} 和 {@code input}，
     * 不能写成 Spring AI 的 {@code inputs/options}。
     */
    public record EmbeddingRequest(String model, List<String> input){}

    /**
     * {@code /embeddings} 的响应体（线上协议 DTO）。
     * <p>
     * 接口还会返回 {@code object}/{@code model}/{@code usage} 等字段，
     * {@code @JsonIgnoreProperties(ignoreUnknown = true)} 让 Jackson 忽略它们，
     * 避免因为多出来的字段导致反序列化失败。
     * 反序列化时 Jackson 会调用规范构造器 {@code EmbeddingResponse(List<Item> data)}。
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record EmbeddingResponse(List<Item> data){
        /**
         * 单条向量：{@code embedding} 是向量本身，{@code index} 是它在本批输入中的下标。
         * 当前收集时没有使用 {@code index} 排序（见 {@link #callOnce(List)} 中的 TODO）。
         */
        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Item(float[] embedding, int index){}
    }
}