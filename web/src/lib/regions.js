import { cache } from 'react';

import { getLibraryRegions } from '@/api';

/*
 * 지역별 도서관 목록(/regions)에서 같이 쓰는 지역 정보.
 * 코드: 2자리 = 시도(11 서울), 5자리 = 시군구(11230 강남구, 앞 2자리가 시도).
 */

// 도서관이 있는 지역 전부. 한 요청 안에서 generateMetadata와 페이지가 같이 쓰도록 한 번만 부른다
const loadRegions = cache(() => getLibraryRegions());

export async function loadSidos() {
    return (await loadRegions()).filter((region) => region.code.length === 2);
}

// 주소로 지역을 찾을 때 쓰는 표: [[code, 주소 앞부분("경북 포항시 남구"), 화면에 보일 이름]]
export async function loadAddressTable() {
    const regions = await loadRegions();
    const sidos = new Map(regions.filter((r) => r.code.length === 2).map((r) => [r.code, r]));
    return regions.map((region) => {
        const sido = sidos.get(region.code.slice(0, 2));
        const prefix = region === sido ? region.name : `${sido?.name ?? ''} ${localName(region)}`.trim();
        return [region.code, prefix, fullName(region, sido)];
    });
}

// 코드에 맞는 지역. 없으면 null. children은 시도일 때 그 안의 시군구
export async function loadRegion(code) {
    const regions = await loadRegions();
    const region = regions.find((r) => r.code === code);
    if (!region) return null;
    if (code.length === 2) {
        return { region, sido: region, children: regions.filter((r) => r.code.length === 5 && r.code.startsWith(code)) };
    }
    return { region, sido: regions.find((r) => r.code === code.slice(0, 2)), children: [] };
}

// 시도 안에서 부르는 이름: "강남구", 시 안의 구는 "포항시 남구"
export function localName(region) {
    return region.parentName ? `${region.parentName} ${region.name}` : region.name;
}

// 시도까지 붙인 이름: "서울 중구", "경북 포항시 남구". 중구처럼 겹치는 이름이 많아서 제목에는 이걸 쓴다.
// 시도 이름으로 시작하는 곳(세종시, 제주시)은 "세종 세종시"가 되지 않게 그대로
export function fullName(region, sido) {
    const name = localName(region);
    if (!sido || region.code === sido.code || name.startsWith(sido.name)) return name;
    return `${sido.name} ${name}`;
}
