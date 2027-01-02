// 백엔드 응답 형태 (api/ 의 DTO와 맞춘다). JS라서 JSDoc으로만 적어둔다.

/**
 * @typedef {Object} BookSearchItem
 * @property {string} isbn13
 * @property {string} title
 * @property {string|null} subtitle  부제
 * @property {string|null} parallelTitle  다른 언어 제목 (항상 영어는 아님)
 * @property {string|null} authors
 * @property {string|null} publisher
 * @property {string} publicationYear
 * @property {string} imageUrl
 * @property {number} loanCount
 */

/**
 * @typedef {Object} BookSearchResponse
 * @property {BookSearchItem[]} books
 * @property {number} page
 * @property {number} size
 * @property {number} totalCount
 */

/**
 * @typedef {Object} BookPopularItem
 * @property {number} ranking
 * @property {string} isbn13
 * @property {string} title
 * @property {string|null} subtitle  부제
 * @property {string|null} parallelTitle  다른 언어 제목 (항상 영어는 아님)
 * @property {string|null} authors
 * @property {string|null} publisher
 * @property {string} publicationYear
 * @property {string} imageUrl
 * @property {string} startDt   집계 시작일 (ISO, 서울 00:00)
 * @property {string} endDt     집계 끝일 (ISO, 서울 00:00)
 * @property {string} fetchedAt 정보나루에서 받아 온 시각
 */

/**
 * @typedef {Object} BookPopularResponse
 * @property {BookPopularItem[]} books
 * @property {number} page
 * @property {number} size
 */

/**
 * @typedef {Object} Book
 * @property {string} isbn13
 * @property {string} title
 * @property {string|null} subtitle  부제
 * @property {string|null} parallelTitle  다른 언어 제목 (항상 영어는 아님)
 * @property {string|null} authors
 * @property {string|null} publisher
 * @property {string} publicationYear
 * @property {string} classNo
 * @property {string} className
 * @property {string} description
 * @property {string} imageUrl
 * @property {string} fetchedAt  ISO 날짜 문자열
 */

/**
 * @typedef {Object} LibrarySearchItem
 * @property {string} libCode
 * @property {string} name
 * @property {string} address
 * @property {string} tel
 * @property {string} fax
 * @property {string} homepage
 * @property {string} closedDays
 * @property {string} operatingTime
 * @property {number|null} latitude
 * @property {number|null} longitude
 * @property {string} dtlRegionCode
 * @property {number|null} distance  단위 m. 좌표 없이 검색하면 null
 */

/**
 * @typedef {Object} LibrarySearchResponse
 * @property {LibrarySearchItem[]} libraries
 * @property {number} page
 * @property {number} size
 * @property {number} totalCount
 */

/**
 * @typedef {Object} LibraryMapSearchItem  지도 핀용 (목록 항목보다 필드가 적음)
 * @property {string} libCode
 * @property {string} name
 * @property {string} address
 * @property {number|null} latitude
 * @property {number|null} longitude
 * @property {string} dtlRegionCode
 * @property {number|null} distance  단위 m. 좌표 없이 검색하면 null
 */

/**
 * @typedef {Object} LibraryMapSearchResponse
 * @property {LibraryMapSearchItem[]} libraries  가까운 순 최대 500곳
 * @property {number} totalCount  조건에 맞는 전체 수 (libraries 수보다 크면 잘린 것)
 */

/**
 * @typedef {Object} LibraryRegion  도서관이 있는 지역 (0곳인 지역은 안 옴)
 * @property {string} code  2자리 = 시도, 5자리 = 시군구
 * @property {string} name  "서울", "강남구"
 * @property {string|null} parentName  시 안에 있는 구일 때만 그 시 이름 (남구 → "포항시")
 * @property {number} libraryCount
 */

