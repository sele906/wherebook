package com.sele906.chaekeodi.cache.warm;

import com.sele906.chaekeodi.book.mapper.BookMapper;
import com.sele906.chaekeodi.book.service.BookService;
import com.sele906.chaekeodi.external.data4library.Data4LibraryClient;
import com.sele906.chaekeodi.holding.mapper.HoldingMapper;
import com.sele906.chaekeodi.holding.service.HoldingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/*
 * 책·소장 도서관 캐시 미리 채우기
 * - 시도마다 그 지역 인기대출(분야 0~9별)을 뽑아서, 그 책의 상세(book)와 그 시도의 소장 도서관(holding_*)만 채움
 *   책 한 권에 전국 17개 시도를 다 채우면 권당 18번이라, 지역 사람이 실제로 찾을 책만 채우는 쪽을 택함
 * - 이미 있는 책·아직 신선한(30일) 시도는 호출 없이 건너뜀 → 끊겨도 다시 돌리면 이어서 됨
 * - maxCalls에 닿으면 멈춤 (하루 한도 30,000건을 사용자 요청과 같이 씀)
 * - 대출 여부(book_status)는 3일이면 만료되고 책 × 도서관만큼 불러야 해서 채우지 않음
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BookWarmService {

    // 인기대출 집계 기간
    private static final int PERIOD_DAYS = 90;

    // 동시에 처리할 (책, 시도) 수
    private static final int THREADS = 10;

    private final Data4LibraryClient client;
    private final BookService bookService;
    private final BookMapper bookMapper;
    private final HoldingService holdingService;
    private final HoldingMapper holdingMapper;

    private final AtomicBoolean running = new AtomicBoolean(false);

    public record Task(String isbn13, String regionCode) {}

    // 백그라운드로 시작만 하고 바로 반환
    public String start(int perKdc, int maxCalls) {
        if (!running.compareAndSet(false, true)) {
            return "이미 실행 중";
        }
        Thread t = new Thread(() -> {
            try {
                run(perKdc, maxCalls);
            } catch (Exception e) {
                log.warn("캐시 미리 채우기 실패", e);
            } finally {
                running.set(false);
            }
        }, "book-warm");
        t.setDaemon(true);
        t.start();
        return "시작함 perKdc=" + perKdc + " maxCalls=" + maxCalls;
    }

    private void run(int perKdc, int maxCalls) throws InterruptedException {

        long startedAt = System.currentTimeMillis();
        AtomicInteger calls = new AtomicInteger();

        // 1. 시도 × 분야별 인기대출 ISBN
        ZoneId zone = ZoneId.of("Asia/Seoul");
        LocalDate endDt = LocalDate.now(zone).minusDays(1);
        LocalDate startDt = endDt.minusDays(PERIOD_DAYS);

        List<String> sidos = holdingMapper.findSidoCodes();
        log.info("캐시 미리 채우기: 인기대출 목록부터 받음 sidos={} 기간={}~{}", sidos.size(), startDt, endDt);
        Map<String, List<String>> isbnsBySido = new LinkedHashMap<>();

        List<String> national = null;   // 전국 목록은 필요할 때 한 번만 받음

        for (String sido : sidos) {
            List<String> isbns = fetchPopularIsbns(startDt, endDt, sido, perKdc, maxCalls, calls);

            // 정보나루가 지역 인기대출을 안 주는 시도(2026-12 확인: 강원 32·전북 35, 새 코드 51·52도 0건)는 전국 목록으로 대신
            if (isbns.isEmpty()) {
                if (national == null) {
                    national = fetchPopularIsbns(startDt, endDt, null, perKdc, maxCalls, calls);
                }
                isbns = national;
                log.info("인기대출 목록 sido={} 0건 → 전국 목록 사용 isbn={}", sido, isbns.size());
            }

            isbnsBySido.put(sido, isbns);
            log.info("인기대출 목록 sido={} isbn={} 누적호출={}", sido, isbns.size(), calls.get());
        }

        // 2. 순위가 높은 책부터 시도를 번갈아 가며 작업 목록 (한도에 닿아도 지역이 고르게 채워지게)
        List<Task> tasks = new ArrayList<>();
        int maxLen = isbnsBySido.values().stream().mapToInt(List::size).max().orElse(0);
        for (int i = 0; i < maxLen; i++) {
            for (var entry : isbnsBySido.entrySet()) {
                if (i < entry.getValue().size()) {
                    tasks.add(new Task(entry.getValue().get(i), entry.getKey()));
                }
            }
        }

        log.info("캐시 미리 채우기 시작 sidos={} tasks={} 목록호출={}", sidos.size(), tasks.size(), calls.get());

        // 3. (책, 시도)마다 상세 + 그 시도 소장 도서관
        AtomicInteger done = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);

        try {
            List<Future<?>> futures = new ArrayList<>();
            for (Task task : tasks) {
                futures.add(pool.submit(() -> {
                    if (calls.get() >= maxCalls) return;
                    try {
                        warm(task, calls);
                    } catch (Exception e) {
                        failed.incrementAndGet();
                        log.warn("캐시 미리 채우기 실패, 건너뜀 {}", task, e);
                    }
                    int n = done.incrementAndGet();
                    if (n % 500 == 0) {
                        log.info("캐시 미리 채우기 진행 {}/{} 호출={} 실패={}", n, tasks.size(), calls.get(), failed.get());
                    }
                }));
            }
            for (Future<?> f : futures) {
                try { f.get(); } catch (ExecutionException ignored) {}
            }
        } finally {
            pool.shutdown();
        }

        log.info("캐시 미리 채우기 끝 처리={}/{} 호출={} 실패={} 한도도달={} 소요={}s",
                done.get(), tasks.size(), calls.get(), failed.get(), calls.get() >= maxCalls,
                (System.currentTimeMillis() - startedAt) / 1000);
    }

    // 분야 0~9별 인기대출 ISBN (regionCode null이면 전국)
    private List<String> fetchPopularIsbns(LocalDate startDt, LocalDate endDt, String regionCode,
                                           int perKdc, int maxCalls, AtomicInteger calls) {
        LinkedHashSet<String> isbns = new LinkedHashSet<>();
        for (int kdc = 0; kdc <= 9; kdc++) {
            if (calls.get() >= maxCalls) break;
            try {
                calls.incrementAndGet();
                isbns.addAll(client.fetchPopularIsbns(startDt, endDt, regionCode, kdc, perKdc));
            } catch (Exception e) {
                log.warn("인기대출 목록 실패, 건너뜀 region={} kdc={}", regionCode, kdc, e);
            }
        }
        return new ArrayList<>(isbns);
    }

    private void warm(Task task, AtomicInteger calls) {

        // 책 상세: 없을 때만 정보나루 호출 (getBookDetail이 저장까지 함)
        if (bookMapper.getBookByIsbn13(task.isbn13()) == null) {
            calls.incrementAndGet();
            bookService.getBookDetail(task.isbn13());
        }

        // 그 시도 소장 도서관 (페이지가 여러 장이면 실제 호출은 조금 더 많을 수 있음)
        if (holdingService.warmSido(task.isbn13(), task.regionCode())) {
            calls.incrementAndGet();
        }
    }
}
