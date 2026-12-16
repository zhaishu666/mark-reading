package com.mark.reader.web;

import com.mark.reader.exception.EmbeddingUnavailableException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.assertEquals;


public class GlobalExceptionHandlerTest {

    private static GlobalExceptionHandler handler;
    @BeforeAll
    static void setup(){
        handler = new GlobalExceptionHandler();
    }

    @Test
    public void embedding_unavailable_return_503(){
        ResponseEntity<GlobalExceptionHandler.ErrorBody> response = handler.handleEmbeddingUnavailable(
                new EmbeddingUnavailableException("向量服务当前不可用"));
        assertEquals(503, response.getStatusCode().value());
        assertEquals(503, response.getBody().code());
        assertEquals("向量服务当前不可用", response.getBody().message());
    }
}
