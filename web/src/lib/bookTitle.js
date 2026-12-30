// 책 제목을 본제목 / 부제로 준다. 나누는 규칙은 백엔드(BookTextCleaner)에 있고 여기선 고르기만 한다.
//   main: 크게 보여줄 제목, sub: 소제목 (없으면 빈 문자열), full: 둘을 이은 한 줄 (alt·aria-label용)
// 영어 화면을 만들 때 book.parallelTitle(다른 언어 제목)을 쓸지는 여기서 정한다.
// parallelTitle은 항상 영어가 아니므로(로마자 일본어 등) 한국어 제목도 함께 보여줄 것.
export function bookTitle(book) {
    const main = book.title ?? '';
    const sub = book.subtitle ?? '';
    return { main, sub, full: sub ? `${main}: ${sub}` : main };
}
