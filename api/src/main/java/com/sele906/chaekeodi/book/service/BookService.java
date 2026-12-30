package com.sele906.chaekeodi.book.service;

import com.sele906.chaekeodi.book.domain.*;
import com.sele906.chaekeodi.book.mapper.BookMapper;
import com.sele906.chaekeodi.cache.policy.CachePolicy;
import com.sele906.chaekeodi.cache.support.SingleFlight;
import com.sele906.chaekeodi.common.exception.BadRequestException;
import com.sele906.chaekeodi.common.exception.ResponseNotFoundException;
import com.sele906.chaekeodi.external.data4library.Data4LibraryClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class BookService {

    private final BookMapper bookMapper;
    private final Data4LibraryClient client;
    private static final Pattern ISBN13 = Pattern.compile("^97[89]\\d{10}$");

    // 진행 중인 대출 상태 조회 (같은 키는 하나만 실행)
    private final SingleFlight singleFlight;

    public BookPopularResponse loanPopularBooks(BookPopularRequest req) {

        ZoneId zone = ZoneId.of("Asia/Seoul");

        // 오늘 날짜
        LocalDate today = LocalDate.now(zone);
        LocalDate weekAgo = today.minusDays(7);

        //최근 7일간 인기대출 기록
        // 날짜를 00:00:00으로 고정한 OffsetDateTime
        OffsetDateTime startDt = weekAgo.atStartOfDay(zone).toOffsetDateTime();
        OffsetDateTime endDt = today.atStartOfDay(zone).toOffsetDateTime();

        //하루 동안 똑같은 기록 보여주는 것이므로 캐시 필요함
        //db 있으면 불러오고 없으면 api 호출
        List<BookPopularItem> all = bookMapper.getPopularBooks(startDt, endDt, CachePolicy.POPULAR_BOOK.freshSince());

        if (all.isEmpty()) {
            all = singleFlight.run("popular:" + startDt, () -> {

                // 이중 확인: 앞사람이 방금 저장했으면 그 값을 그대로 사용
                List<BookPopularItem> tryAgain = bookMapper.getPopularBooks(startDt, endDt, CachePolicy.POPULAR_BOOK.freshSince());
                if (!tryAgain.isEmpty()) return tryAgain;

                List<BookPopularItem> books = client.fetchPopularBooks(startDt, endDt, 1, CachePolicy.POPULAR_BOOK_CACHE_SIZE).books();

                // 전국 7일치 인기대출이 0건이면 정상일 수 없으므로 캐시하지 않고 다음 요청에서 재시도
                if (books.isEmpty()) {
                    log.warn("인기도서 0건 응답 startDt={} endDt={}", startDt, endDt);
                } else {
                    bookMapper.upsertPopularBook(books);
                }
                return books;
            });
        }

        // 요청한 페이지만 잘라서 반환
        int from = Math.min(req.getOffset(), all.size());
        int to = Math.min(req.getOffset() + req.getPageSize(), all.size());

        List<BookPopularItem> page = all.subList(from, to).stream().map(BookPopularItem::toDisplay).toList();

        return new BookPopularResponse(page, req.getPageNo(), req.getPageSize());
    }

    public BookSearchResponse searchBooks(BookSearchRequest req) {

        String title = req.getTitle();
        if (title == null || title.isBlank()) {
            throw new BadRequestException("검색어를 입력하세요");
        }

        var result = client.fetchBooks(title.trim(), req.getPageNo(), req.getPageSize());
        List<BookSearchItem> books = result.books().stream().map(BookSearchItem::toDisplay).toList();

        return new BookSearchResponse(books, req.getPageNo(), req.getPageSize(), result.numFound());

    }

    //db에서 캐시 정보 찾은 후 없으면 api에서 불러올것
    public Book getBookDetail(String isbn13) {

        //isbn 검증
        if (!ISBN13.matcher(isbn13).matches()) {
            throw new BadRequestException("ISBN13 형식이 아닙니다: " + isbn13);
        }

        Book book = bookMapper.getBookByIsbn13(isbn13);

        if (book == null) {

            book = singleFlight.run("book:" + isbn13, () -> {

                // 이중 확인: 앞사람이 방금 저장했으면 그 값을 그대로 사용
                Book tryAgain = bookMapper.getBookByIsbn13(isbn13);
                if (tryAgain != null) return tryAgain;

                Book fetched = client.fetchBookByIsbn13(isbn13)
                        // 정보나루는 정상 응답했지만 그 ISBN의 책이 없음 → 404
                        .orElseThrow(() -> new ResponseNotFoundException(
                                "도서를 찾을 수 없습니다. isbn13: " + isbn13
                        ));
                bookMapper.upsertBook(fetched);
                return fetched;
            });
        }

        // DB에는 원본을 두고 응답만 정리
        return book.toDisplay();
    }
}
