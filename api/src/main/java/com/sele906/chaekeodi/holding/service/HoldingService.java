package com.sele906.chaekeodi.holding.service;

import com.sele906.chaekeodi.book.domain.Book;
import com.sele906.chaekeodi.book.mapper.BookMapper;
import com.sele906.chaekeodi.cache.policy.CachePolicy;
import com.sele906.chaekeodi.cache.support.SingleFlight;
import com.sele906.chaekeodi.common.exception.BadRequestException;
import com.sele906.chaekeodi.common.exception.ExternalApiException;
import com.sele906.chaekeodi.common.exception.ServiceBusyException;
import com.sele906.chaekeodi.external.data4library.Data4LibraryClient;
import com.sele906.chaekeodi.holding.domain.*;
import com.sele906.chaekeodi.holding.mapper.HoldingMapper;
import com.sele906.chaekeodi.library.domain.LibrarySearchItem;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.jvm.ExecutorServiceMetrics;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import jakarta.annotation.PreDestroy;
import java.util.concurrent.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.*;

@Slf4j
@Service
public class HoldingService {

    private final TransactionTemplate tx;
    private final BookMapper bookMapper;
    private final HoldingMapper holdingMapper;
    private final Data4LibraryClient client;

    // 진행 중인 대출 상태 조회 (같은 키는 하나만 실행)
    private final SingleFlight singleFlight;

    // 외부 API 동시 호출 최대 20개
    private static final int POOL_SIZE = 20;

    // 대기열이 이만큼 밀려 있으면 새 외부 API 작업을 받지 않고 503
    // 20스레드 × 호출 약 0.5초 ≈ 초당 40건 → 200건이면 약 5초치 (대기 제한 10초 안에 끝날 양)
    private static final int BUSY_QUEUE_SIZE = 200;

    // 대기열 최대 길이 (안전장치: 위 확인 뒤 한 요청이 한 번에 올리는 작업까지 감안)
    private static final int MAX_QUEUE_SIZE = 1000;

    private final ExecutorService pool;

    // 대기열 길이 확인용 (pool은 지표 수집용으로 감싼 것)
    private final ThreadPoolExecutor executor;

    public HoldingService(TransactionTemplate tx, BookMapper bookMapper, HoldingMapper holdingMapper,
                          Data4LibraryClient client, SingleFlight singleFlight, MeterRegistry meterRegistry) {
        this.tx = tx;
        this.bookMapper = bookMapper;
        this.holdingMapper = holdingMapper;
        this.client = client;
        this.singleFlight = singleFlight;

        // 대기열 길이 제한 (newFixedThreadPool은 대기열이 무제한이라 요청이 몰리면 수천 개 쌓임)
        this.executor = new ThreadPoolExecutor(
                POOL_SIZE, POOL_SIZE, 0L, TimeUnit.MILLISECONDS,
                new LinkedBlockingQueue<>(MAX_QUEUE_SIZE));

        // meterRegistry가 주입된 뒤에 풀을 감싸야 d4l-pool 지표가 등록됨 (필드 초기화에선 아직 null)
        this.pool = ExecutorServiceMetrics.monitor(meterRegistry, executor, "d4l-pool");
    }

    // 대기열이 밀려 있으면 외부 API 작업을 올리기 전에 바로 거절 (일부만 올리고 실패하지 않게)
    // 책 상세처럼 한 번에 끝나는 조회용. 동선 계산은 RouteService가 동시 계산 수로 제한
    private void checkNotBusy() {
        if (executor.getQueue().size() >= BUSY_QUEUE_SIZE) {
            throw new ServiceBusyException("요청이 많아 처리할 수 없습니다. 잠시 후 다시 시도해 주세요.");
        }
    }

    // 풀에 작업 올리기 (대기열이 꽉 차 거절되면 503)
    private <T> CompletableFuture<T> submit(Supplier<T> task) {
        try {
            return CompletableFuture.supplyAsync(task, pool);
        } catch (RejectedExecutionException e) {
            throw new ServiceBusyException("요청이 많아 처리할 수 없습니다. 잠시 후 다시 시도해 주세요.", e);
        }
    }

