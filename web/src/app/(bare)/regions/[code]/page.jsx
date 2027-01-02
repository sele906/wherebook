import Link from 'next/link';
import { notFound } from 'next/navigation';

import { searchLibraries } from '@/api';
import BackLink from '@/components/BackLink';
import LibraryRow from '@/components/LibraryRow';
import { NextIcon } from '@/components/icons';
import { isValidRegionCode } from '@/lib/ids';
import { fullName, loadRegion, localName } from '@/lib/regions';

import RegionList from '../RegionList';
import styles from '../page.module.css';

/*
 * /regions/{2자리} = 그 시도의 시군구 목록, /regions/{5자리} = 그 시군구의 도서관 목록 (색인 대상).
 * loading.jsx·Suspense를 쓰지 않는 이유는 ../page.jsx 설명. 덕분에 여기서 부른 notFound()도 진짜 404로 나간다.
 */
export const dynamic = 'force-dynamic';

// 백엔드가 한 번에 주는 최대 수
const PAGE_SIZE = 50;
const numberFormat = new Intl.NumberFormat('ko-KR');

async function loadRegionOr404(code) {
    const found = isValidRegionCode(code) ? await loadRegion(code) : null;
    if (!found) notFound();
    return found;
}

// 그 시군구의 도서관 전부. 첫 응답의 totalCount를 보고 나머지 페이지를 동시에 받는다
async function loadAllLibraries(dtlRegionCode) {
    const first = await searchLibraries({ dtlRegionCode, page: 1, size: PAGE_SIZE });
    const pageCount = Math.ceil(first.totalCount / PAGE_SIZE);
    const rest = await Promise.all(
        Array.from({ length: Math.max(pageCount - 1, 0) }, (_, i) =>
            searchLibraries({ dtlRegionCode, page: i + 2, size: PAGE_SIZE })
        )
    );
    return [first, ...rest].flatMap((page) => page.libraries);
}

// "25개 구 · 도서관 359곳". 구만 있는 시도(서울)는 "구", 섞여 있으면 "시·군·구"
function summarize(region, children) {
    const libraries = `도서관 ${numberFormat.format(region.libraryCount)}곳`;
    if (children.length === 0) return libraries;
    const unit = children.every((c) => !c.parentName && c.name.endsWith('구')) ? '구' : '시·군·구';
    return `${numberFormat.format(children.length)}개 ${unit} · ${libraries}`;
}

export async function generateMetadata({ params }) {
    const { code } = await params;
    const { region, sido } = await loadRegionOr404(code);

    const name = fullName(region, sido);
    const title = `${name} 도서관 목록`;
    const count = numberFormat.format(region.libraryCount);
    const description =
        code.length === 2
            ? `${name} 도서관 ${count}곳을 시군구별로 찾아보세요. 도서관마다 주소와 운영시간, 휴관일을 확인할 수 있어요.`
            : `${name} 도서관 ${count}곳의 이름과 주소를 모았어요. 도서관마다 운영시간과 휴관일을 확인할 수 있어요.`;

    return {
        title,
        description,
        alternates: { canonical: `/regions/${code}` },
        openGraph: { title, description, type: 'website' },
    };
}

export default async function RegionPage({ params }) {
    const { code } = await params;
    const { region, sido, children } = await loadRegionOr404(code);
    const isSido = code.length === 2;
    const libraries = isSido ? [] : await loadAllLibraries(code);

    return (
        <main className={styles.main}>
            <div className={styles.topBar}>
                <BackLink fallback={isSido ? '/regions' : `/regions/${sido.code}`} className={styles.back} />
                <nav aria-label="지역 경로" className={styles.crumbNav}>
                    <ol className={styles.crumbs}>
                        <Crumb href="/regions">전국</Crumb>
                        {!isSido && <Crumb href={`/regions/${sido.code}`}>{sido.name}</Crumb>}
                        <li className={styles.crumbCurrent} aria-current="page">
                            {localName(region)}
                        </li>
                    </ol>
                </nav>
            </div>

            <h1 className={styles.title}>{`${fullName(region, sido)} 도서관`}</h1>
            <p className={styles.summary}>{summarize(region, children)}</p>

            {isSido ? (
                <RegionList items={children.map((child) => ({ ...child, label: localName(child) }))} />
            ) : (
                <ul className={styles.libraries}>
                    {libraries.map((library) => (
                        <LibraryRow
                            key={library.libCode}
                            library={library}
                            detail={library.address}
                            badge={
                                <span className={styles.chevron}>
                                    <NextIcon size={20} />
                                </span>
                            }
                        />
                    ))}
                </ul>
            )}
        </main>
    );
}

// 경로의 상위 지역 링크 + 구분 기호. 화살표(>)는 옆의 뒤로 버튼(<)과 헷갈려서 /를 쓴다
function Crumb({ href, children }) {
    return (
        <li className={styles.crumb}>
            <Link href={href} prefetch={false} className={styles.crumbLink}>
                {children}
            </Link>
            <span className={styles.crumbSep} aria-hidden="true">
                /
            </span>
        </li>
    );
}
