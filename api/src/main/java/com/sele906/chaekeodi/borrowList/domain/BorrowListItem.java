package com.sele906.chaekeodi.borrowList.domain;

import com.sele906.chaekeodi.book.support.BookTextCleaner;
import lombok.*;

import java.time.OffsetDateTime;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class BorrowListItem {
    private String isbn13;
    private String imageUrl;
    private String title;
    private String subtitle;        // 응답용. DB에는 원본 title만 저장
    private String parallelTitle;   // 응답용. 다른 언어 제목 (항상 영어는 아님)
    private String authors;
    private String publisher;
    private String publicationYear;
    private OffsetDateTime addedAt;

    // 화면용으로 정리한 사본. 원본은 DB 저장·동시 요청끼리 공유되므로 바꾸지 않는다
    public BorrowListItem toDisplay() {
        BookTextCleaner.TitleParts parts = BookTextCleaner.splitTitle(title);
        return new BorrowListItem(
                isbn13,
                imageUrl,
                parts.title(),
                parts.subtitle(),
                parts.parallelTitle(),
                BookTextCleaner.cleanAuthors(authors),
                BookTextCleaner.cleanPublisher(publisher),
                publicationYear,
                addedAt
        );
    }
}
