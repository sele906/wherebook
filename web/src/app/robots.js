import { SITE_URL } from '@/lib/siteUrl';

/*
 * /robots.txt
 * - 봇 이름별 규칙을 만들지 않는다: 이름이 맞는 규칙이 있으면 그 봇은 '*' 규칙을 무시해서 disallow가 안 먹힌다.
 * - /search와 /libraries는 막지 않는다: 막으면 봇이 페이지를 못 읽어서 noindex도 못 본다.
 */
export default function robots() {
    return {
        rules: { userAgent: '*', allow: '/', disallow: ['/api/', '/borrow-list'] },
        sitemap: `${SITE_URL}/sitemap.xml`,
    };
}
