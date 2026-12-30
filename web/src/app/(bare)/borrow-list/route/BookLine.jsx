import { bookTitle } from '@/lib/bookTitle';

import { bookMeta, shortTitle } from './routeBooks';
import styles from './page.module.css';

/*
 * 책 두 줄: [제목 부제] / [저자 · 출판사 · 연도]
 * 좁으면 부제 → 출판사·연도(묶음째) → 저자 순으로 버린다. 판은 앞 화면에서 이미 골랐고,
 * 여기선 "내가 담은 그 책"인지만 알면 돼서 출판사보다 저자를 남김. 버리는 방식은 CSS (.bookCredits)
 */
export default function BookLine({ book }) {
    const meta = bookMeta(book);
    const { sub } = bookTitle(book);

    return (
        <span className={styles.bookLine}>
            <span className={styles.bookTitle}>
                {shortTitle(book)}
                {sub && <span className={styles.bookSubtitle}> {sub}</span>}
            </span>
            {(book.authors || meta) && (
                <span className={styles.bookCredits}>
                    {book.authors && <span className={styles.bookAuthors}>{book.authors}</span>}
                    {meta && <span className={styles.bookMeta}>{book.authors ? ` · ${meta}` : meta}</span>}
                </span>
            )}
        </span>
    );
}
