package com.mark.reader.web;

import com.mark.reader.exception.BookNotFoundException;
import com.mark.reader.exception.EmbeddingUnavailableException;
import com.mark.reader.exception.ValidationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BookNotFoundException.class)
    public ResponseEntity<ErrorBody> handleNotFound(BookNotFoundException e){
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ErrorBody(404, e.getMessage()));
    }

    @ExceptionHandler(ValidationException.class)
    public ResponseEntity<ErrorBody> handleValidation(ValidationException e) {
        return ResponseEntity.badRequest().body(new ErrorBody(400, e.getMessage()));
    }

    /**
     * 向量化依赖不可用（缺 key / 服务不可达 / 返回为空）：这是服务端依赖问题，不是请求错误，
     * 映射为 503 让调用方知道「可以稍后重试」，而不是笼统的 500。
     * 只精确匹配本异常，不写 Exception.class 兜底，避免吞掉 Spring 自带的 400 处理。
     */
    @ExceptionHandler(EmbeddingUnavailableException.class)
    public ResponseEntity<ErrorBody> handleEmbeddingUnavailable(EmbeddingUnavailableException e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(new ErrorBody(503, e.getMessage()));
    }

    public record ErrorBody(int code, String message){}
}
