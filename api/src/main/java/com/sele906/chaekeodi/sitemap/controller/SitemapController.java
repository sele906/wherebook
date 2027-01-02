package com.sele906.chaekeodi.sitemap.controller;

import com.sele906.chaekeodi.sitemap.domain.SitemapResponse;
import com.sele906.chaekeodi.sitemap.service.SitemapService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/sitemap")
public class SitemapController {

    private final SitemapService sitemapService;

    //사이트맵용 도서관 코드·ISBN 전체 목록
    @GetMapping
    public ResponseEntity<SitemapResponse> getSitemap() {
        return ResponseEntity.ok(sitemapService.getSitemap());
    }
}