    @PreDestroy
    public void shutdownPool() {
        pool.shutdown();
    }

    public LibrarySearchByBookResponse searchLibByBook(String isbn13, LibrarySearchByBookRequest req) {

        // 1. 필요한 지역 목록 (위치 or 요청값)
        List<Region> regions = resolveRegions(req);

        if (regions.isEmpty()) {
            return new LibrarySearchByBookResponse(List.of(), 0);
        }

        // 2. 지역 캐시
        refreshStaleRegions(isbn13, regions);
        List<String> libCodes = holdingMapper.getHoldingLibCodes(isbn13, regions);

        if (libCodes.isEmpty()) {
            return new LibrarySearchByBookResponse(List.of(), 0);
        }

        req.setLibCodes(libCodes);

        // 3. 위치로 필터
        List<LibrarySearchItem> libraries = holdingMapper.searchLibByDistance(req);

        return new LibrarySearchByBookResponse(libraries,libraries.size());
    }

    //필요한 지역 목록 가져오기
    private List<Region> resolveRegions(LibrarySearchByBookRequest req) {

        if (req.getLatitude() != null && req.getLongitude() != null) {
            return holdingMapper.findRegionsNear(req.getLatitude(), req.getLongitude(), req.getRadius());
        }

        if (req.getRegionCode() != null && req.getDtlRegionCode() != null) {
            return List.of(new Region(req.getRegionCode(), req.getDtlRegionCode()));
        }

        throw new BadRequestException("위치 또는 지역 코드가 필요합니다.");
    }

    public CallNumberResponse getCallNumber(String isbn13, String libCode) {

        // 1. 캐시 조회
        BookCallNumber cached = holdingMapper.findCallNumber(libCode, isbn13);

        //있으면 바로 출력
        List<BookCallNumberItem> hit = freshCachedItems(cached);
        if (hit != null) {
            return toResponse(cached.getStatus(), hit);
        }

        // 2. dtl_kdc 반환
        Book book = bookMapper.getBookByIsbn13(isbn13);
        String dtlKdc = (book == null) ? null : toDtlKdc(book.getClassNo());

        // 3. 외부 호출 + 저장 (같은 책·도서관은 동시에 한 번만)
        try {
            List<BookCallNumberItem> items = singleFlight.run("callno:" + isbn13 + ":" + libCode,
                    () -> fetchAndSaveCallNumber(isbn13, libCode, dtlKdc));

            return toResponse(items.isEmpty() ? "NOT_FOUND" : "OK", items);

        } catch (Exception e) {

            //실패  → status=ERROR 저장
            log.warn("청구기호 조회 실패 isbn={} libCode={}", isbn13, libCode, e);

            // 오래됐어도 기존 OK 캐시가 있으면 ERROR로 덮어쓰지 말고 그걸 반환
            if (cached != null && "OK".equals(cached.getStatus())) {

                List<BookCallNumberItem> itemList = holdingMapper.findCallNumberItems(cached.getLibCode(), cached.getIsbn13());

                return toResponse("OK", itemList);
            }

            // 실패는 저장하지 않고 이번 응답만 ERROR로
            return toResponse("ERROR", List.of());
        }
    }

    // 청구기호 외부 조회 후 캐시 저장
    private List<BookCallNumberItem> fetchAndSaveCallNumber(String isbn13, String libCode, String dtlKdc) {

        // 이중 확인: 앞사람이 방금 저장했으면 그 값을 그대로 사용
        List<BookCallNumberItem> hit = freshCachedItems(holdingMapper.findCallNumber(libCode, isbn13));
        if (hit != null) {
            return hit;
        }

        List<CallNumberCandidate> candidates = client.fetchCallNumber(isbn13, libCode, dtlKdc);

        // 분류번호로 좁혀서 못 찾았으면 조건 없이 재조회
        if (candidates.isEmpty() && dtlKdc != null) {
            candidates = client.fetchCallNumber(isbn13, libCode, null);
        }

        //청구기호 정렬 및 그룹화
        List<BookCallNumberItem> items = groupAndSort(candidates, libCode, isbn13);

        BookCallNumber header = new BookCallNumber();
        header.setLibCode(libCode);
        header.setIsbn13(isbn13);
        header.setStatus(items.isEmpty() ? "NOT_FOUND" : "OK");

        tx.executeWithoutResult(s -> {
            holdingMapper.upsertCallNumber(header);
            holdingMapper.deleteCallNumberItems(libCode, isbn13);
            if (!items.isEmpty()) {
                holdingMapper.insertCallNumberItems(items);
            }
        });

        return items;
    }

