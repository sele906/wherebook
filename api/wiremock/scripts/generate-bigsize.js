// bigSize WireMock 매핑 생성: 부하테스트 DB 덤프의 실제 서울 도서관으로 libSrchByBook 응답을 만든다
// 사용법: node wiremock/scripts/generate-bigsize.js loadtest/db-dump/full_dump.sql wiremock/mappings/bigSize
//
// ISBN 끝자리별 소장 규모 (small 세트와 같은 구분, 대출 여부는 commons의 book-exists 규칙 그대로)
// - 0~1 희귀: 서울 3곳
// - 2~5 보통: 서울 약 15%
// - 6~9 흔함: 서울 약 85% (7년의 밤 309곳 ≈ 359곳의 86%)
// - 979999로 시작: 페이지 처리 시험용 600곳 (서울 전체 + 경기 일부, 500곳씩 2페이지)

const fs = require('fs');
const path = require('path');

const [dumpPath, outDir] = process.argv.slice(2);
if (!dumpPath || !outDir) {
  console.error('usage: node generate-bigsize.js <full_dump.sql> <outDir>');
  process.exit(1);
}

// 1. 덤프에서 library 행 읽기 (COPY ... FROM stdin 블록)
const lines = fs.readFileSync(dumpPath, 'utf8').split(/\r?\n/);
const start = lines.findIndex(l => l.startsWith('COPY public.library ('));
if (start < 0) throw new Error('library COPY 블록 없음');

const cols = lines[start].match(/\(([^)]*)\)/)[1].split(',').map(s => s.trim());
const col = name => cols.indexOf(name);
const val = (row, name) => {
  const v = row[col(name)];
  return v === undefined || v === '\\N' ? '' : v;
};

const libraries = [];
for (let i = start + 1; i < lines.length && lines[i] !== '\\.'; i++) {
  const row = lines[i].split('\t');
  libraries.push({
    libCode: val(row, 'lib_code'),
    libName: val(row, 'name'),
    address: val(row, 'address'),
    tel: val(row, 'tel'),
    fax: val(row, 'fax'),
    latitude: val(row, 'latitude'),
    longitude: val(row, 'longitude'),
    homepage: val(row, 'homepage'),
    closed: val(row, 'closed_days'),
    operatingTime: val(row, 'operating_time'),
    regionCode: val(row, 'region_code'),
    dtlRegionCode: val(row, 'dtl_region_code'),
  });
}

// 2. 실행할 때마다 같은 결과가 나오도록 도서관 코드 해시로 고르기
function hash(s) {
  let h = 2166136261;
  for (const c of s) { h ^= c.charCodeAt(0); h = Math.imul(h, 16777619) >>> 0; }
  return h;
}

const seoul = libraries.filter(l => l.regionCode === '11' && l.dtlRegionCode);
const gyeonggi = libraries.filter(l => l.regionCode === '31');

const tiers = [
  { name: 'rare', isbn: '.*[01]$', libs: [...seoul].sort((a, b) => hash(a.libCode + 'rare') - hash(b.libCode + 'rare')).slice(0, 3) },
  { name: 'some', isbn: '.*[2-5]$', libs: seoul.filter(l => hash(l.libCode + 'some') % 100 < 15) },
  { name: 'popular', isbn: '.*[6-9]$', libs: seoul.filter(l => hash(l.libCode + 'popular') % 100 < 85) },
];

// 3. 매핑 파일 쓰기
fs.mkdirSync(outDir, { recursive: true });
for (const f of fs.readdirSync(outDir)) {
  if (f.endsWith('.json')) fs.unlinkSync(path.join(outDir, f));
}

const delay = { type: 'lognormal', median: 500, sigma: 0.4 };
const toLib = l => ({ lib: {
  libCode: l.libCode, libName: l.libName, address: l.address, tel: l.tel, fax: l.fax,
  latitude: l.latitude, longitude: l.longitude, homepage: l.homepage,
  closed: l.closed, operatingTime: l.operatingTime,
} });

function write(file, priority, query, libs, numFound = libs.length, pageNo = 1) {
  const mapping = {
    priority,
    request: { method: 'GET', urlPath: '/api/libSrchByBook', queryParameters: query },
    response: {
      status: 200,
      headers: { 'Content-Type': 'application/json' },
      delayDistribution: delay,
      jsonBody: { response: {
        pageNo: String(pageNo), pageSize: '500', numFound, resultNum: libs.length, libs: libs.map(toLib),
      } },
    },
  };
  fs.writeFileSync(path.join(outDir, file), JSON.stringify(mapping, null, 2) + '\n');
}

// 3-1. 페이지 처리 시험용 (가장 먼저 매칭)
const paging = [...seoul, ...gyeonggi].slice(0, 600);
const pagingIsbn = { matches: '^979999.*' };
write('lib-by-book-paging-p1.json', 1, { isbn: pagingIsbn, pageNo: { equalTo: '1' } }, paging.slice(0, 500), paging.length, 1);
write('lib-by-book-paging-p2.json', 1, { isbn: pagingIsbn, pageNo: { equalTo: '2' } }, paging.slice(500), paging.length, 2);

// 3-2. 서울 시도 단위 (동선 계산): dtl_region 없음
for (const t of tiers) {
  write(`lib-by-book-sido-11-${t.name}.json`, 3,
    { isbn: { matches: t.isbn }, region: { equalTo: '11' }, dtl_region: { absent: true } }, t.libs);
}

// 3-3. 서울 구 단위 (책 상세, 이전 코드): 그 구의 도서관만
const dtlCodes = [...new Set(seoul.map(l => l.dtlRegionCode))].sort();
for (const dtl of dtlCodes) {
  for (const t of tiers) {
    write(`lib-by-book-dtl-${dtl}-${t.name}.json`, 3,
      { isbn: { matches: t.isbn }, region: { equalTo: '11' }, dtl_region: { equalTo: dtl } },
      t.libs.filter(l => l.dtlRegionCode === dtl));
  }
}

// 3-4. 서울 밖 지역: 소장 0곳
write('lib-by-book-other-region.json', 10, {}, []);

console.log(`library=${libraries.length} seoul=${seoul.length} dtl=${dtlCodes.length}`);
for (const t of tiers) console.log(`${t.name}: ${t.libs.length}곳`);
console.log(`paging: ${paging.length}곳`);
