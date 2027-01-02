package com.sele906.chaekeodi.sitemap.service;

import com.sele906.chaekeodi.sitemap.domain.SitemapResponse;
import com.sele906.chaekeodi.sitemap.mapper.SitemapMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

// 사이트맵에 넣을 도서관·책 식별자. DB만 읽는다 (봇이 자주 불러도 정보나루를 호출하지 않게)
@Service
@RequiredArgsConstructor
public class SitemapService {

    private final SitemapMapper sitemapMapper;

    public SitemapResponse getSitemap() {
        return new SitemapResponse(
                sitemapMapper.findAllLibCodes(),
                sitemapMapper.findAllIsbn13s()
        );
    }
}
