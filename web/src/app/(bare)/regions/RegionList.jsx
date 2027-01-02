import Link from 'next/link';

import styles from './page.module.css';

const numberFormat = new Intl.NumberFormat('ko-KR');

// 지역 칸 목록 (모바일 2열, 웹 4열). 칸 전체가 그 지역으로 가는 링크. items: [{ code, label, libraryCount }]
export default function RegionList({ items, className, ...rest }) {
    return (
        <ul className={`${styles.tiles} ${className ?? ''}`} {...rest}>
            {items.map(({ code, label, libraryCount }) => (
                <li key={code}>
                    <Link href={`/regions/${code}`} prefetch={false} className={styles.tile}>
                        <span className={styles.tileName}>{label}</span>
                        <span className={styles.tileCount}>{`${numberFormat.format(libraryCount)}곳`}</span>
                    </Link>
                </li>
            ))}
        </ul>
    );
}
