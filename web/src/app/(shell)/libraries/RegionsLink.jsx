'use client';

import Link from 'next/link';

import { MapIcon, NextIcon } from '@/components/icons';

import { useIsWide, useNearbySelection } from './NearbyView';
import styles from './page.module.css';

/*
 * 목록 끝: 지역별 도서관(/regions)으로. 웹에서 올리거나 포커스하면 도서관 행과 같은 배경이 생긴다 (CSS).
 * 도서관 행의 강조는 마우스를 떼도 남아서, 여기로 오면 고른 도서관을 풀어 배경이 두 개 보이지 않게 한다.
 */
export default function RegionsLink() {
    const { setSelected } = useNearbySelection();
    const isWide = useIsWide();

    function clearSelection(e) {
        if (!isWide || e.pointerType === 'touch') return;
        setSelected(null);
    }

    return (
        <div className={styles.regions} onPointerEnter={clearSelection} onFocus={clearSelection}>
            <Link href="/regions" prefetch={false} className={styles.regionsLink}>
                <span className={styles.regionsIcon}>
                    <MapIcon size={18} />
                </span>
                <span className={styles.regionsText}>
                    <span className={styles.regionsName}>다른 지역 도서관 보기</span>
                    <span className={styles.regionsSub}>전국 시·도별로 찾아요</span>
                </span>
                <span className={styles.chevron}>
                    <NextIcon size={20} />
                </span>
            </Link>
        </div>
    );
}
