/*
 * 사이트 주소 (canonical·사이트맵·robots.txt). 서버 전용 환경 변수 SITE_URL을 읽는 곳은 여기뿐이다.
 * 예: SITE_URL=https://wherebook.vercel.app
 * 프로덕션에서 값이 없으면 에러를 낸다 — 잘못된 주소가 검색엔진에 색인되는 것보다 빌드가 멈추는 게 낫다.
 */
function readSiteUrl() {
    const value = process.env.SITE_URL?.trim();
    if (!value) {
        if (process.env.NODE_ENV === 'development') return 'http://localhost:3000';
        throw new Error('환경 변수 SITE_URL이 없어요. 예: SITE_URL=https://wherebook.vercel.app');
    }
    if (!/^https?:\/\//.test(value) || !URL.canParse(value)) {
        throw new Error(`환경 변수 SITE_URL은 https://로 시작하는 주소여야 해요: ${value}`);
    }
    // 끝의 /나 경로가 붙어 있어도 주소 앞부분만
    return new URL(value).origin;
}

export const SITE_URL = readSiteUrl();
