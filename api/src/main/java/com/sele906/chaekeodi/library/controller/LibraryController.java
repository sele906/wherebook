package com.sele906.chaekeodi.library.controller;

import com.sele906.chaekeodi.library.domain.*;
import com.sele906.chaekeodi.library.service.LibraryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/libraries")
public class LibraryController {

    private final LibraryService libraryService;

    //도서관 검색
    @GetMapping
    public ResponseEntity<LibrarySearchResponse> searchLibraries(
            @ModelAttribute LibrarySearchRequest request
    ) {
        LibrarySearchResponse response = libraryService.searchLibraries(request);
        return ResponseEntity.ok(response);
    }

    //지도 내 도서관 검색
    @GetMapping("/pins")
    public ResponseEntity<LibraryMapSearchResponse> searchLibrariesInMap(
            @ModelAttribute LibrarySearchRequest request
    ) {
        LibraryMapSearchResponse response = libraryService.searchLibrariesInMap(request);
        return ResponseEntity.ok(response);
    }

    //도서관이 있는 지역 목록 (시도 + 시군구)
    @GetMapping("/regions")
    public ResponseEntity<List<LibraryRegionItem>> getLibraryRegions() {
        return ResponseEntity.ok(libraryService.getLibraryRegions());
    }

    //도서관 상세정보
    @GetMapping("/{libCode}")
    public ResponseEntity<Library> getLibrary(
            @PathVariable("libCode") String libCode
    ) {
        Library response = libraryService.getLibrary(libCode);
        return ResponseEntity.ok(response);
    }

}
