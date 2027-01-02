import Link from 'next/link';

import { bookTitle } from '@/lib/bookTitle';
import { toHttps } from '@/lib/url';

import AddToBorrowListButton from './AddToBorrowListButton';
import { Skeleton } from './Skeleton';
import styles from './BookRow.module.css';

/*
 * 책 목록 한 행. 왼쪽 표지·제목·메타 전체가 책 상세 링크 하나, 오른쪽 "담기"는 링크 밖.
 * 책 제목·저자·출판사는 번역하지 않음 (기호 정리는 백엔드가 함). 부제는 같은 제목의 책을 구분하는 데 필요해서 함께 보여줌.
 * added: 이미 담은 책에 있는지 (서버가 확인한 값. 모르면 false)
 * 미리 불러오기(prefetch)는 끔 — 화면에 보이기만 한 책 때문에 책 상세 API·정보나루를 부르지 않게.
 */

export default function BookRow({ book, added = false }) {
    // 저자와 따로 한 줄 — 같은 제목의 다른 판을 구분하는 정보라 좁은 화면에서도 잘리지 않게
    const edition = [book.publisher, book.publicationYear].filter(Boolean).join(' · ');
    const cover = toHttps(book.imageUrl);
    const { main, sub, full } = bookTitle(book);

    return (
        <li className={styles.row}>
            <Link href={`/book/${book.isbn13}`} prefetch={false} className={styles.link}>
                <span className={styles.cover}>
                    {cover && (
                        // 표지는 여러 외부 호스트라 next/image 대신 img로 지연 로딩만 함. 자리는 .cover가 5:7로 잡음
                        // eslint-disable-next-line @next/next/no-img-element
                        <img src={cover} alt={`${full} 표지`} loading="lazy" decoding="async" />
                    )}
                </span>
                <span className={styles.text}>
                    <span className={styles.lines}>
                        <span className={styles.title}>{main}</span>
                        {sub && <span className={styles.subtitle}>{sub}</span>}
                    </span>
                    {(book.authors || edition) && (
                        <span className={styles.lines}>
                            {book.authors && <span className={styles.meta}>{book.authors}</span>}
                            {edition && <span className={styles.meta}>{edition}</span>}
                        </span>
                    )}
                </span>
            </Link>

            <AddToBorrowListButton isbn13={book.isbn13} title={full} initialAdded={added} />
        </li>
    );
}

/* 로딩 중 같은 모양으로 자리만 잡아두는 행 */
export function BookRowSkeleton() {
    return (
        <li className={styles.row} aria-hidden="true">
            <span className={styles.link}>
                <span className={styles.cover} />
                <span className={styles.text}>
                    <span className={`${styles.lines} ${styles.skeletonLines}`}>
                        <Skeleton width="8rem" height="var(--text-md)" />
                        <Skeleton width="6rem" height="var(--text-md)" />
                    </span>
                    <span className={`${styles.lines} ${styles.skeletonLines}`}>
                        <Skeleton width="6rem" height="var(--text-sm)" />
                        <Skeleton width="5rem" height="var(--text-sm)" />
                    </span>
                </span>
            </span>
        </li>
    );
}
