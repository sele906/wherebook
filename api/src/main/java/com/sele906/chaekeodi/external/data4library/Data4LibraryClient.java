package com.sele906.chaekeodi.external.data4library;

import com.sele906.chaekeodi.book.domain.Book;
import com.sele906.chaekeodi.book.domain.BookPopularItem;
import com.sele906.chaekeodi.book.domain.BookSearchItem;
import com.sele906.chaekeodi.common.exception.ExternalApiException;
import com.sele906.chaekeodi.external.common.ApiMeter;
import com.sele906.chaekeodi.holding.domain.CallNumberCandidate;
import com.sele906.chaekeodi.holding.domain.HoldingLibraryItem;
import com.sele906.chaekeodi.holding.domain.LoanStatus;
import com.sele906.chaekeodi.holding.domain.Region;
import com.sele906.chaekeodi.library.domain.Library;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.HtmlUtils;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;

@Slf4j
@Component
@RequiredArgsConstructor
public class Data4LibraryClient {

    private final ApiMeter apiMeter;
    private final RestClient data4LibraryRestClient;

    @Value("${library.api.auth-key}")
    private String authKey;

    public record LibraryPage(List<Library> libraries, int numFound) {}
    public record BookPage(List<BookSearchItem> books, int numFound) {}
    public record BookPopularPage(List<BookPopularItem> books, int numFound) {}

    //인기 대출도서 조회
    public BookPopularPage fetchPopularBooks(OffsetDateTime startDt, OffsetDateTime endDt, int pageNo, int pageSize) {
        OffsetDateTime now = OffsetDateTime.now();

        String startDtStr = startDt.toLocalDate().toString();
        String endDtStr = endDt.toLocalDate().toString();

        JsonNode res = get("/loanItemSrch", Map.of(
                "startDt", startDtStr,
                "endDt", endDtStr,
                "pageNo", pageNo,
                "pageSize", pageSize
        ));

        int numFound = requireNumFound(res);

        List<BookPopularItem> books = new ArrayList<>();

        for (JsonNode item : res.path("docs")) {
            JsonNode d = item.path("doc");

            String isbn13 = text(d, "isbn13");
            if (isbn13 == null) continue;   // ISBN 없으면 상세로 못 넘어감

            books.add(new BookPopularItem(
                    num(d, "ranking"),
                    isbn13,
                    text(d, "bookname"),
                    text(d, "authors"),
                    text(d, "publisher"),
                    text(d, "publication_year"),
                    text(d, "bookImageURL"),
                    startDt,
                    endDt,
                    now
            ));
        }
        return new BookPopularPage(books, numFound);
    }

    // 지역·분야별 인기 대출도서 ISBN (캐시 미리 채우기용)
    // 학습참고서(부가기호 5: 중고등, 6: 초등)는 찾아볼 일이 적어 뺌
    // regionCode가 null이면 전국
    public List<String> fetchPopularIsbns(LocalDate startDt, LocalDate endDt, String regionCode, int kdc, int pageSize) {

        Map<String, Object> params = new HashMap<>(Map.of(
                "startDt", startDt.toString(),
                "endDt", endDt.toString(),
                "kdc", kdc,
                "pageNo", 1,
                "pageSize", pageSize
        ));
        if (regionCode != null) {
            params.put("region", regionCode);
        }

        JsonNode res = get("/loanItemSrch", params);

        requireNumFound(res);

        List<String> isbns = new ArrayList<>();

        for (JsonNode item : res.path("docs")) {
            JsonNode d = item.path("doc");

            String isbn13 = text(d, "isbn13");
            if (isbn13 == null) continue;

            String addition = text(d, "addition_symbol");
            if (addition != null && (addition.startsWith("5") || addition.startsWith("6"))) continue;

            isbns.add(isbn13);
        }
        return isbns;
    }

