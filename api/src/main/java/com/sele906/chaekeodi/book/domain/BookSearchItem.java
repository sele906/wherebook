package com.sele906.chaekeodi.book.domain;

import com.sele906.chaekeodi.book.support.BookTextCleaner;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@ToString
public class BookSearchItem {
    private String isbn13;
    private String title;
    private String subtitle;        // 응답용. DB에는 원본 title만 저장
    private String parallelTitle;   // 응답용. 다른 언어 제목 (항상 영어는 아님)
    private String authors;
    private String publisher;
    private String publicationYear;
    private String imageUrl;
    private int loanCount;

    public BookSearchItem(String isbn13, String title, String authors, String publisher, String publicationYear, String imageUrl, int loanCount) {
        this(isbn13, title, null, null, authors, publisher, publicationYear, imageUrl, loanCount);
    }

    // 화면용으로 정리한 사본. 원본은 DB 저장·동시 요청끼리 공유되므로 바꾸지 않는다
    public BookSearchItem toDisplay() {
        BookTextCleaner.TitleParts parts = BookTextCleaner.splitTitle(title);
        return new BookSearchItem(
                isbn13,
                parts.title(),
                parts.subtitle(),
                parts.parallelTitle(),
                BookTextCleaner.cleanAuthors(authors),
                BookTextCleaner.cleanPublisher(publisher),
                publicationYear,
                imageUrl,
                loanCount
        );
    }
}
