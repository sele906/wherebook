import { getLibraryRegions, getSitemapIds } from '@/api';
import { isValidIsbn13, isValidLibCode } from '@/lib/ids';
import { SITE_URL } from '@/lib/siteUrl';

/*
 * /sitemap.xml — 색인 대상만: 홈, 지역별 도서관, 도서관 상세, 책 상세.
 * noindex 화면(/search, /libraries 목록, /borrow-list, /settings)과 봇용 내부 경로(/crawler)는 넣지 않는다.
 *
 * lastModified는 뺐다: library.updated_at이 내용이 그대로여도 동기화할 때마다 바뀌어서 정확하지 않다.
 * 백엔드가 실패하면 잡지 않고 던져서 5xx로 나가게 한다. 빈 사이트맵을 200으로 주면 주소가 다 없어진 것으로 읽힌다.
 * TODO: 주소가 5만 개(사이트맵 하나의 한도)에 가까워지면 generateSitemaps로 나누기.
 */

// 빌드가 백엔드 상태에 좌우되지 않게 요청할 때 만든다
export const dynamic = 'force-dynamic';

export default async function sitemap() {
    const [regions, { libCodes, isbn13s }] = await Promise.all([getLibraryRegions(), getSitemapIds()]);
    if (regions.length === 0 || libCodes.length === 0) {
        throw new Error('사이트맵에 넣을 지역이나 도서관이 비어 있어요');
    }

    const paths = [
        // 홈의 canonical과 똑같이 끝에 /가 없는 주소
        '',
        '/regions',
        ...regions.map(({ code }) => `/regions/${code}`),
        // 형식이 틀린 값은 상세 페이지가 404라서 뺀다 (proxy.js)
        ...libCodes.filter(isValidLibCode).map((libCode) => `/libraries/${libCode}`),
        ...isbn13s.filter(isValidIsbn13).map((isbn13) => `/book/${isbn13}`),
    ];

    return paths.map((path) => ({ url: `${SITE_URL}${path}` }));
}