    //도서관 목록 호출
    public LibraryPage fetchLibraries(Region region, int pageNo, int pageSize) {

        JsonNode res = get("/libSrch", Map.of(
                "region", region.getRegionCode(),
                "dtl_region", region.getDtlRegionCode(),
                "pageNo", pageNo,
                "pageSize", pageSize
        ));

        int numFound = requireNumFound(res);

        List<Library> libraries = new ArrayList<>();

        for (JsonNode item : res.path("libs")) {
            libraries.add(toLibrary(item.path("lib")));
        }

        return new LibraryPage(libraries, numFound);
    }

    //도서 목록 호출
    public BookPage fetchBooks(String title, int pageNo, int pageSize) {

        JsonNode res = get("/srchBooks", Map.of(
                "title", title,
                "pageNo", pageNo,
                "pageSize", pageSize
        ));

        int numFound = requireNumFound(res);

        List<BookSearchItem> books = new ArrayList<>();

        for (JsonNode item : res.path("docs")) {
            JsonNode d = item.path("doc");

            String isbn13 = text(d, "isbn13");
            if (isbn13 == null) continue;   // ISBN 없으면 상세로 못 넘어감
            Integer loan = intValue(d, "loan_count");

            books.add(new BookSearchItem(
                    isbn13,
                    text(d, "bookname"),
                    text(d, "authors"),
                    text(d, "publisher"),
                    text(d, "publication_year"),
                    text(d, "bookImageURL"),
                    loan == null ? 0 : loan
            ));
        }
        return new BookPage(books, numFound);
    }

    //도서 상세정보 호출
    public Optional<Book> fetchBookByIsbn13(String isbn13) {

        JsonNode res = get("/srchDtlList", Map.of(
                "isbn13", isbn13
        ));

        JsonNode detail = res.path("detail");

        if (!detail.isArray() || detail.isEmpty()) {
            return Optional.empty();   // 없는 ISBN
        }

        JsonNode b = detail.get(0).path("book");
        return Optional.of(toBook(b));
    }

    private Book toBook(JsonNode b) {
        Book book = new Book();
        book.setIsbn13(text(b, "isbn13"));
        book.setTitle(text(b, "bookname"));
        book.setAuthors(text(b, "authors"));
        book.setPublisher(text(b, "publisher"));
        book.setPublicationYear(text(b, "publication_year"));
        book.setClassNo(text(b, "class_no"));
        book.setClassName(text(b, "class_nm"));
        book.setDescription(cleanHtml(text(b, "description")));
        book.setImageUrl(text(b, "bookImageURL"));
        return book;
    }

    //소장 도서관 지역별 호출
    public List<HoldingLibraryItem> fetchLibByBookInRegion(String isbn, Region r) {

        List<HoldingLibraryItem> result = new ArrayList<>();

        Map<String, Object> params = Map.of(
                "isbn", isbn,
                "region", r.getRegionCode(),
                "dtl_region", r.getDtlRegionCode()
        );

        try {
            for (String libCode : fetchLibCodes(params, 100)) {
                result.add(new HoldingLibraryItem(
                        isbn,
                        libCode,
                        r.getRegionCode(),
                        r.getDtlRegionCode()
                ));
            }
        } catch (ExternalApiException e) {
            throw new ExternalApiException("소장 도서관 조회 실패 isbn=" + isbn + " region=" + r, e);
        }

        return result;
    }

    // 소장 도서관 시도 단위 호출 (dtl_region 없이)
    // 서울·경기도 도서관 수가 500곳 미만이라 대부분 한 번에 옴
    public Set<String> fetchLibCodesBySido(String isbn, String regionCode) {
        try {
            return fetchLibCodes(Map.of("isbn", isbn, "region", regionCode), 500);
        } catch (ExternalApiException e) {
            throw new ExternalApiException("소장 도서관 조회 실패 isbn=" + isbn + " region=" + regionCode, e);
        }
    }

