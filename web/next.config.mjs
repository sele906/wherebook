// 제목·설명 메타데이터를 <head>에 담아 보낼 봇. 나머지에겐 <body>로 나중에 스트리밍된다.
// htmlLimitedBots를 정하면 Next 기본 목록을 덮어쓰므로 기본 목록(네이버 Yeti, Bingbot 등)도 함께 적는다.
// 기본 목록 원본: node_modules/next/dist/shared/lib/router/utils/html-bots.js (Next 16.3.4) — Next를 올릴 때 비교할 것
const NEXT_DEFAULT_BOTS =
  /[\w-]+-Google|Google-[\w-]+|Chrome-Lighthouse|Slurp|DuckDuckBot|baiduspider|yandex|sogou|bitlybot|tumblr|vkShare|quora link preview|redditbot|ia_archiver|Bingbot|BingPreview|applebot|facebookexternalhit|facebookcatalog|Twitterbot|LinkedInBot|Slackbot|Discordbot|WhatsApp|SkypeUriPreview|Yeti|googleweblight/;

// AI 크롤러 (학습·검색 수집용 + 사용자가 물어볼 때 페이지를 읽는 용)
const AI_BOTS =
  /GPTBot|OAI-SearchBot|ChatGPT-User|ClaudeBot|Claude-User|Claude-SearchBot|PerplexityBot|Perplexity-User|MistralAI-User|DuckAssistBot|meta-externalagent|meta-externalfetcher|Amazonbot|Bytespider|CCBot/;

/** @type {import('next').NextConfig} */
const nextConfig = {
  /* config options here */
  reactCompiler: true,

  htmlLimitedBots: new RegExp(`${NEXT_DEFAULT_BOTS.source}|${AI_BOTS.source}`, 'i'),

  // 브라우저의 /api/* 요청을 백엔드(Lightsail, Tailscale Funnel 주소)로 대신 전달한다.
  // 브라우저 입장에선 같은 사이트라 게스트 쿠키(HttpOnly)가 이 도메인에 저장되고 요청마다 붙는다.
  // rewrites는 빌드할 때 읽히므로 Vercel에도 API_URL이 있어야 한다.
  async rewrites() {
    return [
      {
        source: '/api/:path*',
        destination: `${process.env.API_URL}/api/:path*`,
      },
    ];
  },
};

export default nextConfig;
