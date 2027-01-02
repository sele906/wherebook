import BackLink from '@/components/BackLink';
import { DEFAULT_RADIUS_KM } from '@/lib/location';
import { loadAddressTable, loadSidos } from '@/lib/regions';

import MyRegion from './MyRegion';
import RegionList from './RegionList';
import styles from './page.module.css';

/*
 * 지역별 도서관 목록 — /regions → /regions/{시도} → /regions/{시군구} → /libraries/{libCode}  (색인 대상)
 * 크롤러가 도서관 상세로 들어가는 입구. 서버가 기준 위치 쿠키를 읽지 않아서 HTML은 누가 받아도 같다
 * ("내 기준 위치" 칸은 브라우저에서만 채움 — MyRegion). 사람은 내 주변 목록 끝의 링크로 들어온다.
 *
 * 이 폴더에는 loading.jsx와 Suspense를 쓰지 않는다: 그러면 내용이 <div hidden>에 담겨 와서
 * JS를 실행하지 않는 봇이 못 읽을 수 있고, 없는 지역도 404가 아니라 200으로 나간다.
 */

// 빌드할 때 미리 그리지 않고 요청마다 그린다 (빌드가 백엔드 상태에 좌우되지 않게)
export const dynamic = 'force-dynamic';

const TITLE = '지역별 도서관 목록';
const DESCRIPTION = '전국 도서관을 시도와 시군구별로 찾아보세요. 도서관마다 주소와 운영시간, 휴관일을 확인할 수 있어요.';

export const metadata = {
    title: TITLE,
    description: DESCRIPTION,
    alternates: { canonical: '/regions' },
    openGraph: { title: TITLE, description: DESCRIPTION, type: 'website' },
};

export default async function RegionsPage() {
    const [sidos, addressTable] = await Promise.all([loadSidos(), loadAddressTable()]);

    return (
        <main className={styles.main}>
            <div className={styles.topBar}>
                <BackLink fallback={`/libraries?r=${DEFAULT_RADIUS_KM}`} className={styles.back} />
            </div>
            <h1 className={styles.title}>지역별 도서관</h1>
            <p className={styles.summary}>시·도를 골라 도서관을 찾아요</p>

            <MyRegion regions={addressTable} />

            <h2 id="all-regions" className={styles.label}>
                전체 지역
            </h2>
            <RegionList
                items={sidos.map((sido) => ({ ...sido, label: sido.name }))}
                className={styles.allTiles}
                aria-labelledby="all-regions"
            />
        </main>
    );
}
