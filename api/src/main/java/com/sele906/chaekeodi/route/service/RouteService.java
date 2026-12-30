package com.sele906.chaekeodi.route.service;

import com.sele906.chaekeodi.book.support.BookTextCleaner;
import com.sele906.chaekeodi.common.exception.BadRequestException;
import com.sele906.chaekeodi.common.exception.ServiceBusyException;
import com.sele906.chaekeodi.holding.domain.LoanStatus;
import com.sele906.chaekeodi.holding.domain.Region;
import com.sele906.chaekeodi.holding.service.HoldingService;
import com.sele906.chaekeodi.holding.domain.BookLib;
import com.sele906.chaekeodi.route.domain.*;
import com.sele906.chaekeodi.route.mapper.RouteMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.Semaphore;

@Service
@RequiredArgsConstructor
public class RouteService {

    private final RouteMapper routeMapper;
    private final HoldingService holdingService;

    // 대출 상태 확인 첫 라운드에 묻는 도서관 수 (RoutePlanner 최대 방문 수와 같게)
    // 다음 라운드부터는 2배씩 늘림
    private static final int FIRST_ROUND_LIBS = 3;

    // 동시에 계산하는 동선 수 제한
    // 캐시 없는 동선 1건 ≈ 외부 호출 약 94건, 외부 API 스레드풀은 초당 약 40건
    // → 3건이면 약 280건, 7초치라 대기 제한(10초) 안에 끝남
    // 부하테스트(route-miss, 5분): 3건 → 성공 53건·평균 9.4초 / 4건 → 성공 50건·평균 13.6초
    //   스레드풀이 이미 3건에서 거의 다 차서, 늘려도 처리량은 같고 서로 나눠 쓰느라 느려지기만 함
    // 대기열 길이는 뒤에 올라올 대출 여부 라운드를 몰라서 시작 시 판단 기준으로 쓰지 않음
    private static final int MAX_CONCURRENT_ROUTES = 3;
    private final Semaphore routeSlots = new Semaphore(MAX_CONCURRENT_ROUTES);

    /*
     * 동선 계산 흐름
     * 1. 반경 내 도서관·지역 조회 (RouteMapper)
     * 2. 책별 소장 도서관 (HoldingService.getHoldingLibCodes → holding_region/library 캐시)
     * 3. 책×도서관 대출 여부, 필요한 만큼만 (HoldingService.getLoanStatuses → book_status 캐시)
     * 4. 경로 계산 (RoutePlanner) → 경로 도서관의 미확인 책만 추가 확인 후 한 번 더 계산
     */
    public RouteResponse getCalcRoute(RouteRequest request) {

        if (request.getLatitude() == null || request.getLongitude() == null) {
            throw new BadRequestException("경로 계산에는 위치 정보가 필요합니다.");
        }

        // 동시에 계산 중인 동선이 가득 차면 시작하기 전에 바로 거절 (503)
        // 받은 요청은 중간 라운드에서 거절하지 않고 끝까지 처리
        if (!routeSlots.tryAcquire()) {
            throw new ServiceBusyException("요청이 많아 처리할 수 없습니다. 잠시 후 다시 시도해 주세요.");
        }

        try {
            return calcRoute(request);
        } finally {
            routeSlots.release();
        }
    }

