package com.sele906.chaekeodi.book.domain;

import com.sele906.chaekeodi.borrowList.domain.BorrowListItem;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

// toDisplay가 필드를 제자리에 옮기는지, 원본(DB 저장용)은 그대로 두는지
class BookDisplayTest {

    private static final String TITLE = "더 리치 탈무드 =부를 끌어오는 유대인의 지혜 /The rich Talmud";
    private static final OffsetDateTime NOW = OffsetDateTime.now();

    @Test
    void 상세() {
        Book raw = new Book("9791", TITLE, null, null, "글: 최설희 ;그림: 한현동", "아울북(북이십일 아울북)",
                "2020", "219", "종교", "설명 :그대로 =둔다", "img", NOW);
        Book view = raw.toDisplay();

        assertEquals("9791", view.getIsbn13());
        assertEquals("더 리치 탈무드", view.getTitle());
        assertEquals("부를 끌어오는 유대인의 지혜", view.getSubtitle());
        assertEquals("The rich Talmud", view.getParallelTitle());
        assertEquals("최설희 글 · 한현동 그림", view.getAuthors());
        assertEquals("아울북", view.getPublisher());
        assertEquals("2020", view.getPublicationYear());
        assertEquals("219", view.getClassNo());
        assertEquals("종교", view.getClassName());
        assertEquals("설명 :그대로 =둔다", view.getDescription());
        assertEquals("img", view.getImageUrl());
        assertEquals(NOW, view.getFetchedAt());

        assertEquals(TITLE, raw.getTitle());
        assertNull(raw.getSubtitle());
    }

    @Test
    void 검색() {
        BookSearchItem view = new BookSearchItem("9791", TITLE, "지은이: 한강", "민음사", "2020", "img", 7).toDisplay();

        assertEquals("더 리치 탈무드", view.getTitle());
        assertEquals("The rich Talmud", view.getParallelTitle());
        assertEquals("한강 지음", view.getAuthors());
        assertEquals("민음사", view.getPublisher());
        assertEquals("2020", view.getPublicationYear());
        assertEquals("img", view.getImageUrl());
        assertEquals(7, view.getLoanCount());
    }

    @Test
    void 인기() {
        BookPopularItem raw = new BookPopularItem(3, "9791", TITLE, "지은이: 한강", "민음사", "2020", "img", NOW, NOW.plusDays(7), NOW);
        BookPopularItem view = raw.toDisplay();

        assertEquals(3, view.getRanking());
        assertEquals("더 리치 탈무드", view.getTitle());
        assertEquals("부를 끌어오는 유대인의 지혜", view.getSubtitle());
        assertEquals("The rich Talmud", view.getParallelTitle());
        assertEquals("한강 지음", view.getAuthors());
        assertEquals("img", view.getImageUrl());
        assertEquals(NOW.plusDays(7), view.getEndDt());
        assertEquals(TITLE, raw.getTitle());
    }

    @Test
    void 빌릴_책() {
        BorrowListItem view = new BorrowListItem("9791", "img", TITLE, null, null, "지은이: 한강", "민음사", "2020", NOW).toDisplay();

        assertEquals("img", view.getImageUrl());
        assertEquals("더 리치 탈무드", view.getTitle());
        assertEquals("부를 끌어오는 유대인의 지혜", view.getSubtitle());
        assertEquals("한강 지음", view.getAuthors());
        assertEquals("2020", view.getPublicationYear());
        assertEquals(NOW, view.getAddedAt());
    }
}
