package com.sele906.chaekeodi.holding.mapper;

import com.sele906.chaekeodi.holding.domain.*;
import com.sele906.chaekeodi.library.domain.LibrarySearchItem;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Set;

@Mapper
public interface HoldingMapper {
    BookCallNumber findCallNumber(
            @Param("libCode") String libCode,
            @Param("isbn13") String isbn13
    );
    void upsertCallNumber(
            BookCallNumber callNumber
    );

    Set<Region> findFreshRegions(
            @Param("isbn13") String isbn13,
            @Param("regions") List<Region> regions,
            @Param("freshSince") OffsetDateTime freshSince
    );
    List<String> getHoldingLibCodes(
            @Param("isbn13") String isbn13,
            @Param("regions")List<Region> regions
    );
    void deleteHoldings(
            @Param("isbn13") String isbn13,
            @Param("region") Region region
    );
    void insertHoldings(
            List<HoldingLibraryItem> items
    );
    List<Region> findRegionsNear(
            @Param("latitude") Double latitude,
            @Param("longitude") Double longitude,
            @Param("radius") Integer radius
    );
    void upsertRegionFetch(
            @Param("isbn13") String isbn13,
            @Param("region") Region region
    );
    List<LibrarySearchItem> searchLibByDistance(
            LibrarySearchByBookRequest request
    );

    void deleteCallNumberItems(
            @Param("libCode") String libCode,
            @Param("isbn13") String isbn13
    );
    void insertCallNumberItems(
            List<BookCallNumberItem> items
    );
    List<BookCallNumberItem> findCallNumberItems(
            @Param("libCode") String libCode,
            @Param("isbn13") String isbn13
    );

    // 도서관이 있는 시도 코드 전체 (캐시 미리 채우기용)
    List<String> findSidoCodes();

    // 시도 단위 소장 캐시 (동선 계산 전용)
    List<Region> findDtlRegionsInSido(
            @Param("regionCode") String regionCode
    );
    List<HoldingLibraryItem> findLibraryRegions(
            @Param("libCodes") Collection<String> libCodes
    );
    void deleteHoldingsInSido(
            @Param("isbn13") String isbn13,
            @Param("regionCode") String regionCode
    );
    void upsertRegionFetches(
            @Param("isbn13") String isbn13,
            @Param("regions") List<Region> regions
    );

    List<HoldingLibraryItem> getHoldingLibCodesBulk(
            @Param("isbns") List<String> isbns,
            @Param("regions") List<Region> regions
    );

    List<LoanStatus> getFreshStatuses(
            @Param("keys") Collection<BookLib> keys,
            @Param("freshSince") OffsetDateTime freshSince
    );
    void upsertStatus(
            LoanStatus status
    );
}
