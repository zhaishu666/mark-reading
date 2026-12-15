package com.mark.reader.web;

import com.mark.reader.model.Book;
import com.mark.reader.model.Excerpt;
import com.mark.reader.service.BookService;
import com.mark.reader.service.ExcerptService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/books")
public class BookController {

    private final BookService bookService;
    private final ExcerptService excerptService;

    public BookController(BookService bookService, ExcerptService excerptService){
        this.bookService = bookService;
        this.excerptService = excerptService;
    }

    @GetMapping
    public List<Book> list(){
        return bookService.listAll();
    }

    @GetMapping("/{bookId}/excerpts")
    public List<Excerpt> excerpts(@PathVariable long bookId){
        return  excerptService.listByBook(bookId);
    }
}