    // 신선한 캐시가 있으면 아이템 목록, 없으면 null
    private List<BookCallNumberItem> freshCachedItems(BookCallNumber cached) {
        if (cached == null || !CachePolicy.isFresh(cached)) {
            return null;
        }
        return "OK".equals(cached.getStatus())
                ? holdingMapper.findCallNumberItems(cached.getLibCode(), cached.getIsbn13())
                : List.of();
    }

    //class_no에서 앞 2자리 반환
    private String toDtlKdc(String classNo) {
        if (classNo == null) return null;
        String digits = classNo.replaceAll("[^0-9]", "");
        return digits.length() >= 2 ? digits.substring(0, 2) : null;
    }

    // 청구기호 응답 객체 생성
    private CallNumberResponse toResponse(String status, List<BookCallNumberItem> items) {
        List<CallNumberItem> list = new ArrayList<>();

        //청구기호 형식
        for (var item : items) {

            List<String> parts = new ArrayList<>();

            //분류번호 유효성검사
            // "null-정67ㅊ" 방지
            if (item.getClassNo() != null && !item.getClassNo().isBlank()) {
                parts.add(item.getClassNo());
            }

            //도서기호 유효성검사
            //"813.7-null" 방지
            if (item.getBookCode() != null && !item.getBookCode().isBlank()) {
                parts.add(item.getBookCode());
            }

            String callNumber = String.join("-", parts);

            //배가위치 유효성검사
            if (item.getSeparateShelfName() != null && !item.getSeparateShelfName().isBlank()) {
                callNumber = item.getSeparateShelfName() + " " + callNumber;
            }

            CallNumberItem converted = new CallNumberItem(callNumber, item.getShelfLocName(), item.getCopyCount());
            list.add(converted);
        }

        return new CallNumberResponse(status, list);
    }

    //청구기호 그룹화 및 정렬
    private List<BookCallNumberItem> groupAndSort(List<CallNumberCandidate> candidates, String libCode, String isbn13) {

        //유효성 검사
        if (candidates == null || candidates.isEmpty()) return List.of();

        // 같은 위치끼리 묶기
        Map<String, List<CallNumberCandidate>> groups = new LinkedHashMap<>();

        for (CallNumberCandidate c : candidates) {

            String key = c.groupKey();

            if (!groups.containsKey(key)) {
                groups.put(key, new ArrayList<>());
            }

            groups.get(key).add(c);
        }

        // 그룹 → 아이템
        List<BookCallNumberItem> items = new ArrayList<>();

        for (List<CallNumberCandidate> group : groups.values()) {

            CallNumberCandidate first = group.get(0);

            BookCallNumberItem item = new BookCallNumberItem(
                    libCode,
                    isbn13,
                    0,
                    first.getClassNo(),
                    first.getBookCode(),
                    first.getSeparateShelfName(),
                    first.getShelfLocName(),
                    group.size(),
                    latestRegDate(group)
            );

            items.add(item);
        }

        // 복본 많은 순 → 최신 등록순
        items.sort((a, b) -> {
            if (a.getCopyCount() != b.getCopyCount()) {
                return Integer.compare(b.getCopyCount(), a.getCopyCount());
            }
            return b.getLatestRegDate().compareTo(a.getLatestRegDate());
        });

        for (int i = 0; i < items.size(); i++) {
            items.get(i).setSeq(i);
        }
        return items;
    }

    //그룹에서 최신 날짜 찾기
    private String latestRegDate(List<CallNumberCandidate> group) {

        String latestDate = "";

        for (CallNumberCandidate candidate : group) {

            String regDate = candidate.getRegDate();

            // 등록일이 없는 데이터는 무시
            if (regDate == null) {
                continue;
            }

            // 지금까지 본 날짜보다 최신이면 교체
            if (regDate.compareTo(latestDate) > 0) {
                latestDate = regDate;
            }
        }

        return latestDate;
    }

