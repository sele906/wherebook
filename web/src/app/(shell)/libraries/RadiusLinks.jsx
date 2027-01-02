'use client';

import { PendingLink, usePendingHref } from '@/components/PendingNav';
import segment from '@/components/Segment.module.css';

/*
 * 반경 4단계. 링크라 JS 없이 동작하고, 고른 반경은 aria-current로도 알림. 패널과 모바일 지도 위에서 같이 씀.
 * 누르면 서버 응답을 기다리지 않고 바로 고른 칸이 바뀐다 (이동 중인 주소의 r을 먼저 표시).
 * options: [{ km, href, label }]
 */
export default function RadiusLinks({ options, radiusKm, className }) {
    const pendingHref = usePendingHref();
    const pendingKm = pendingHref ? Number(new URLSearchParams(pendingHref.split('?')[1]).get('r')) : 0;
    const currentKm = pendingKm || radiusKm;

    return (
        <div className={`${segment.segment} ${className}`} role="group" aria-label="검색 반경">
            {options.map(({ km, href, label }) => (
                <PendingLink
                    key={km}
                    href={href}
                    aria-current={km === currentKm ? 'true' : undefined}
                    prefetch={false}
                    className={segment.item}
                >
                    {label}
                </PendingLink>
            ))}
        </div>
    );
}
