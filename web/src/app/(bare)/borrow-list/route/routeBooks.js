// 동선 화면의 책 표시용 도움 함수. 책 정보는 /api/route 응답의 BookSummary 그대로

import { bookTitle } from '@/lib/bookTitle';

// 부제 빼고 본 제목만: "소년이 온다" (한강 장편소설 ✕). 제목이 없으면 ISBN
export function shortTitle(book) {
    return bookTitle(book).main || book.isbn13;
}

// "창비 · 2014" — 없는 값은 빼고. 둘 다 없으면 빈 문자열
export function bookMeta(book) {
    return [book.publisher, book.publicationYear].filter(Boolean).join(' · ');
}
