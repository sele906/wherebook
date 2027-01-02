'use client';

import Link from 'next/link';

import { Skeleton } from '@/components/Skeleton';
import { NextIcon, PinIcon } from '@/components/icons';
import { useLocationState } from '@/components/location/LocationProvider';
import OpenLocationButton from '@/components/location/OpenLocationButton';

import styles from './page.module.css';

/*
 * "내 기준 위치" 바로가기 → 그 위치가 속한 시군구의 도서관 목록.
 * 브라우저에 저장된 주소("인천 부평구 …")로 지역을 찾는다. 서버는 기준 위치를 읽지 않아서
 * HTML은 누가 받아도 같고(빈 칸), 하이드레이션 뒤에 같은 크기의 칸이 채워진다.
 *
 * regions: [[code, 주소 앞부분, 화면에 보일 이름]] 시도 + 시군구
 */
function findRegion(regions, address) {
    if (!address) return null;
    // 가장 길게 맞는 지역. 도서관이 없어 목록에 없는 시군구면 시도가 맞는다
    return regions
        .filter(([, prefix]) => address === prefix || address.startsWith(`${prefix} `))
        .reduce((best, region) => (!best || region[1].length > best[1].length ? region : best), null);
}

export default function MyRegion({ regions }) {
    const state = useLocationState();

    if (!state) {
        return (
            <div className={styles.mine} aria-hidden="true">
                <PinIcon size={20} className={styles.mineIcon} />
                <span className={styles.mineText}>
                    <Skeleton width="4rem" height="var(--text-xs)" />
                    <Skeleton width="7rem" />
                </span>
            </div>
        );
    }

    const region = findRegion(regions, state.base.address);

    // 위치를 안 정했거나, 어느 지역인지 모르면 위치 고르기 창을 연다
    if (!region) {
        return (
            <OpenLocationButton className={styles.mine}>
                <Content label="내 기준 위치" name="기준 위치 정하기" />
            </OpenLocationButton>
        );
    }

    const [code, , name] = region;
    return (
        <Link href={`/regions/${code}`} prefetch={false} className={styles.mine}>
            <Content label="내 기준 위치" name={name} />
        </Link>
    );
}

function Content({ label, name }) {
    return (
        <>
            <PinIcon size={20} className={styles.mineIcon} />
            <span className={styles.mineText}>
                <span className={styles.mineLabel}>{label}</span>
                <span className={styles.mineName}>{name}</span>
            </span>
            <NextIcon size={20} className={styles.mineIcon} />
        </>
    );
}
