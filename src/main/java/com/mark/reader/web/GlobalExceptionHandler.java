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

    @ExceptionHandler(EmbeddingUnavailableException.class)
    public ResponseEntity<ErrorBody> handleEmbeddingUnavailable(EmbeddingUnavailableException e){
        //503: 依赖暂时不可用可重试
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(new ErrorBody(503, e.getMessage()));
    }

    public record ErrorBody(int code, String message){}
}