    // libSrchByBook 페이지를 끝까지 받아 도서관 코드 수집 (중복 제거)
    private Set<String> fetchLibCodes(Map<String, Object> baseParams, int pageSize) {

        Set<String> libCodes = new LinkedHashSet<>();

        int pageNo = 1;
        int received = 0;
        int expected = 0;

        while (true) {
            Map<String, Object> params = new HashMap<>(baseParams);
            params.put("pageNo", pageNo);
            params.put("pageSize", pageSize);

            JsonNode res = get("/libSrchByBook", params);

            int numFound = requireNumFound(res);
            if (pageNo == 1) expected = numFound;

            JsonNode libs = res.path("libs");
            if (!libs.isArray() || (numFound > 0 && libs.isEmpty())) {
                throw new ExternalApiException("정보나루 libSrchByBook 응답 형태가 올바르지 않습니다.");
            }

            // 더 이상 결과 없음
            if (libs.isEmpty()) {
                break;
            }

            received += libs.size();

            for (JsonNode item : libs) {

                String libCode = item.path("lib")
                        .path("libCode")
                        .asString();

                if (!libCode.isBlank()) {
                    libCodes.add(libCode);
                }
            }

            log.debug( "params={} page={} numFound={} 현재페이지={} 누적={}", baseParams, pageNo, numFound, libs.size(), libCodes.size());

            // 마지막 페이지
            if (pageNo * pageSize >= expected) {
                break;
            }

            pageNo++;
        }

        if (received < expected) {
            throw new ExternalApiException(
                    "정보나루 libSrchByBook 결과 누락 expected=" + expected + " received=" + received);
        }

        return libCodes;
    }

    //청구기호 호출
    public List<CallNumberCandidate> fetchCallNumber(String isbn13, String libCode, String dtlKdc) {

        List<CallNumberCandidate> candidates = new ArrayList<>();

        Map<String, Object> params = new HashMap<>();
        params.put("type", "ALL");
        params.put("libCode", libCode);
        params.put("isbn13", isbn13);
        params.put("pageSize", 100);
        if (dtlKdc != null) {
            params.put("dtl_kdc", dtlKdc);
        }

        JsonNode res = get("/itemSrch", params);
        int numFound = requireNumFound(res);

        JsonNode docs = res.path("docs");
        if (!docs.isArray() || (numFound > 0 && docs.isEmpty())) {
            throw new ExternalApiException("정보나루 itemSrch 응답 형태가 올바르지 않습니다.");
        }

        //여러 청구기호 후보 리스트로 전환
        for (JsonNode d : docs) {
            JsonNode doc = d.path("doc");
            String classNo = text(doc, "class_no");
            String regDate = text(doc, "reg_date");

            for (JsonNode wrapper : doc.path("callNumbers")) {
                JsonNode cn = wrapper.path("callNumber");

                candidates.add(new CallNumberCandidate(
                        classNo,
                        text(cn, "book_code"),
                        displayOrNull(text(cn, "separate_shelf_name")),
                        displayOrNull(text(cn, "shelf_loc_name")),
                        regDate
                ));
            }
        }
        return candidates;
    }

    // 청구기호 데이터 정제
    // 저장은 원본, 출력만 정제
    private static final Set<String> MEANINGLESS = Set.of("적용안함", "해당없음", "미적용", "없음", "-");

    private String displayOrNull(String value) {
        if (value == null || value.isBlank() || MEANINGLESS.contains(value.trim())) {
            return null;
        }
        return value;
    }

    //도서 소장/대출가능 여부
    public LoanStatus fetchLoanStatus(String isbn13, String libCode) {

        JsonNode res = get("/bookExist", Map.of(
                "libCode", libCode,
                "isbn13", isbn13
        ));

        JsonNode result = res.path("result");

        String hasBook = result.path("hasBook").asString();
        String loanAvailable = result.path("loanAvailable").asString();

        // Y 또는 N 이외의 값은 오류 처리
        if (!isValidYn(hasBook) || !isValidYn(loanAvailable)) {
            throw new ExternalApiException("대출 상태 조회 결과가 올바르지 않습니다.");
        }

        return new LoanStatus(
                isbn13,
                libCode,
                "Y".equals(hasBook),
                "Y".equals(loanAvailable)
        );
    }

