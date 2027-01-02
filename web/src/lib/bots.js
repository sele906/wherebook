import { userAgentFromString } from 'next/server';

/*
 * 봇(검색엔진·AI 크롤러) 판정. 책 상세(대출 여부를 조회하지 않음)와 proxy(봇 전용 경로로 보냄)가 같이 쓴다.
 * 메타데이터를 <head>에 담아 보낼 봇 목록은 따로 있다 — next.config.mjs의 htmlLimitedBots.
 */

// next/server의 isBot이 못 잡는 봇: 국내 검색엔진(네이버 Yeti, 다음 Daumoa 등)과
// 이름에 bot이 없는 AI (사용자가 물어볼 때 페이지를 읽는 ChatGPT-User, Claude-User 등)
const EXTRA_BOTS =
    /yeti|daum|bot|crawl|spider|slurp|chatgpt-user|claude-user|perplexity-user|mistralai-user|meta-externalagent|meta-externalfetcher/i;

export function isBotUserAgent(ua) {
    return userAgentFromString(ua ?? '').isBot || EXTRA_BOTS.test(ua ?? '');
}
