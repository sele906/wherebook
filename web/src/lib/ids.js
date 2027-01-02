// 주소에 들어오는 식별자 형식 검사. 페이지와 proxy가 같이 쓴다.

// ISBN13: 978 또는 979로 시작하는 13자리 숫자
export function isValidIsbn13(value) {
    return /^97[89]\d{10}$/.test(value);
}

// 정보나루 도서관 코드: 숫자만 (예: 111314)
export function isValidLibCode(value) {
    return /^\d{1,12}$/.test(value);
}

// 지역 코드: 시도 2자리 또는 시군구 5자리 (예: 11, 11230)
export function isValidRegionCode(value) {
    return /^\d{2}(\d{3})?$/.test(value);
}