    // Y/N 값 검증
    private boolean isValidYn(String value) {
        return "Y".equals(value) || "N".equals(value);
    }


    // 공통 호출
    private JsonNode get(String path, Map<String, Object> params) {

        String error = null;

        try {
            JsonNode root = data4LibraryRestClient.get()
                    .uri(b -> {
                        b.path(path)
                                .queryParam("authKey", authKey)
                                .queryParam("format", "json");
                        params.forEach(b::queryParam);
                        return b.build();
                    })
                    .retrieve()
                    .body(JsonNode.class);

            // 응답 없음
            if (root == null) {
                error = ApiMeter.EMPTY_RESPONSE;
                throw new ExternalApiException(
                        "정보나루 응답이 없습니다: " + path
                );
            }

            JsonNode res = root.path("response");

            // 응답 구조 검증
            if (!res.isObject()) {
                error = ApiMeter.INVALID_RESPONSE;
                throw new ExternalApiException(
                        "정보나루 응답 형식 오류: " + path
                );
            }

            // 정보나루 자체 오류
            JsonNode errCode = res.path("errCode");

            if (!errCode.isMissingNode() && !errCode.isNull()) {
                error = ApiMeter.API_RESPONSE_ERROR;
                throw new ExternalApiException(
                        "정보나루 API 오류: " + errCode.asString() + " " + res.path("error").asString()
                );
            }

            return res;

        } catch (RestClientException e) {
            error = ApiMeter.HTTP_ERROR;
            throw new ExternalApiException("정보나루 API 호출 실패: " + path, e);
        } finally {
            apiMeter.record("DATA4LIBRARY", path, error);
        }
    }

    private int requireNumFound(JsonNode res) {
        JsonNode node = res.path("numFound");

        if (!node.canConvertToInt() || node.intValue() < 0) {
            throw new ExternalApiException(
                    "정보나루 numFound 값이 올바르지 않습니다."
            );
        }

        return node.intValue();
    }

    // 변환
    private Library toLibrary(JsonNode lib) {
        Library l = new Library();
        l.setLibCode(text(lib, "libCode"));
        l.setName(text(lib, "libName"));
        l.setAddress(cleanHtml(text(lib, "address")));
        l.setTel(text(lib, "tel"));
        l.setFax(text(lib, "fax"));
        l.setHomepage(text(lib, "homepage"));
        l.setLatitude(doubleValue(lib, "latitude"));
        l.setLongitude(doubleValue(lib, "longitude"));
        l.setClosedDays(text(lib, "closed"));
        l.setOperatingTime(text(lib, "operatingTime"));
        l.setBookCount(intValue(lib, "BookCount"));
        return l;
    }

    private int num(JsonNode node, String field) {
        JsonNode value = node.get(field);

        if (value == null || value.isNull()) {
            return 0;
        }

        int num = Integer.parseInt(value.asString().trim());

        return num;
    }

    private String text(JsonNode node, String field) {
        JsonNode value = node.get(field);

        if (value == null || value.isNull()) {
            return null;
        }

        String text = value.asString().trim();

        return text.isEmpty() ? null : text;
    }

    private Double doubleValue(JsonNode node, String field) {
        String value = text(node, field);

        if (value == null) {
            return null;
        }

        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Integer intValue(JsonNode node, String field) {
        String value = text(node, field);

        if (value == null) {
            return null;
        }

        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String cleanHtml(String value) {

        if (value == null) {
            return null;
        }

        String cleaned = value
                .replaceAll("(?i)<br\\s*/?>", " ")
                .replaceAll("<[^>]*>", "");

        return HtmlUtils.htmlUnescape(cleaned).trim();
    }
}
