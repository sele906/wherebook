import Link from 'next/link';

import { CircleAlertIcon, ClockIcon } from '@/components/icons';
import { PendingLink } from '@/components/PendingNav';
import { BUSY_MESSAGE } from '@/lib/busyMessage';
import { formatDistance, formatKm } from '@/lib/location';

import BookLine from './BookLine';
import PlanCard, { StaticPlanCard } from './PlanCard';
import RouteDirections from './RouteDirections';
import { loadRoute } from './loadRoute';
import { shortTitle } from './routeBooks';
import styles from './page.module.css';

/*
 * 동선 결과 (디자인 chaekeodi-route.html). 지도·헤더 부제와 같은 응답 (loadRoute cache).
 *   A안 "N권 다 빌리기" — 최대 3곳 안에서 가장 많이 빌리는 방문 순서.
 *                         3곳으로 다 못 담으면(uncoveredBooks) "N권 빌리기"
 *   B안 "한 곳만 가기"  — 대출 가능한 책이 가장 많은 한 곳. A안이 1곳이면 같은 말이라 숨김
 *   못 빌리는 책 — 책마다 이유 배지 ("동선에 못 넣었어요" / "대출중" / "근처에 없어요") + 다음 반경으로 넓혀 보기. 없으면 통째로 안 그림
 *   거리는 직선거리라 카드 요약에 "직선"을 붙임. 대출 여부가 전날 기준이라는 안내는 첫 카드 위 (책 상세와 같은 상자)
 *   Primary "지도 앱으로 길찾기" — 기준 위치에서 고른 안의 도서관들을 순서대로
 * 안이 둘이면 카드를 눌러 고르고(PlanCard), 하나뿐이면 선택된 모양의 일반 카드.
 *
 * TODO: 도서관당 대출 한도(기본 14권) 반영 — 백엔드 동선 계산에서 (CLAUDE.md)
 */

const countFormat = new Intl.NumberFormat('ko-KR');

// "소년이 온다 · 채식주의자" — 여러 권을 이어 쓸 때는 제목만
function bookTexts(books) {
    return books.map(shortTitle).join(' · ');
}

// 1km 미만은 m(10m 단위), 그 이상은 km
function distanceText(km) {
    return formatDistance(km * 1000);
}

export default async function RouteResult({ base, isbnKey, radiusKm, retryHref, widenHref, widenKm }) {
    const { data, busy } = await loadRoute(isbnKey, base.latitude, base.longitude, radiusKm);

    if (!data) {
        return (
            <div className={styles.result}>
                <Notice
                    title={busy ? BUSY_MESSAGE : '동선을 계산하지 못했어요'}
                    action={
                        // 같은 주소를 새로 불러오도록 <a> (JS 없이도 동작)
                        <a href={retryHref} className={styles.secondary}>
                            다시 시도
                        </a>
                    }
                />
            </div>
        );
    }

    const route = data.allAvailableBooksRoute;
    const onLoan = data.onLoanNearby ?? [];
    const notFound = data.notFoundNearby ?? [];
    // 반경 안에서 빌릴 수 있지만 3곳 동선에 못 넣은 책 — 반경을 넓혀도 안 풀려서 따로 문구
    const uncovered = data.uncoveredBooks ?? [];
    const missingCount = onLoan.length + notFound.length + uncovered.length;
    // A안이 1곳뿐이면 B안과 같은 말이라 숨김
    const single = route?.stops.length === 1 ? null : data.bestSingleLibrary;
    const choosable = Boolean(route && single);

    // 길찾기에 넘길 도서관 좌표 (방문 순서대로)
    const directionStops = {
        all: route ? route.stops.map(toPoint) : null,
        single: single ? [toPoint(single)] : null,
    };

    return (
        <div className={styles.result}>
            {/* 책 상세의 안내(.caveat)와 같은 문구·모양. 접힌 시트에서도 보임 */}
            <p className={styles.caveat}>
                <ClockIcon size={16} className={styles.caveatIcon} />
                대출 여부는 전날 기준이에요. 방문 전에 도서관에 확인해 보세요.
            </p>

            {!route && !single && (
                <Notice title={`${formatKm(radiusKm)} 안에서 지금 빌릴 수 있는 책이 없어요`} />
            )}

            {route && (
                <Card value="all" choosable={choosable}>
                    <AllBooksPlan route={route} complete={uncovered.length === 0} />
                </Card>
            )}
            {single && (
                <Card value="single" choosable={choosable}>
                    <SinglePlan single={single} shownBelow={[...onLoan, ...notFound, ...uncovered]} />
                </Card>
            )}

            {missingCount > 0 && (
                <section className={styles.missing} aria-labelledby="route-missing-heading">
                    <h2 id="route-missing-heading" className={styles.missingTitle}>
                        <CircleAlertIcon size={18} strokeWidth={2.2} className={styles.missingIcon} />
                        {/* 동선에 못 넣은 책은 반경 안에 있어서 "반경 안에서 못 빌려요"가 틀린 말이 됨 */}
                        {uncovered.length > 0
                            ? `${countFormat.format(missingCount)}권은 이 동선으로 못 빌려요`
                            : `${countFormat.format(missingCount)}권은 ${formatKm(radiusKm)} 안에서 못 빌려요`}
                    </h2>
                    <ul className={styles.missingList}>
                        {uncovered.map((book) => (
                            <MissingRow key={book.isbn13} book={book} reason="동선에 못 넣었어요" />
                        ))}
                        {onLoan.map((book) => (
                            <MissingRow key={book.isbn13} book={book} reason="대출중" />
                        ))}
                        {notFound.map((book) => (
                            <MissingRow key={book.isbn13} book={book} reason="근처에 없어요" />
                        ))}
                    </ul>
                    {/* 미리 불러오기는 끔 — 누르기 전엔 동선 API를 부르지 않게 */}
                    {widenHref && (
                        <PendingLink href={widenHref} prefetch={false} className={`${styles.secondary} ${styles.widen}`}>
                            {`${formatKm(widenKm)}로 넓혀 보기`}
                        </PendingLink>
                    )}
                </section>
            )}

            <RouteDirections origin={toPoint(base)} stops={directionStops} />
        </div>
    );
}