    private RouteResponse calcRoute(RouteRequest request) {

        List<String> borrowList = request.getIsbns();

        // 1. 사용자 반경 내 도서관 조회
        List<CandidateLibrary> libraries = routeMapper.searchLibraries(request);

        if (libraries.isEmpty()) {
            return new RouteResponse(null, null, List.of(), toBookSummaries(borrowList), List.of());
        }

        // 2. 반경 내 도서관의 지역 코드 수집 (중복 제거)
        Set<Region> regions = new HashSet<>();

        for (CandidateLibrary lib : libraries) {

            String regionCode = lib.getRegionCode();
            String dtlRegionCode = lib.getDtlRegionCode();

            if (regionCode != null && dtlRegionCode != null) {
                Region region = new Region(regionCode, dtlRegionCode);
                regions.add(region);
            }
        }

        // 3. 도서관 코드로 정보 조회 (반경 내 도서관인지 확인할 때도 사용)
        Map<String, CandidateLibrary> libByCode = new HashMap<>();
        for (CandidateLibrary lib : libraries) {
            libByCode.put(lib.getLibCode(), lib);
        }

        // 4. 빌릴 책들의 소장 도서관 조회
        // 4-1. 중복 ISBN 제거
        List<String> uniqueIsbns = borrowList.stream().distinct().toList();

        // 소장 도서관 캐시 조회
        Map<String, List<String>> holdings = holdingService.getHoldingLibCodes(uniqueIsbns, new ArrayList<>(regions));

        // 4-2. 반경 내 도서관별로 요청한 책 중 소장한 책
        Map<String, Set<String>> booksByLib = new HashMap<>();

//        booksByLib 예시
//        A 도서관 -> isbn A, isbn B , ...
//        B 도서관 -> isbn B, isbn C , ...

        for (String isbn : uniqueIsbns) {
            for (String libCode : holdings.getOrDefault(isbn, List.of())) {
                // 사용자 반경 내 도서관만 확인
                if (!libByCode.containsKey(libCode)) { continue; }
                booksByLib.computeIfAbsent(libCode, k -> new LinkedHashSet<>()).add(isbn);
            }
        }

        // 5. 대출 상태 조회 (필요한 만큼만)
        Map<BookLib, LoanStatus> statuses = new HashMap<>();
        Set<BookLib> checked = new HashSet<>();

        checkUntilFound(booksByLib, libByCode, statuses, checked);

        // 6. 경우의 수 + 경로 계산
        Map<String, Set<String>> availableByLibrary = toAvailableByLibrary(statuses);
        RoutePlan plan = RoutePlanner.plan(request.getLatitude(), request.getLongitude(), libByCode, availableByLibrary);

        // 7. 정해진 경로의 도서관에서 아직 확인 안 한 책을 마저 확인
        // 예) 책 A를 X 도서관에서 찾아서 Y에는 안 물어봤는데, 경로가 Y로 정해진 경우
        Set<String> routeLibs = new HashSet<>();
        if (plan.single() != null) { routeLibs.add(plan.single().libCode()); }
        for (RoutePlan.PlannedStop stop : plan.stops()) { routeLibs.add(stop.libCode()); }

        Set<BookLib> extraKeys = uncheckedKeys(routeLibs, booksByLib, checked);

        if (!extraKeys.isEmpty()) {
            fetchStatuses(extraKeys, statuses, checked);

            // 새로 찾은 책까지 넣어서 한 번만 다시 계산 (다시 확인하진 않음)
            availableByLibrary = toAvailableByLibrary(statuses);
            plan = RoutePlanner.plan(request.getLatitude(), request.getLongitude(), libByCode, availableByLibrary);
        }

        // 8. ISBN별 대출 상태 분류
        // 반경 내에 소장은 하지만 전부 대출 중인 ISBN
        List<String> isbnsOnLoanNearby = new ArrayList<>();

        // 반경 내 도서관에서 찾지 못한 ISBN 목록
        List<String> isbnsnotFoundNearbyNearby = new ArrayList<>();

        for (String isbn : uniqueIsbns) {

            boolean availableNearby = false;
            boolean heldNearby = false;

            for (LoanStatus s : statuses.values()) {

                if (!isbn.equals(s.getIsbn13()) || !s.isBookExists()) { continue; }

                heldNearby = true;

                if (s.isLoanAvailable()) {
                    availableNearby = true;
                    break;
                }
            }

            // 대출 가능처를 못 찾은 책은 소장 도서관을 전부 확인한 상태
            if (!availableNearby) {
                if (heldNearby) {
                    isbnsOnLoanNearby.add(isbn);
                } else {
                    isbnsnotFoundNearbyNearby.add(isbn);
                }
            }
        }

        return toResponse(
                plan,
                libByCode,
                isbnsOnLoanNearby,
                isbnsnotFoundNearbyNearby,
                plan.uncoveredBooks()
        );
    }

