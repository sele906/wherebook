package com.sele906.chaekeodi.library.domain;

import lombok.*;

// 도서관이 있는 지역 (code가 2자리면 시도, 5자리면 시군구)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class LibraryRegionItem {
    private String code;
    private String name;
    private String parentName;   // 시 안에 있는 구일 때만 그 시 이름 (예: 남구 → 포항시), 아니면 null
    private int libraryCount;
}
