// 책 제목을 본제목 / 부제로 나눠 준다. 나누는 규칙은 백엔드(BookTextCleaner)에 있고 여기선 고르기만 한다.
//   main: 크게 보여줄 제목, sub: 소제목 (없으면 빈 문자열), full: 둘을 이은 한 줄 (alt·aria-label용)
// 영어 화면을 만들 때 book.parallelTitle(다른 언어 제목)을 쓸지는 여기서 정한다.
// parallelTitle은 항상 영어가 아니므로(로마자 일본어 등) 한국어 제목도 함께 보여줄 것.
export function bookTitle(book) {
    const { main, sub } = splitTitle(book);
    return { main, sub, full: sub ? `${main}: ${sub}` : main };
}

function splitTitle(book) {
    const title = (book.title ?? '').trim();

    // 백엔드가 나눠 준 응답 (부제가 없으면 null)
    if (book.subtitle !== undefined) return { main: title, sub: book.subtitle ?? '' };

    // TODO: subtitle을 내려주는 백엔드가 배포되면 아래는 지운다. 그 전 응답은 "제목 :부제"가 title에 붙어 온다
    const i = title.indexOf(':');
    if (i <= 0) return { main: title, sub: '' };
    return { main: title.slice(0, i).trim(), sub: title.slice(i + 1).trim() };
}
