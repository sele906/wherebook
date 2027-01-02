# 📚 빌릴책 (WhereBook)

> 읽고 싶은 책, 어느 도서관에 있을까? 
> 원하는 책을 담으면 **소장 도서관과 대출 가능 여부를 찾아 방문 동선까지** 짜주는 도서관 책 찾기 서비스

🔗 **서비스** : [빌릴책](https://wherebook.vercel.app/)
📝 **소개** : [프로젝트 상세](https://sele906.notion.site/43d719d5ab6e81cea317e5e2e155e073)

<!-- 스크린샷 2~3장 (검색 / 담은 책 / 지도·동선) -->
<p align="center">
  <img src="web/assets/docs/main.png"/>
</p>

## 주요 기능

| 기능 | 설명 |
|---|---|
| 🔍 **책 검색** | 책을 검색하면 소장 도서관, 대출 가능 여부, 청구기호를 보여줌 |
| 🎒 **담은 책** | 빌리고 싶은 책을 담아두는 목록 |
| 🗺️ **동선 추천** | 담은 책 기준으로 방문 경로 제안 |
| 📍 **내 주변** | 저장한 위치 기준 가까운 도서관을 목록·지도로 확인 |

<br>

## 기술 스택

| 구분 | 기술 |
|---|---|
| **Backend** | Java 17 · Spring Boot 4 · MyBatis · Bean Validation · Lombok |
| **Database** | PostgreSQL (Neon) · PostGIS · HikariCP |
| **Frontend** | Next.js 16 (App Router) · React 19 · react-kakao-maps-sdk |
| **Infra / 배포** | AWS Lightsail · GitHub Actions · Vercel · Tailscale (SSH · Funnel) |
| **모니터링** | Spring Actuator · Micrometer · Prometheus · Grafana |
| **테스트** | JUnit 5 · k6 · WireMock · Docker Compose |

<br>

**외부 API**

| API | 용도 |
|---|---|
| 도서관정보나루 | 도서관 정보, 소장 여부, 대출 가능 여부, 인기대출도서 |
| 도로명주소 (행안부) | 주소 검색, 좌표 조회 |
| 카카오 로컬 / 지도 | 장소 검색, 지도 표시 |

<br>

## API

| Method | Endpoint | 설명 |
|---|---|---|
| `GET` | `/api/libraries` | 도서관 목록 |
| `GET` | `/api/libraries/pins` | 지도용 도서관 핀 전체 |
| `GET` | `/api/libraries/{libCode}` | 도서관 상세 |
| `GET` | `/api/books` | 책 검색 |
| `GET` | `/api/books/popular` | 인기대출도서 |
| `GET` | `/api/books/{isbn13}` | 책 상세 |
| `GET` | `/api/books/{isbn13}/libraries` | 소장 도서관 목록 |
| `GET` | `/api/books/{isbn13}/libraries/{libCode}/call-number` | 청구기호 |
| `GET` | `/api/books/{isbn13}/libraries/{libCode}/loan-status` | 대출 가능 여부 |
| `GET` `POST` `DELETE` | `/api/borrow-list`, `/api/borrow-list/{isbn13}` | 담은 책 조회·담기·삭제 |
| `POST` | `/api/route` | 방문 동선 계산 |
| `GET` | `/api/places`, `/api/places/coord` | 위치 검색, 좌표 조회 |
| `POST` | `/api/guest` | 익명 게스트 로그인 |

<br>

## 아키텍처

```mermaid
flowchart LR
    U[사용자 / 크롤러] --> W[Next.js<br/>Vercel]
    W --> C[Tailscale Funnel<br/>HTTPS]
    subgraph Lightsail
      C --> S[Spring Boot]
    end
    S --> D[(PostgreSQL + PostGIS<br/>Neon)]
    S --> N[도서관정보나루 API]
    S --> J[도로명주소 API]
    S --> K[카카오 로컬 API]
```

<br>

## 기술적 고민

### 1. 전국 소장 데이터 1.2억 건
전국 도서관 소장 정보를 전부 DB에 넣는 건 비현실적이라 판단했습니다.
도서관 정보(1,602곳)만 DB에 두고, 소장·대출 여부는 실시간 API로 조회하되
**조회 결과를 DB 캐시 테이블에 쌓는 구조**로 설계했습니다.
서버가 재시작돼도 캐시가 유지되고, 한 사용자가 쌓은 캐시가 다른 사용자의 응답 속도도 높여줍니다.

### 2. 검색엔진·AI가 읽을 수 있는 페이지
도서관·책 정보 페이지를 검색엔진과 AI 크롤러가 읽을 수 있도록 Vite(CSR)에서 **Next.js SSR**로 전환했습니다.
반면 동선 계산은 사용자 전용 기능으로 두고 크롤러 접근을 막았습니다.

### 3. PostGIS로 거리 계산
도서관 좌표를 `geography(Point, 4326)`로 저장하고 GiST 인덱스를 걸어
기준 위치에서 가까운 도서관을 DB에서 바로 조회합니다.

### 4. 고정 IP가 필요한 외부 API
정보나루 API는 일정 호출량 이상이면 고정 IP 등록이 필요해 백엔드를 Render에서 **AWS Lightsail**로 이전했습니다.
GitHub Actions로 빌드 → 배포 → 헬스체크 → **실패 시 이전 버전 자동 복원**까지 자동화했고,
서버의 공인 포트는 모두 닫고, SSH는 Tailscale로, API는 **Tailscale Funnel**(HTTPS)로만 받습니다.

### 5. 로그인 없이, 위치는 최소한으로
청구기호를 보려고 회원가입할 사람은 없다고 판단해 **익명 게스트(HttpOnly 쿠키)** 기반으로 만들었습니다.
GPS 위치는 서버로 보내지 않고, 사용자가 저장한 위치도 **소수 3자리(약 100m)로 반올림**해 전달합니다.

> 자세한 내용은 [기술 노트](https://sele906.notion.site/43d719d5ab6e81cea317e5e2e155e073)에 정리했습니다.

<br>

## 프로젝트 구조

```
wherebook
├── api/                                        # Spring Boot 백엔드
│   ├── src/main/java/com/sele906/chaekeodi/
│   │   ├── library/                            # 도서관 검색·상세
│   │   ├── book/  holding/                     # 책 정보, 소장 도서관·대출 여부
│   │   ├── borrowList/                         # 담은 책 담기·목록
│   │   ├── route/                              # 방문 동선 계산
│   │   ├── place/                              # 위치 검색
│   │   ├── user/                               # 익명 게스트 식별
│   │   ├── cache/                              # DB 캐시 정책·스케줄러
│   │   ├── external/                           # 외부 API 클라이언트 
│   │   └── common/  config/                    # 공통 예외·유틸·설정
│   ├── src/main/resources/mapper/              # MyBatis SQL
│   ├── loadtest/                               # 부하 테스트 시나리오·결과
│   └── wiremock/                               # 부하 테스트용 외부 API 가상 서버
├── web/                                        # Next.js 프론트엔드
│   └── src/
│       ├── app/                                # 페이지
│       ├── components/                         # 지도·위치 등 UI 컴포넌트
│       └── api/  lib/                          # 백엔드 호출, 유틸
└── .github/workflows/                          # 백엔드 자동 배포
```