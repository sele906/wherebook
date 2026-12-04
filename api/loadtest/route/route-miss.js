import http from 'k6/http';
import { check, sleep } from 'k6';

const baseBody = JSON.parse(open('./route-body.json')); // 기본 좌표/반경 템플릿

function randomIsbn() {
  let s = '979';
  for (let i = 0; i < 9; i++) s += Math.floor(Math.random() * 10);
  let sum = 0;
  for (let i = 0; i < 12; i++) sum += Number(s[i]) * (i % 2 === 0 ? 1 : 3);
  return s + ((10 - (sum % 10)) % 10);
}

// 원하는 권수만큼 랜덤 ISBN 배열 생성
function randomIsbns(count) {
  return Array.from({ length: count }, () => randomIsbn());
}

export const options = {
  stages: [
    { duration: '30s', target: 10 },
    { duration: '1m',  target: 30 },
    { duration: '1m',  target: 50 },
    { duration: '20s', target: 0 },
  ],
};

export default function () {
  // 매 요청마다 기존 책 개수(14권)만큼 랜덤 ISBN 생성 (개수 고정하려면 숫자 직접 지정)
  const payload = {
    ...baseBody,
    isbns: randomIsbns(baseBody.isbns.length),
  };

  const res = http.post('http://app:8080/api/route', JSON.stringify(payload), {
    headers: { 'Content-Type': 'application/json' },
  });

  check(res, {
      '200': (r) => r.status === 200,
      '503 busy': (r) => r.status === 503,
      'has stops': (r) => r.status !== 200 ||
    (r.json('allAvailableBooksRoute.stops') || []).length > 0,
  });

  sleep(1);
}