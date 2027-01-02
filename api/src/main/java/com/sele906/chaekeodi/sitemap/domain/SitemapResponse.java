package com.sele906.chaekeodi.sitemap.domain;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class SitemapResponse {
    private List<String> libCodes;
    private List<String> isbn13s;
}
