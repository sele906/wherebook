import { Suspense } from 'react';
import Link from 'next/link';
import { headers } from 'next/headers';
import { notFound } from 'next/navigation';

import { ApiError, getBook, getLoanStatuses, LOAN_BATCH_SIZE, searchLibrariesByBook } from '@/api';
import BackLink from '@/components/BackLink';
import { ClockIcon } from '@/components/icons';
import { LibraryRowSkeleton } from '@/components/LibraryRow';
import LoanBadge, { LoanBadgeSkeleton } from '@/components/LoanBadge';
import { LoadingArea, Skeleton } from '@/components/Skeleton';
import { getBase } from '@/lib/base';
import { bookTitle } from '@/lib/bookTitle';
import { isBotUserAgent } from '@/lib/bots';
import { getMyBorrowList } from '@/lib/borrowList';
import { BUSY_MESSAGE, isServiceBusy } from '@/lib/busyMessage';
import { isValidIsbn13 } from '@/lib/ids';
import { RADIUS_STEPS_KM, baseKey, describeBase, formatKm, readRadiusKm } from '@/lib/location';
import { toHttps } from '@/lib/url';

import BorrowListButton, { BorrowListProvider } from './BorrowListButton';
import HoldingRow from './HoldingRow';
import MoreLibraries from './MoreLibraries';
import styles from './page.module.css';

/*
 * 책 상세 — /book/{isbn13}  (색인 대상)
 * 책 정보(제목·저자·소장 도서관)는 서버에서 HTML로 그린다.
 * 소장 도서관은 LOAN_BATCH_SIZE(6)곳씩 나눠 보여준다.
 *   - 첫 묶음: 서버에서 그림. 목록이 먼저 뜨고, 6곳의 대출 배지는 한 번에 조회해서 함께 채움.
 *   - 다음 묶음: "더 보기"(MoreLibraries)를 누르면 6곳씩 붙이고 그 6곳만 조회.
 * 도서관 행을 누르면 펼쳐지면서 그 도서관 하나의 청구기호를 조회해 보여준다 (HoldingRow).
 * 봇(검색엔진·AI 크롤러)에게는 대출 여부를 조회하지 않고(정보나루 호출량 보호), 소장 도서관을 한 번에 다 그린다.
 *   Suspense를 거친 내용은 <div hidden>에 담겨 와서 JS를 실행하지 않는 봇이 못 읽을 수 있어, 봇에게는 Suspense 없이 그린다.
 *   같은 이유로 봇은 loading.jsx가 없는 /crawler 경로로 이 페이지를 본다 (proxy.js).
 *
 * 쿼리: r = 반경 km (1·3·5·10)
 *
 * 기준 위치는 쿠키(getBase). 쿠키가 없는 크롤러는 기본값(서울 시청) 기준으로 본다.
 * TODO: "지도에서 보기" 버튼·"지도" 링크 — 지도 화면이 생기면 추가.
 * TODO: canonical — 사이트 주소(metadataBase)가 정해지면 쿼리 없는 /book/{isbn13} 으로 지정.
 */

async function loadBook(isbn13) {
    if (!isValidIsbn13(isbn13)) notFound();

    try {
        return await getBook(isbn13);
    } catch (e) {
        if (e instanceof ApiError && e.status === 404) notFound();
        throw e; // 나머지는 error.jsx
    }
}

/*
 * 이 책이 빌릴 책에 이미 있는지. 추가 버튼이 처음부터 맞는 모양("추가됨")으로 그려지게 서버에서 확인한다.
 * 화면(클라이언트)에는 true/false만 넘긴다. 조회에 실패하면 null → 브라우저에서 다시 확인.
 */
async function loadInBorrowList(isbn13) {
    const items = await getMyBorrowList();
    return items ? items.some((item) => item.isbn13 === isbn13) : null;
}

function bookHref(isbn13, radiusKm) {
    return radiusKm ? `/book/${isbn13}?r=${radiusKm}` : `/book/${isbn13}`;
}

export async function generateMetadata({ params }) {
    const { isbn13 } = await params;
    const book = await loadBook(isbn13);
    const { main } = bookTitle(book);
    const cover = toHttps(book.imageUrl);

    const description = book.description
        ? book.description.slice(0, 150)
        : // 제목 뒤에 조사(을/를)를 붙이지 않는 문장 — 받침에 따라 틀리지 않게
          `《${main}》 소장 도서관과 대출 가능 여부를 확인해 보세요.`;

    return {
        // 저자가 없는 책은 null로 옴
        title: book.authors ? `${main} (${book.authors})` : main,
        description,
        openGraph: {
            title: main,
            description,
            type: 'book',
            images: cover ? [cover] : undefined,
        },
    };
}