    /*
     * 대출 상태를 필요한 만큼만 조회
     * - 요청한 책을 많이 가진 도서관 → 가까운 도서관 순으로 첫 라운드 FIRST_ROUND_LIBS곳 확인
     * - 책마다 대출 가능처를 하나 찾으면 그 책은 더 묻지 않음
     * - 못 찾은 책은 그 책을 가진 도서관을 전부 확인할 때까지 계속 (희귀한 책도 놓치지 않음)
     * - 라운드는 차례대로라, 어디서나 대출 중인 책 때문에 길어지지 않게 라운드마다 2배씩 (3 → 6 → 12 …)
     */
    private void checkUntilFound(
            Map<String, Set<String>> booksByLib,
            Map<String, CandidateLibrary> libByCode,
            Map<BookLib, LoanStatus> statuses,
            Set<BookLib> checked
    ) {
        List<String> libOrder = new ArrayList<>(booksByLib.keySet());
        libOrder.sort(
                Comparator.comparingInt((String code) -> booksByLib.get(code).size()).reversed()
                        .thenComparingDouble(code -> distanceOf(libByCode.get(code)))
        );

        // 대출 가능처를 찾은 책
        Set<String> found = new HashSet<>();

        int roundLibs = FIRST_ROUND_LIBS;

        while (true) {

            // 이번 라운드에 확인할 책×도서관
            Set<BookLib> keys = new LinkedHashSet<>();
            int libCount = 0;

            for (String libCode : libOrder) {

                if (libCount == roundLibs) { break; }

                boolean picked = false;

                for (String isbn : booksByLib.get(libCode)) {
                    BookLib key = new BookLib(isbn, libCode);
                    if (found.contains(isbn) || checked.contains(key)) { continue; }
                    keys.add(key);
                    picked = true;
                }

                if (picked) { libCount++; }
            }

            // 모든 책을 찾았거나, 못 찾은 책의 도서관을 전부 확인함
            if (keys.isEmpty()) { break; }

            for (LoanStatus s : fetchStatuses(keys, statuses, checked).values()) {
                if (s.isBookExists() && s.isLoanAvailable()) {
                    found.add(s.getIsbn13());
                }
            }

            roundLibs *= 2;
        }
    }

    // 조회하고 결과·확인 여부 기록 (실패한 항목도 다시 묻지 않음)
    private Map<BookLib, LoanStatus> fetchStatuses(
            Set<BookLib> keys,
            Map<BookLib, LoanStatus> statuses,
            Set<BookLib> checked
    ) {
        checked.addAll(keys);
        Map<BookLib, LoanStatus> result = holdingService.getLoanStatuses(keys);
        statuses.putAll(result);
        return result;
    }

    // 경로 도서관이 가진 책 중 아직 확인 안 한 것
    private Set<BookLib> uncheckedKeys(
            Set<String> libCodes,
            Map<String, Set<String>> booksByLib,
            Set<BookLib> checked
    ) {
        Set<BookLib> keys = new LinkedHashSet<>();

        for (String libCode : libCodes) {
            for (String isbn : booksByLib.getOrDefault(libCode, Set.of())) {
                BookLib key = new BookLib(isbn, libCode);
                if (!checked.contains(key)) { keys.add(key); }
            }
        }
        return keys;
    }

    // 도서관별 대출 가능한 ISBN
    private Map<String, Set<String>> toAvailableByLibrary(Map<BookLib, LoanStatus> statuses) {

        Map<String, Set<String>> availableByLibrary = new HashMap<>();

        for (LoanStatus s : statuses.values()) {
            if (s.isBookExists() && s.isLoanAvailable()) {
                availableByLibrary
                        .computeIfAbsent(s.getLibCode(), k -> new HashSet<>())
                        .add(s.getIsbn13());
            }
        }
        return availableByLibrary;
    }

