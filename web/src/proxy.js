import { NextResponse } from 'next/server';

import { ApiError, getBook, getLibrary } from '@/api';
import { isBotUserAgent } from '@/lib/bots';
import { isValidIsbn13, isValidLibCode } from '@/lib/ids';

/*
 * 없는 책·도서관 주소는 렌더링 전에 진짜 404로.
 *
 * 상세 페이지는 loading.jsx 때문에 응답이 200으로 먼저 나가기 시작해서, 페이지 안에서 notFound()를
 * 부르면 "200 + noindex"(소프트 404)가 된다. 그래서 상태 코드를 아직 정할 수 있는 여기서 거른다.
 *   1. 형식이 틀림 → 백엔드를 부르지 않고 404
 *   2. 형식은 맞지만 백엔드가 404 → 404
 *   그 밖(백엔드 오류·시간 초과)은 통과시켜 페이지가 오류 화면을 보여주게 한다.
 *
 * 앱 안에서 링크를 눌러 이동할 때는 2를 건너뛴다. 확인을 기다리면 스켈레톤(loading.jsx)이 늦게 뜨고,
 * 화면 전환에는 상태 코드가 쓰이지 않는다 (없는 책이면 페이지의 notFound()가 처리).
 * 있는 책은 여기서 확인할 때 백엔드 DB에 저장돼서, 페이지가 다시 불러도 정보나루를 또 부르지 않는다.
 *
 * 통과한 봇은 loading.jsx가 없는 /crawler 경로로 연결한다 (주소는 그대로). loading.jsx가 있으면 내용이
 * <div hidden>에 담겨 오는데, loading.jsx는 봇에게만 끌 수 없어서 경로를 나눴다.
 * /crawler 주소로 직접 들어오면 같은 내용이 두 주소로 보이지 않게 404.
 */
export const config = {
    matcher: ['/book/:isbn13', '/libraries/:libCode', '/crawler/:path*'],
};

// 이보다 오래 걸리면 확인을 포기하고 페이지로 넘긴다
const CHECK_TIMEOUT_MS = 3000;

// 앱 안 이동은 브라우저가 fetch로 불러서 'empty', 주소로 직접 열면 'document'. 봇은 보통 이 헤더가 없음.
// (Next의 rsc 헤더는 proxy에서 지워져서 쓸 수 없음)
function isInAppNavigation(request) {
    return request.headers.get('sec-fetch-dest') === 'empty';
}

async function isMissing(section, id) {
    const init = { signal: AbortSignal.timeout(CHECK_TIMEOUT_MS) };
    try {
        await (section === 'book' ? getBook(id, init) : getLibrary(id, init));
        return false;
    } catch (e) {
        return e instanceof ApiError && e.status === 404;
    }
}

// 없는 경로로 돌려서 Next의 404 페이지 + 404 상태 코드
function notFoundResponse(request) {
    return NextResponse.rewrite(new URL('/_invalid-id', request.url));
}

export async function proxy(request) {
    const { pathname } = request.nextUrl;
    const [, section, rawId = ''] = pathname.split('/');

    if (section === 'crawler') return notFoundResponse(request);

    const id = decodeURIComponent(rawId);
    const valid = section === 'book' ? isValidIsbn13(id) : isValidLibCode(id);

    if (!valid || (!isInAppNavigation(request) && (await isMissing(section, id)))) {
        return notFoundResponse(request);
    }

    if (isBotUserAgent(request.headers.get('user-agent'))) {
        // clone이라 쿼리(?r=5)는 그대로 유지
        const url = request.nextUrl.clone();
        url.pathname = `/crawler${pathname}`;
        return NextResponse.rewrite(url);
    }
}
