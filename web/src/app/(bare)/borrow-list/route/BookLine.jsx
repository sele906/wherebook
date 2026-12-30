import { bookTitle } from '@/lib/bookTitle';

import { bookMeta, shortTitle } from './routeBooks';
import styles from './page.module.css';

// 책 한 줄: [제목 부제 (넘치면 뒤쪽 부제부터 말줄임)] [출판사 연도 (줄어들지 않음)]. 저자는 넣지 않는다
export default function BookLine({ book }) {
    const meta = bookMeta(book);
    const { sub } = bookTitle(book);

    return (
        <span className={styles.bookLine}>
            <span className={styles.bookTitle}>
                {shortTitle(book)}
                {sub && <span className={styles.bookSubtitle}> {sub}</span>}
            </span>
            {meta && <span className={styles.bookMeta}>{meta}</span>}
        </span>
    );
}
