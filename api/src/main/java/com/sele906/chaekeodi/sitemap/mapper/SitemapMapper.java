package com.sele906.chaekeodi.sitemap.mapper;

import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface SitemapMapper {
    List<String> findAllLibCodes();
    List<String> findAllIsbn13s();
}