    private double distanceOf(CandidateLibrary lib) {
        return lib.getDistance() == null ? Double.MAX_VALUE : lib.getDistance();
    }

    private RouteResponse toResponse(
            RoutePlan plan,
            Map<String, CandidateLibrary> libByCode,
            List<String> onLoanNearby,
            List<String> notFoundNearby,
            List<String> uncoveredBooks
    ) {

        // 1. 한 곳만 방문하는 계획
        RouteResponse.bestSingleLibrary bestSingleLibrary = null;

        if (plan.single() != null) {

            RoutePlan.Single single = plan.single();
            CandidateLibrary lib = libByCode.get(single.libCode());

            // 한 도서관에서 빌리지 못하는 책
            // 다른 도서관에서 대출 가능하거나, 주변에 없거나, 대출 중인 책
            Set<String> missing = new LinkedHashSet<>(single.missingIsbns());
            missing.addAll(onLoanNearby);
            missing.addAll(notFoundNearby);

            bestSingleLibrary = new RouteResponse.bestSingleLibrary(
                    lib.getLibCode(),
                    lib.getName(),
                    lib.getLatitude(),
                    lib.getLongitude(),
                    single.distanceKm(),
                    toBookSummaries(single.isbns()),
                    toBookSummaries(missing)
            );
        }

        // 2. 전체 방문 경로
        RouteResponse.allAvailableBooksRoute allAvailableBooksRoute = null;

        if (plan.stops() != null && !plan.stops().isEmpty()) {

            List<RouteResponse.Stop> stops = new ArrayList<>();

            int order = 1;
            int borrowableBookCount = 0;

            for (RoutePlan.PlannedStop stop : plan.stops()) {

                CandidateLibrary lib = libByCode.get(stop.libCode());

                stops.add(new RouteResponse.Stop(
                        order++,
                        lib.getLibCode(),
                        lib.getName(),
                        lib.getLatitude(),
                        lib.getLongitude(),
                        toBookSummaries(stop.isbns())
                ));

                borrowableBookCount += stop.isbns().size();
            }

            allAvailableBooksRoute = new RouteResponse.allAvailableBooksRoute(
                    borrowableBookCount,
                    plan.totalKm(),
                    stops
            );
        }

        // 3. 최종 응답
        return new RouteResponse(
                allAvailableBooksRoute,
                bestSingleLibrary,
                toBookSummaries(onLoanNearby),
                toBookSummaries(notFoundNearby),
                toBookSummaries(uncoveredBooks)
        );
    }

    private List<RouteResponse.BookSummary> toBookSummaries(Collection<String> isbns) {

        // ISBN 중복 제거
        List<String> uniqueIsbns = isbns.stream().distinct().toList();

        if (uniqueIsbns.isEmpty()) {
            return List.of();
        }

        // ISBN 목록으로 책 정보 한 번에 조회
        List<Map<String, String>> books = routeMapper.getBooksByIsbns(uniqueIsbns);

        // ISBN -> 도서 정보
        Map<String, Map<String, String>> bookByIsbn = new HashMap<>();

        for (Map<String, String> book : books) {
            bookByIsbn.put(
                    String.valueOf(book.get("isbn13")),
                    book
            );
        }

        // 응답 DTO 생성
        return uniqueIsbns.stream()
                .map(isbn -> {
                    Map<String, String> book = bookByIsbn.get(isbn);

                    if (book == null) {
                        return new RouteResponse.BookSummary(
                                isbn, null, null, null, null, null, null
                        );
                    }

                    BookTextCleaner.TitleParts parts = BookTextCleaner.splitTitle(book.get("title"));

                    return new RouteResponse.BookSummary(
                            isbn,
                            parts.title(),
                            parts.subtitle(),
                            parts.parallelTitle(),
                            BookTextCleaner.cleanAuthors(book.get("authors")),
                            BookTextCleaner.cleanPublisher(book.get("publisher")),
                            (String) book.get("publication_year")
                    );
                })
                .toList();
    }
}