function toPoint({ latitude, longitude }) {
    return { latitude, longitude };
}

function Card({ value, choosable, children }) {
    return choosable ? <PlanCard value={value}>{children}</PlanCard> : <StaticPlanCard>{children}</StaticPlanCard>;
}

// 카드 안은 버튼일 수 있어서 span만 쓴다 (PlanCard 설명)
// complete: 반경 안에서 빌릴 수 있는 책을 이 동선에 다 넣었는지 (uncoveredBooks가 비었는지)
function AllBooksPlan({ route, complete }) {
    const count = countFormat.format(route.borrowableBookCount);
    return (
        <>
            <span className={styles.cardHead}>
                <span className={styles.cardTitle}>{complete ? `${count}권 다 빌리기` : `${count}권 빌리기`}</span>
                <span className={styles.cardMeta}>
                    {`${countFormat.format(route.stops.length)}곳 · 직선 ${distanceText(route.totalKm)}`}
                </span>
            </span>

            {route.stops.map((stop) => (
                <span key={stop.libCode} className={styles.stop}>
                    <span className={styles.stopNo}>
                        {stop.order}
                        <span className="sr-only">번째</span>
                    </span>
                    <span className={styles.stopText}>
                        <span className={styles.stopName}>{stop.libName}</span>
                        {/* 접힌 시트에선 책 목록 대신 권수만 (CSS로 바꿔 보여줌) — 책이 많아도 지도를 가리지 않게 */}
                        <span className={styles.stopCount}>{`${countFormat.format(stop.books.length)}권`}</span>
                        {/* 이 도서관에서 빌릴 책만 */}
                        {stop.books.map((book) => (
                            <BookLine key={book.isbn13} book={book} />
                        ))}
                    </span>
                </span>
            ))}
        </>
    );
}

function SinglePlan({ single, shownBelow }) {
    // 제외되는 책 = 이 도서관엔 없지만 A안 동선에선 빌리는 책.
    // 동선으로 못 빌리는 책(대출중·근처에 없음·동선에 못 넣음)은 아래 "못 빌리는 책" 줄에서 따로 보여줌
    const elsewhere = new Set(shownBelow.map((book) => book.isbn13));
    const missing = (single.unavailableBooks ?? []).filter((book) => !elsewhere.has(book.isbn13));

    return (
        <>
            <span className={styles.cardHead}>
                <span className={styles.cardTitle}>한 곳만 가기</span>
                <span className={styles.cardMeta}>{`1곳 · 직선 ${distanceText(single.distanceKm)}`}</span>
            </span>
            <span className={styles.singleText}>
                {`${single.libName}에서 ${countFormat.format(single.books.length)}권`}
            </span>
            {missing.length > 0 && (
                // 조사(은/는)가 책 제목에 따라 달라져서 "제외되는 책:" 꼴로
                <span className={styles.singleMissing}>제외되는 책: {bookTexts(missing)}</span>
            )}
        </>
    );
}

// 한 행 전체가 책 상세 링크 (반경 밖 소장 도서관은 상세에서 볼 수 있음). 제목만 짧게 + 오른쪽에 이유 배지 (글자로 구분)
//   "동선에 못 넣었어요": 반경 안에서 대출 가능하지만 3곳 동선에 못 넣음 → 상세에서 도서관을 골라 따로 빌리면 됨
function MissingRow({ book, reason }) {
    return (
        <li>
            {/* 미리 불러오기는 끔 — 보이기만 한 책 때문에 책 상세 API·정보나루를 부르지 않게 */}
            <Link href={`/book/${book.isbn13}`} prefetch={false} className={styles.missingRow}>
                <span className={styles.missingBook}>{shortTitle(book)}</span>
                <span className={styles.reasonBadge}>{reason}</span>
            </Link>
        </li>
    );
}

function Notice({ title, action }) {
    return (
        <div className={styles.notice}>
            <p className={styles.noticeTitle}>{title}</p>
            {action}
        </div>
    );
}
