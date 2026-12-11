package com.mark.reader.service;

import com.mark.reader.ai.EmbeddingClient;
import com.mark.reader.model.Book;
import com.mark.reader.model.Excerpt;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class SemanticSearchServiceTest {

    @Mock private BookService bookService;
    @Mock private ExcerptService excerptService;
    @Mock private EmbeddingClient embeddingClient;
    @Mock private Book book;

    @Test
    void buildProfile_should_contain_title_author_and_excerpts() {
        Excerpt excerpt = new Excerpt(1L, "给文明以岁月,而不是给岁月以文明", 0, List.of());
        Excerpt excerpt2 = new Excerpt(1L, "你们都是虫子", 0, List.of());
        when(book.getId()).thenReturn(1L);
        when(book.getTitle()).thenReturn("三体");
        when(book.getAuthor()).thenReturn("刘慈欣");
        when(excerptService.listByBook(1L)).thenReturn(List.of(excerpt,excerpt2));

        SemanticSearchService service = new SemanticSearchService(bookService, excerptService, embeddingClient);
        String s = service.buildProfile(book);
        assertTrue(s.contains("三体"), "内容画像应该包含书名");
        assertTrue(s.contains("刘慈欣"), "内容画像应该包含作者");
        assertTrue(s.contains("给文明以岁月,而不是给岁月以文明"), "内容画像应该包含书摘");
    }
}