export default async function BookPage({ params, searchParams }) {
    const { isbn13 } = await params;
    const query = await searchParams;
    const book = await loadBook(isbn13);

    const radiusKm = readRadiusKm(query.r);
    const [base, inBorrowList] = await Promise.all([getBase(), loadInBorrowList(isbn13)]);

    const isBot = isBotUserAgent((await headers()).get('user-agent'));

    const { main, sub, full } = bookTitle(book);
    const cover = toHttps(book.imageUrl);
    const meta = [book.publisher, book.publicationYear].filter(Boolean).join(' · ');

    return (
        // 추가 버튼 두 개(웹 왼쪽 / 모바일 하단)가 같은 상태를 보도록 Provider로 감쌈. DOM은 만들지 않음
        <BorrowListProvider isbn13={isbn13} initialAdded={inBorrowList}>
            <main className={styles.main}>
                <div className={styles.topBar}>
                    <BackLink fallback="/" className={styles.back} />
                </div>

                <header className={styles.head}>
                    <div className={styles.cover}>
                        {cover && (
                            // 외부 표지 호스트가 여러 곳이라 img. 첫 화면 큰 이미지라 바로 불러옴
                            // eslint-disable-next-line @next/next/no-img-element
                            <img src={cover} alt={`${full} 표지`} fetchPriority="high" />
                        )}
                    </div>
                    <div className={styles.headText}>
                        <h1 className={styles.title}>
                            {main}
                            {sub && <span className={styles.subtitle}>{sub}</span>}
                        </h1>
                        {/* 목록에서 말줄임된 저자를 확인하는 곳이라 여기선 자르지 않음 */}
                        {(book.authors || meta) && (
                            <div className={styles.credits}>
                                {book.authors && <p className={styles.authors}>{book.authors}</p>}
                                {meta && <p className={styles.meta}>{meta}</p>}
                            </div>
                        )}
                    </div>
                    {/* 웹(1024px~) 전용 추가 버튼 — 왼쪽 책 정보와 함께 스크롤을 따라옴 */}
                    <div className={styles.headActions}>
                        <BorrowListButton />
                    </div>
                </header>

                <section className={styles.holdings} aria-labelledby="holdings-heading">
                    <h2 id="holdings-heading" className={styles.sectionTitle}>
                        내 주변에서 빌릴 수 있는 곳
                    </h2>
                    {/* 기준 위치는 항상 글자로 */}
                    <p className={styles.base}>{describeBase(base, radiusKm)}</p>

                    {isBot ? (
                        <Holdings base={base} isbn13={isbn13} radiusKm={radiusKm} checkLoan={false} />
                    ) : (
                        <Suspense key={`${radiusKm}:${baseKey(base)}`} fallback={<HoldingsSkeleton />}>
                            <Holdings base={base} isbn13={isbn13} radiusKm={radiusKm} checkLoan />
                        </Suspense>
                    )}
                </section>

                {book.description && (
                    <section className={styles.about} aria-labelledby="about-heading">
                        <h2 id="about-heading" className={styles.sectionTitle}>
                            책 소개
                        </h2>
                        <p className={styles.description}>{book.description}</p>
                    </section>
                )}

                {/* 모바일·태블릿 전용 추가 바 — 화면 아래 고정. 웹에서는 위 headActions가 대신함 */}
                <div className={styles.actions}>
                    <BorrowListButton />
                </div>

                <BookJsonLd book={book} cover={cover} />
            </main>
        </BorrowListProvider>
    );
}

