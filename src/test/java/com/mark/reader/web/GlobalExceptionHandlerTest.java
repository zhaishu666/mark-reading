package com.mark.reader.web;

import com.mark.reader.exception.EmbeddingUnavailableException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link GlobalExceptionHandler} 的单元测试：只验证「异常类型 → HTTP 状态码 + 响应体」的映射契约。
 * <p>
 * 期望值的来源：HTTP 语义（503 = 依赖暂时不可用，可重试）+ 项目既有的 ErrorBody(int code, String message) 约定，
 * 不是照着实现反推。端到端链路（控制器抛异常 → advice 生效 → 真实 HTTP 503）用运行时 curl 验证。
 */
@DisplayName("GlobalExceptionHandler 异常映射")
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    @DisplayName("向量化不可用 → 503 + 统一 ErrorBody")
    void embeddingUnavailableMapsTo503() {
        EmbeddingUnavailableException e = new EmbeddingUnavailableException("向量化未启用：缺少 SILICONFLOW_API_KEY");

        ResponseEntity<GlobalExceptionHandler.ErrorBody> response = handler.handleEmbeddingUnavailable(e);

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatusCode());
        assertEquals(503, response.getBody().code());
        assertEquals("向量化未启用：缺少 SILICONFLOW_API_KEY", response.getBody().message());
    }
}
