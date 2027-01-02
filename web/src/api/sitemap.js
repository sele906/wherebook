import { apiGet } from "./client";

// 사이트맵에 넣을 도서관·책 식별자 전부 (DB만 읽음) — GET /api/sitemap
/** @returns {Promise<{ libCodes: string[], isbn13s: string[] }>} */
export function getSitemapIds() {
  return apiGet("/api/sitemap");
}