async function Holdings({ base, isbn13, radiusKm, checkLoan }) {
    let data = null;
    let busy = false;
    try {
        data = await searchLibrariesByBook(isbn13, {
            latitude: base.latitude,
            longitude: base.longitude,
            radius: radiusKm * 1000,
        });
    } catch (e) {
        if (!(e instanceof ApiError)) throw e;
        busy = isServiceBusy(e);
    }

    if (!data) {
        return (
            <Notice
                title={busy ? BUSY_MESSAGE : '소장 도서관을 불러오지 못했어요'}
                action={
                    // 같은 주소를 새로 불러오도록 <a> (JS 없이도 동작)
                    <a href={bookHref(isbn13, radiusKm)} className={styles.secondary}>
                        다시 시도
                    </a>
                }
            />
        );
    }

    const libraries = data.libraries ?? [];

    if (libraries.length === 0) {
        // 한 번에 10km로 건너뛰지 않고 다음 단계 반경으로 (3 → 5 → 10). 10km면 없음
        const widenKm = RADIUS_STEPS_KM.find((km) => km > radiusKm);
        return (
            <Notice
                title={`${formatKm(radiusKm)} 안에 이 책을 가진 도서관이 없어요`}
                action={
                    widenKm && (
                        <Link href={bookHref(isbn13, widenKm)} prefetch={false} className={styles.secondary}>
                            {`${formatKm(widenKm)}까지 넓혀 보기`}
                        </Link>
                    )
                }
            />
        );
    }

    // 봇은 "더 보기"를 누르지 않고 대출 여부도 조회하지 않으므로, 나누지 않고 전부 HTML에 그린다
    const firstCount = checkLoan ? LOAN_BATCH_SIZE : libraries.length;
    const first = libraries.slice(0, firstCount);

    return (
        <>
            {/* 정보나루 대출 데이터가 하루 단위라, 배지만 믿고 헛걸음하지 않게 목록 바로 위에서 설명.
                배지가 있을 때만 — 도서관이 없거나 못 불러왔을 때, 배지를 안 그리는 크롤러에겐 뺌 */}
            {checkLoan && (
                <p className={styles.caveat}>
                    <ClockIcon size={16} className={styles.caveatIcon} />
                    대출 여부는 전날 기준이에요. 방문 전에 도서관에 확인해 보세요.
                </p>
            )}

            {/* 첫 묶음: 이름은 바로, 대출 배지는 6곳 결과가 다 오면 한 번에 */}
            {checkLoan ? (
                <Suspense fallback={<LibraryList isbn13={isbn13} libraries={first} pending />}>
                    <FirstBatch isbn13={isbn13} libraries={first} />
                </Suspense>
            ) : (
                <LibraryList isbn13={isbn13} libraries={first} />
            )}

            <MoreLibraries
                isbn13={isbn13}
                libraries={libraries.slice(firstCount)}
                batchSize={LOAN_BATCH_SIZE}
                checkLoan={checkLoan}
            />
        </>
    );
}

async function FirstBatch({ isbn13, libraries }) {
    const statuses = await getLoanStatuses(
        isbn13,
        libraries.map((lib) => lib.libCode)
    );

    return <LibraryList isbn13={isbn13} libraries={libraries} statuses={statuses} />;
}

// statuses가 없으면 배지 없이, pending이면 배지 자리에 스켈레톤. 행을 펼치면 청구기호 (HoldingRow)
function LibraryList({ isbn13, libraries, statuses, pending }) {
    return (
        <ul className={styles.libList}>
            {libraries.map((lib) => (
                <HoldingRow
                    key={lib.libCode}
                    isbn13={isbn13}
                    library={lib}
                    badge={
                        pending ? <LoanBadgeSkeleton /> : statuses && <LoanBadge status={statuses[lib.libCode]} />
                    }
                />
            ))}
        </ul>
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

function HoldingsSkeleton() {
    return (
        <LoadingArea label="소장 도서관을 찾고 있어요">
            {/* 안내 상자 자리 */}
            <Skeleton height="2.25rem" radius="var(--radius-md)" className={styles.caveatSkeleton} />
            <ul className={styles.libList}>
                {Array.from({ length: 4 }, (_, i) => (
                    <LibraryRowSkeleton key={i} />
                ))}
            </ul>
        </LoadingArea>
    );
}

// "문학 > 한국문학 > 소설" 형식. 분류가 없는 책은 ">  >"처럼 구분 기호만 와서, 빈 단계를 빼고 남는 게 없으면 넣지 않음
function cleanGenre(value) {
    const steps = (value ?? '').split('>').map((step) => step.trim());
    return steps.filter(Boolean).join(' > ') || undefined;
}

// 검색엔진·AI 크롤러용 구조화 데이터 (schema.org Book)
function BookJsonLd({ book, cover }) {
    const data = {
        '@context': 'https://schema.org',
        '@type': 'Book',
        name: bookTitle(book).full,
        isbn: book.isbn13,
        author: book.authors ? { '@type': 'Person', name: book.authors } : undefined,
        publisher: book.publisher ? { '@type': 'Organization', name: book.publisher } : undefined,
        datePublished: book.publicationYear || undefined,
        genre: cleanGenre(book.className),
        image: cover || undefined,
        description: book.description || undefined,
    };

    return (
        <script
            type="application/ld+json"
            // </script> 같은 문자열이 스크립트를 끊지 않게 < 를 이스케이프
            dangerouslySetInnerHTML={{ __html: JSON.stringify(data).replace(/</g, '\\u003c') }}
        />
    );
}
