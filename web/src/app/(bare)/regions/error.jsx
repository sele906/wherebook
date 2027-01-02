'use client';

import RouteError from '@/components/RouteError';

// 지역·도서관 목록을 못 불러왔을 때 (백엔드 장애 등). 없는 지역 코드는 404로 따로 감.
export default function RegionsError({ retry }) {
    return <RouteError title="도서관 목록을 불러오지 못했어요" retry={retry} />;
}
