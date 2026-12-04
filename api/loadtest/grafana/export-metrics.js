// Grafana 대시보드(Export as code JSON)의 패널 쿼리로, 지정 구간의 실제 수치를 Prometheus에서 받아 저장
// 대시보드 JSON엔 쿼리만 있고 수치는 Prometheus에만 있어서, 부하테스트 결과를 남길 때 사용
//
// 사용법:
//   node loadtest/grafana/export-metrics.js <dashboard.json> <from ISO> <to ISO> <out.json> [stepSeconds=5] [prometheusUrl]
// 예:
//   node loadtest/grafana/export-metrics.js loadtest/grafana/route-miss-large-data-dashboard.json \
//     2026-12-04T07:58:56Z 2026-12-04T08:03:56Z loadtest/route/bigSize/06-load-test-route-miss/metrics.json

const fs = require('fs');
const path = require('path');

const [dashboardPath, from, to, outPath, stepArg, promArg] = process.argv.slice(2);
if (!dashboardPath || !from || !to || !outPath) {
  console.error('usage: node export-metrics.js <dashboard.json> <from> <to> <out.json> [step] [prometheusUrl]');
  process.exit(1);
}
const step = Number(stepArg || 5);
const prometheus = promArg || 'http://localhost:9091';

// Grafana v2 스키마(spec.elements 또는 최상위 elements)와 예전 스키마(panels) 모두 지원
function panelsOf(dashboard) {
  const elements = dashboard.spec?.elements || dashboard.elements;
  if (elements) {
    return Object.values(elements).map(e => ({
      title: e.spec.title,
      exprs: (e.spec.data?.spec?.queries || []).map(q => q.spec?.query?.spec?.expr).filter(Boolean),
    }));
  }
  const flat = [];
  for (const p of dashboard.panels || []) {
    flat.push(p, ...(p.panels || []));
  }
  return flat.map(p => ({ title: p.title, exprs: (p.targets || []).map(t => t.expr).filter(Boolean) }));
}

async function queryRange(expr) {
  const url = `${prometheus}/api/v1/query_range?` + new URLSearchParams({
    query: expr, start: from, end: to, step: String(step),
  });
  const res = await fetch(url);
  const body = await res.json();
  if (body.status !== 'success') throw new Error(`${expr}: ${body.error}`);
  return body.data.result;
}

function summarize(values) {
  const nums = values.map(([, v]) => Number(v)).filter(Number.isFinite);
  if (nums.length === 0) return { max: null, avg: null, last: null };
  const round = n => Math.round(n * 1000) / 1000;
  return {
    max: round(Math.max(...nums)),
    avg: round(nums.reduce((a, b) => a + b, 0) / nums.length),
    last: round(nums[nums.length - 1]),
  };
}

(async () => {
  const dashboard = JSON.parse(fs.readFileSync(dashboardPath, 'utf8'));
  const panels = [];

  for (const panel of panelsOf(dashboard)) {
    const queries = [];
    for (const expr of panel.exprs) {
      const series = (await queryRange(expr)).map(s => ({
        labels: s.metric,
        summary: summarize(s.values),
        values: s.values.map(([t, v]) => [new Date(t * 1000).toISOString(), Number(v)]),
      }));
      queries.push({ expr, series });
    }
    panels.push({ title: panel.title, queries });
  }

  const out = { dashboard: path.basename(dashboardPath), from, to, stepSeconds: step, panels };
  fs.mkdirSync(path.dirname(outPath), { recursive: true });
  fs.writeFileSync(outPath, JSON.stringify(out, null, 2) + '\n');

  // 패널별 요약만 출력
  for (const p of panels) {
    for (const q of p.queries) {
      for (const s of q.series) {
        const label = Object.entries(s.labels).filter(([k]) => !['__name__', 'instance', 'job', 'application'].includes(k))
          .map(([k, v]) => `${k}=${v}`).join(',');
        console.log(`${p.title} [${label}] max=${s.summary.max} avg=${s.summary.avg}`);
      }
      if (q.series.length === 0) console.log(`${p.title}: 데이터 없음`);
    }
  }
})().catch(e => { console.error(e.message); process.exit(1); });
