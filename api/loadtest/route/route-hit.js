import http from 'k6/http';
import { check, sleep } from 'k6';

const body = JSON.parse(open('./route-body.json'));   // 같은 폴더의 요청 본문

export const options = {
    stages: [
        { duration: '30s', target: 10 },
        { duration: '1m',  target: 30 },
        { duration: '1m',  target: 50 },
        { duration: '1m',  target: 100 },
        { duration: '20s', target: 0 },
    ],
};

export default function () {
    const res = http.post('http://app:8080/api/route', JSON.stringify(body), {
        headers: { 'Content-Type': 'application/json' },
    });

    check(res, {
      '200': (r) => r.status === 200,
      '503 busy': (r) => r.status === 503,
      // 503이면 본문에 stops가 없어 예외 → sleep(1)을 건너뛰고 바로 재요청하게 되므로 200일 때만 검사
      'has stops': (r) => r.status !== 200 ||
        (r.json('allAvailableBooksRoute.stops') || []).length > 0,
    });

    sleep(1);
}