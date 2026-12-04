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
      'has stops': (r) => r.json('allAvailableBooksRoute.stops' || []).length > 0,
    });

    sleep(1);
}