/**
 * @typedef {Object} Library
 * @property {string} libCode
 * @property {string} name
 * @property {string} address
 * @property {string} tel
 * @property {string} fax
 * @property {string} homepage
 * @property {number|null} latitude
 * @property {number|null} longitude
 * @property {string} closedDays
 * @property {string} operatingTime
 * @property {number|null} bookCount
 * @property {string} regionCode
 * @property {string} dtlRegionCode
 * @property {string} createdAt  ISO 날짜 문자열
 * @property {string} updatedAt  ISO 날짜 문자열
 */

/**
 * @typedef {Object} LibrarySearchByBookResponse
 * @property {LibrarySearchItem[]} libraries
 * @property {number} totalCount
 */

/**
 * @typedef {Object} CallNumberItem
 * @property {string} callNumber  예: "아동 813.7-정67ㅊ" (별치 기호가 있으면 앞에 붙음)
 * @property {string|null} shelfLocation  배가 위치(자료실)
 * @property {number} copyCount  이 청구기호로 소장한 권수
 */

/**
 * @typedef {Object} CallNumberResponse
 * @property {string} status  OK / NOT_FOUND / ERROR
 * @property {CallNumberItem[]} items  복본 많은 순. OK가 아니면 빈 배열
 */

/**
 * @typedef {Object} LoanStatusResponse
 * @property {boolean} bookExists
 * @property {boolean} loanAvailable
 * @property {"OK"|"ERROR"} status
 */

/**
 * @typedef {Object} BorrowListItem
 * @property {string} isbn13
 * @property {string} imageUrl
 * @property {string} title
 * @property {string|null} subtitle  부제
 * @property {string|null} parallelTitle  다른 언어 제목 (항상 영어는 아님)
 * @property {string|null} authors
 * @property {string|null} publisher
 * @property {string} publicationYear
 * @property {string} addedAt  ISO 날짜 문자열
 */

/**
 * @typedef {Object} RouteBook
 * @property {string} isbn13
 * @property {string|null} title  우리 DB에 없는 책이면 null
 * @property {string|null} subtitle  부제
 * @property {string|null} parallelTitle  다른 언어 제목 (항상 영어는 아님)
 * @property {string|null} authors
 * @property {string|null} publisher
 * @property {string|null} publicationYear
 */

/**
 * @typedef {Object} RouteStop
 * @property {number} order  1부터
 * @property {string} libCode
 * @property {string} libName
 * @property {number} latitude
 * @property {number} longitude
 * @property {RouteBook[]} books  이 도서관에서 빌릴 책 (앞 도서관에서 빌리는 책은 빠짐)
 */

/**
 * @typedef {Object} AllAvailableBooksRoute  최대 3곳 안에서 가장 많이 빌리는 동선 (같으면 가장 짧은 동선)
 * @property {number} borrowableBookCount  이 동선에서 빌리는 책 수 (uncoveredBooks는 빠짐)
 * @property {number} totalKm  기준 위치 → 도서관들 직선거리 합
 * @property {RouteStop[]} stops  방문 순서대로
 */

/**
 * @typedef {Object} BestSingleLibrary  한 곳만 간다면 — 대출 가능한 책이 가장 많은 도서관 (같으면 가까운 곳)
 * @property {string} libCode
 * @property {string} libName
 * @property {number} latitude
 * @property {number} longitude
 * @property {number} distanceKm  기준 위치에서 직선거리
 * @property {RouteBook[]} books  여기서 빌릴 수 있는 책
 * @property {RouteBook[]} unavailableBooks  여기서 못 빌리는 책 (다른 곳에서 대출 가능·대출중·미소장 모두)
 */

/**
 * @typedef {Object} RouteResponse
 * @property {AllAvailableBooksRoute|null} allAvailableBooksRoute  빌릴 수 있는 책이 없으면 null
 * @property {BestSingleLibrary|null} bestSingleLibrary  빌릴 수 있는 책이 없으면 null
 * @property {RouteBook[]} onLoanNearby  반경 안에서 소장은 하지만 전부 대출중
 * @property {RouteBook[]} notFoundNearby  반경 안 도서관에 없음
 * @property {RouteBook[]} uncoveredBooks  반경 안에서 대출 가능하지만 3곳 동선에 못 넣은 책
 */

export {};
