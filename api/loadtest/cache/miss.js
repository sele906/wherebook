import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
    stages: [
    { duration: '30s', target: 10 },
    { duration: '1m',  target: 30 },
    { duration: '1m',  target: 50 },
    { duration: '20s', target: 0 },
    ],
    thresholds: {
      'http_req_duration{api:search}':  ['p(95)<5000'],
      'http_req_duration{api:detail}':  ['p(95)<5000'],
      'http_req_duration{api:holding}': ['p(95)<5000'],
      'http_req_duration{api:loan}':    ['p(95)<5000'],
      'http_req_duration{api:callno}':  ['p(95)<5000'],
    },
};

const BASE = 'http://app:8080/api';
const LIB = '123002';
const KEYWORDS = ['파이썬', '자바', '해리포터', '경제', '역사', '요리', '여행', '심리학', '소설', '디자인'];

function randomIsbn() {
  let s = '979';
  for (let i = 0; i < 9; i++) s += Math.floor(Math.random() * 10);
  let sum = 0;
  for (let i = 0; i < 12; i++) sum += Number(s[i]) * (i % 2 === 0 ? 1 : 3);
  return s + ((10 - (sum % 10)) % 10);
}

function get(name, url) {
  const res = http.get(url, { tags: { api: name } });   // API별로 결과를 나눠 보려고 태그
  check(res, { [`${name} 200`]: (r) => r.status === 200 });
  if (res.status !== 200) console.log(name, res.status, res.url);
  return res;
}

export default function () {
  // 1. 검색 (검색어마다 다르게 + 페이지 번호도 섞어서 캐시 MISS)
  const kw = KEYWORDS[Math.floor(Math.random() * KEYWORDS.length)];
  get('search', `${BASE}/books?title=${encodeURIComponent(kw)}&pageNo=${Math.ceil(Math.random() * 50)}`);
  sleep(1);

  // 2. 상세 페이지 진입: 상세 → 소장 도서관 → 대출 상태 → 청구기호
  const isbn = randomIsbn();
  get('detail',  `${BASE}/books/${isbn}`);
  get('holding', `${BASE}/books/${isbn}/libraries?regionCode=11&dtlRegionCode=11010`);
  get('loan',    `${BASE}/books/${isbn}/libraries/${LIB}/loan-status`);
  get('callno',  `${BASE}/books/${isbn}/libraries/${LIB}/call-number`);
  sleep(2);
}