package com.sele906.chaekeodi.book.domain;

import com.sele906.chaekeodi.book.support.BookTextCleaner;
import lombok.*;

import java.time.OffsetDateTime;

@Getter
@Setter
@NoArgsConstructor
@ToString
public class BookPopularItem {
    private Integer ranking;
    private String isbn13;
    private String title;
    private String subtitle;        // 응답용. DB에는 원본 title만 저장
    private String parallelTitle;   // 응답용. 다른 언어 제목 (항상 영어는 아님)
    private String authors;
    private String publisher;
    private String publicationYear;
    private String imageUrl;
    private OffsetDateTime startDt;
    private OffsetDateTime endDt;
    private OffsetDateTime fetchedAt;

    public BookPopularItem(Integer ranking, String isbn13, String title, String authors, String publisher, String publicationYear, String imageUrl, OffsetDateTime startDt, OffsetDateTime endDt, OffsetDateTime fetchedAt) {
        this.ranking = ranking;
        this.isbn13 = isbn13;
        this.title = title;
        this.authors = authors;
        this.publisher = publisher;
        this.publicationYear = publicationYear;
        this.imageUrl = imageUrl;
        this.startDt = startDt;
        this.endDt = endDt;
        this.fetchedAt = fetchedAt;
    }

    public BookPopularItem(OffsetDateTime startDt, OffsetDateTime endDt) {
        this.startDt = startDt;
        this.endDt = endDt;
    }

    // 화면용으로 정리한 사본. 원본은 DB 저장·동시 요청끼리 공유되므로 바꾸지 않는다
    public BookPopularItem toDisplay() {
        BookTextCleaner.TitleParts parts = BookTextCleaner.splitTitle(title);
        BookPopularItem item = new BookPopularItem(
                ranking,
                isbn13,
                parts.title(),
                BookTextCleaner.cleanAuthors(authors),
                BookTextCleaner.cleanPublisher(publisher),
                publicationYear,
                imageUrl,
                startDt,
                endDt,
                fetchedAt
        );
        item.setSubtitle(parts.subtitle());
        item.setParallelTitle(parts.parallelTitle());
        return item;
    }
}