    // ISBN별 소장 도서관 목록 조회 (동선 계산 전용, 받을지는 RouteService가 동시 계산 수로 판단)
    public Map<String, List<String>> getHoldingLibCodes(List<String> isbns, List<Region> regions) {

        if (isbns == null || isbns.isEmpty() || regions == null || regions.isEmpty()) {
            return Map.of();
        }

        // 캐시가 없는 지역만 시도 단위로 API 호출 후 DB 갱신
        // 1. 책별로 다시 받아야 하는 시도
        Map<String, Set<String>> staleByIsbn = new LinkedHashMap<>();

        for (String isbn : new LinkedHashSet<>(isbns)) {
            Set<String> sidos = staleSidos(isbn, regions);
            if (!sidos.isEmpty()) {
                staleByIsbn.put(isbn, sidos);
            }
        }

        // 2. 책마다 기다리지 않고 모든 책×시도 작업을 먼저 올린 뒤 한 번만 대기
        List<CompletableFuture<Void>> futures = new ArrayList<>();

        for (var entry : staleByIsbn.entrySet()) {
            for (String regionCode : entry.getValue()) {
                futures.add(submitSidoRefresh(entry.getKey(), regionCode));
            }
        }

        await(CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])));

        // ISBN 여러 개를 DB에서 한 번에 조회
        return holdingMapper
                .getHoldingLibCodesBulk(isbns, regions)
                .stream()
                .collect(Collectors.groupingBy(
                        HoldingLibraryItem::getIsbn13,
                        Collectors.mapping(
                                HoldingLibraryItem::getLibCode,
                                Collectors.toList()
                        )
                ));
    }

    // ISBN + 도서관별 대출 상태 개별 조회
    public LoanStatusResponse getLoanStatus(String isbn13, String libCode) {
        BookLib key = new BookLib(isbn13, libCode);
        return Optional.ofNullable(getLoanStatuses(List.of(key)).get(key))
                .map(s -> new LoanStatusResponse(s.isBookExists(), s.isLoanAvailable(), "OK"))
                .orElse(new LoanStatusResponse(false, false, "ERROR"));
    }

    // ISBN + 도서관별 대출 상태 묶음 조회
    public Map<BookLib, LoanStatus> getLoanStatuses(Collection<BookLib> keys) {

        if (keys == null || keys.isEmpty()) {
            return Map.of();
        }

        // 유효한 캐시를 DB에서 한 번에 조회
        Map<BookLib, LoanStatus> result = new HashMap<>();

        List<LoanStatus> cached = holdingMapper.getFreshStatuses(keys, CachePolicy.LOAN_STATUS.freshSince());

        for (LoanStatus s : cached) {
            BookLib key = new BookLib(s.getIsbn13(), s.getLibCode());
            result.put(key, s);
        }

        // 캐시가 없는 항목만 API 호출
        List<BookLib> missKeys = keys.stream().filter(k -> !result.containsKey(k)).toList();

        //대출상태 개별 호출 > 스레드풀 사용X
        if (missKeys.size() == 1) {
            BookLib key = missKeys.get(0);
            try {
                result.put(key, fetchOnce(key));
            } catch (Exception e) {
                log.warn("대출여부 조회 실패, 건너뜀 {}", key, e);
            }
            return result;
        }

        //대출상태 여러개 호출 > 스레드풀 사용O
        // 동선 계산 중간 라운드에서 거절하지 않도록 여기선 대기열을 확인하지 않음 (RouteService가 시작 시 판단)
        Map<BookLib, CompletableFuture<LoanStatus>> misses = new LinkedHashMap<>();

        for (BookLib key : missKeys) {
            misses.put(key, submit(() -> fetchOnce(key)));
        }

        // 저장 끝난 결과 수집
        for (var entry : misses.entrySet()) {
            try {
                BookLib key = entry.getKey();
                LoanStatus status = await(entry.getValue());
                result.put(key, status);
            } catch (Exception e) {
                log.warn("대출여부 조회 실패, 건너뜀 {}", entry.getKey(), e);
            }
        }

        return result;
    }

    // 같은 키는 동시에 한 번만 호출하고 저장
    private LoanStatus fetchOnce(BookLib key) {
        return singleFlight.run("loan:" + key.getIsbn13() + ":" + key.getLibCode(), () -> {

            // 이중 확인: 앞사람이 방금 저장했으면 그 값을 그대로 사용
            List<LoanStatus> fresh = holdingMapper.getFreshStatuses(List.of(key), CachePolicy.LOAN_STATUS.freshSince());
            if (!fresh.isEmpty()) {
                return fresh.get(0);
            }

            LoanStatus status = fetchValidated(key);
            holdingMapper.upsertStatus(status);
            return status;
        });
    }

    private LoanStatus fetchValidated(BookLib key) {
        LoanStatus status = client.fetchLoanStatus(key.getIsbn13(), key.getLibCode());
        if (status == null) {
            throw new ExternalApiException("대출 상태 응답 없음: " + key);
        }
        if (!Objects.equals(status.getIsbn13(), key.getIsbn13())
                || !Objects.equals(status.getLibCode(), key.getLibCode())) {
            throw new ExternalApiException("대출 상태 응답의 ISBN/도서관 코드 불일치: " + key);
        }
        return status;
    }

    /*
     * 시도 단위 소장 도서관 캐시 갱신 (동선 계산 전용)
     * - 만료된 구가 하나라도 있는 시도를 dtl_region 없이 한 번에 조회
     * - 응답엔 구 코드가 없어서 library 테이블로 구를 찾아 저장
     * - 시도 전체를 받았으니 그 시도의 구 전체를 조회 완료로 기록
     * 책 상세(searchLibByBook)는 반경이 작아 구 단위(startRegionRefreshes)를 그대로 사용
     */
    private Set<String> staleSidos(String isbn13, List<Region> regions) {

        Set<String> staleSidos = new LinkedHashSet<>();

        if (regions == null || regions.isEmpty()) { return staleSidos; }

        // 최근 30일 내 확인한 구
        Set<Region> fresh = holdingMapper.findFreshRegions(isbn13, regions, CachePolicy.HOLDING.freshSince());

        // 만료된 구가 있는 시도
        for (Region region : regions) {
            if (!fresh.contains(region)) {
                staleSidos.add(region.getRegionCode());
            }
        }
        return staleSidos;
    }

    private CompletableFuture<Void> submitSidoRefresh(String isbn13, String regionCode) {
        return submit(() ->
                // warmSido와 같은 키·같은 결과 타입(Boolean): 진행 중 결과를 서로 나눠 받음
                singleFlight.run("holding-sido:" + isbn13 + ":" + regionCode,
                        () -> refreshSido(isbn13, regionCode))
        ).thenAccept(called -> {}).exceptionally(e -> {
            log.warn("소장 조회 실패, 건너뜀 isbn={} region={}", isbn13, regionCode, e);
            return null;
        });
    }

    // 캐시 미리 채우기용: 시도 하나를 지금 스레드에서 갱신 (이미 신선하면 호출 안 함)
    // 반환: 정보나루를 불렀으면 true
    public boolean warmSido(String isbn13, String regionCode) {
        return Boolean.TRUE.equals(singleFlight.run("holding-sido:" + isbn13 + ":" + regionCode,
                () -> refreshSido(isbn13, regionCode)));
    }

    // 반환: 정보나루를 불렀으면 true
    private boolean refreshSido(String isbn13, String regionCode) {

        // 시도에 속한 구 전체
        List<Region> dtlRegions = holdingMapper.findDtlRegionsInSido(regionCode);

        if (dtlRegions.isEmpty()) { return false; }

        // 이중 확인: 앞사람이 방금 시도 전체를 저장했으면 생략
        Set<Region> fresh = holdingMapper.findFreshRegions(isbn13, dtlRegions, CachePolicy.HOLDING.freshSince());
        if (fresh.size() == dtlRegions.size()) {
            return false;
        }

        Set<String> libCodes = client.fetchLibCodesBySido(isbn13, regionCode);

        // 도서관 코드 → 시도·구 (library 테이블에 없는 도서관은 후보가 될 수 없어 버림)
        List<HoldingLibraryItem> items = new ArrayList<>();

        if (!libCodes.isEmpty()) {
            for (HoldingLibraryItem item : holdingMapper.findLibraryRegions(libCodes)) {
                if (!regionCode.equals(item.getRegionCode())) { continue; }
                item.setIsbn13(isbn13);
                items.add(item);
            }
        }

        // 시도 하나의 캐시 교체를 트랜잭션으로 처리
        tx.executeWithoutResult(status -> {
            holdingMapper.deleteHoldingsInSido(isbn13, regionCode);

            if (!items.isEmpty()) {
                holdingMapper.insertHoldings(items);
            }

            // 소장 도서관이 0곳인 구도 조회 완료 기록
            holdingMapper.upsertRegionFetches(isbn13, dtlRegions);
        });
        return true;
    }

    // 지역별 소장 도서관 캐시 갱신 (끝날 때까지 대기)
    public void refreshStaleRegions(String isbn13, List<Region> regions) {
        List<CompletableFuture<Void>> futures = startRegionRefreshes(isbn13, regions);

        // 모든 지역의 갱신 작업이 끝날 때까지 대기
        await(CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])));
    }

    // 지역별 소장 도서관 캐시 갱신 작업을 올리기만 하고 대기는 호출한 쪽에서
    private List<CompletableFuture<Void>> startRegionRefreshes(String isbn13, List<Region> regions) {

        List<CompletableFuture<Void>> futures = new ArrayList<>();

        if (regions == null || regions.isEmpty()) { return futures; }

        // 최근 30일 내 확인한 지역
        Set<Region> fresh = holdingMapper.findFreshRegions(isbn13, regions, CachePolicy.HOLDING.freshSince());

        // 캐시가 없거나 만료된 지역
        List<Region> stale = new ArrayList<>();
        for (Region region : new LinkedHashSet<>(regions)) {
            if (!fresh.contains(region)) { stale.add(region); }
        }

        // 외부 호출이 필요할 때만, 올리기 전에 대기열 확인
        if (!stale.isEmpty()) {
            checkNotBusy();
        }

        for (Region region : stale) {

            CompletableFuture<Void> future = submit(() ->

            singleFlight.run("holding:" + isbn13 + ":" + region.getRegionCode() + ":" + region.getDtlRegionCode(),
                    () -> {

                        // 요청이 많이 들어올경우 지역 계산 등으로 요청 간 시간차 발생
                        // 이중 확인: 앞사람이 방금 저장했으면 그 값을 그대로 사용
                        //  db 한번더 조회하게 해서 불필요한 api 호출 줄이기
                        if (holdingMapper.findFreshRegions(isbn13, List.of(region), CachePolicy.HOLDING.freshSince()).contains(region)) {
                            return (Void) null;
                        }

                        List<HoldingLibraryItem> items = client.fetchLibByBookInRegion(isbn13,region);

                        if (items == null) {
                            throw new ExternalApiException("소장 도서관 응답 없음: " + isbn13 + ", " + region);
                        }

                        // 한 지역의 캐시 교체를 트랜잭션으로 처리
                        tx.executeWithoutResult(status -> {
                            holdingMapper.deleteHoldings(isbn13, region);

                            if (!items.isEmpty()) {
                                holdingMapper.insertHoldings(items);
                            }

                            // 소장 도서관이 0곳이어도 조회 완료 기록
                            holdingMapper.upsertRegionFetch(isbn13, region);

                        });

                        return (Void) null;

                    }
            )).exceptionally(e -> {
                log.warn("소장 조회 실패, 건너뜀 isbn={} region={}", isbn13, region, e);
                return null;
            });

            futures.add(future);
        }

        return futures;
    }

    // 4. 비동기 작업 결과 가져오기
    private <T> T await(CompletableFuture<T> future) {
        try {
            return future.orTimeout(10, TimeUnit.SECONDS).join();
        } catch (CompletionException e) {
            if (e.getCause() instanceof ExternalApiException apiException) {
                throw apiException;
            }
            throw e;
        }
    }
}
