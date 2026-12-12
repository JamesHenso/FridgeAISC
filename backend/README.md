# FridgeWise Backend (`Node.js + Express + TypeScript`)

> **Trạng thái hiện tại:** Foundation Scaffold theo **Clean Architecture**. Hợp đồng business API cho 25 màn hình đã được mô tả trong [OpenAPI](openapi.yaml), khớp với [API_CONTRACTS.md](../docs/API_CONTRACTS.md) và schema/RPC trong migrations. Các business routes vẫn là **contract-only**; Express hiện chỉ triển khai health endpoints (`/health`, `/api/v1/health/live`, `/api/v1/health`). Scaffold cung cấp hạ tầng nền tảng (env validation, logging ẩn secret, security headers, error handling, request validation, graceful shutdown).

---

## 1. Tech Stack

| Thành phần    | Công nghệ                        | Vai trò                                                                       |
| ------------- | -------------------------------- | ----------------------------------------------------------------------------- |
| Runtime       | Node.js `>= 20`                  | Môi trường chạy server (ESM `NodeNext`)                                       |
| Web Framework | Express `^5.1.0`                 | HTTP routing & middleware pipeline                                            |
| Ngôn ngữ      | TypeScript `^5.8.3`              | Strict typing, biên dịch `src/` → `dist/` (`app.js`, `index.js`)              |
| Validation    | Zod `^3.24.2`                    | Kiểm tra biến môi trường lúc khởi động và `body`/`query`/`params` của request |
| Logging       | Pino + `pino-http`               | Structured JSON logging, tự động redact token/header nhạy cảm                 |
| Security      | Helmet + CORS                    | Security headers cơ bản, kiểm soát origin và giới hạn kích thước JSON body    |
| Testing       | Vitest + Supertest + V8 Coverage | Unit test (service/config/middleware/util) & HTTP integration test            |
| Code Quality  | ESLint + Prettier + `tsx`        | Lint + ép ranh giới Clean Architecture, format code, dev watch mode           |

---

## 2. Kiến trúc Clean Architecture

Backend áp dụng **Dependency Rule**: phụ thuộc chỉ đi **từ ngoài vào trong**. Các lớp bên trong (`models/`, `services/`) không được phép biết đến Express, HTTP request/response hay cấu hình runtime.

```mermaid
flowchart LR
  Client([HTTP Client]) --> Routes[routes/]
  Routes --> MW[middlewares/]
  MW --> Ctrl[controllers/]
  Ctrl --> Svc[services/]
  Svc --> Models[models/]
  Ctrl --> Utils[utils/]
  Svc --> Utils
  Index[index.ts] --> App[app.ts]
  Index --> Config[config/]
  App --> Routes
  App --> MW
```

### Trách nhiệm từng thư mục trong `src/`

| Thành phần         | Trách nhiệm                                                                                                                                                               | Quy tắc phụ thuộc                                                                                                                                                    |
| ------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `src/models/`      | Domain types/entities, Port/Repository interfaces (`HealthCheckProvider`, `SystemHealthReport`, ...).                                                                     | **0 phụ thuộc ngoài.** Không import `express`, `controllers`, `middlewares`, `routes`, `services`, `config`. (Đã ép bằng rule `no-restricted-imports` trong ESLint). |
| `src/services/`    | Business logic / Use cases (`HealthService`). Điều phối Port interfaces và trả về domain result.                                                                          | Chỉ phụ thuộc `models/` và `utils/` thuần. Không import `express`, `controllers`, `middlewares`, `routes`.                                                           |
| `src/controllers/` | Interface adapters: nhận `req`/`res`, gọi `services/`, chuyển kết quả sang HTTP status + response envelope.                                                               | Phụ thuộc `services/`, `models/`, `utils/`. Không chứa business logic phức tạp.                                                                                      |
| `src/middlewares/` | Xử lý cross-cutting HTTP: `requestId`, `httpLogger`, `validateRequest` (Zod), `notFound`, `errorHandler`.                                                                 | Phụ thuộc `utils/`, `config/` (nếu cần).                                                                                                                             |
| `src/routes/`      | Khai báo Express `Router`, gắn path + validation middleware + controller.                                                                                                 | Phụ thuộc `controllers/`, `middlewares/`, `utils/`.                                                                                                                  |
| `src/config/`      | Parse & validate `.env` bằng Zod (`parseEnv`, `loadConfig`), cấu hình `pino` logger (`createLogger`).                                                                     | Fail-fast nếu thiếu hoặc sai biến môi trường.                                                                                                                        |
| `src/utils/`       | Tiện ích dùng chung: `AppError`, `ERROR_CODES`, `buildSuccessResponse`, `buildErrorResponse`, `asyncHandler`.                                                             | Không chứa business state.                                                                                                                                           |
| `src/types/`       | TypeScript module augmentation (ví dụ thêm `req.requestId` lên `Express.Request`).                                                                                        | Chỉ chứa khai báo type.                                                                                                                                              |
| `src/app.ts`       | **Composition root** (`createApp`): lắp đặt security middlewares, JSON parser, logger, routes và error handler. **Không gọi `app.listen()`** để test Supertest trực tiếp. | Biên dịch ra `dist/app.js`.                                                                                                                                          |
| `src/index.ts`     | **Process entrypoint** (`bootstrap`): load config, khởi tạo logger & services, gọi `app.listen()`, xử lý graceful shutdown (`SIGINT`/`SIGTERM`).                          | Biên dịch ra `dist/index.js`.                                                                                                                                        |

> **Lưu ý về đuôi `.js` khi import trong TypeScript:** Project dùng `"module": "NodeNext"` nên các lệnh `import` nội bộ trong file `.ts` sử dụng đuôi `.js` (ví dụ `import { createApp } from './app.js'`). TypeScript và Vitest tự phân giải sang file `.ts` khi dev/test và khớp chính xác với file `.js` trong `dist/` sau khi build.

---

## 3. Cấu trúc thư mục đầy đủ

```text
backend/
├── src/
│   ├── config/
│   │   ├── env.ts                     # Schema Zod & hàm parseEnv/loadConfig
│   │   ├── logger.ts                  # Tạo Pino logger có redact secrets/PII
│   │   └── index.ts
│   ├── controllers/
│   │   ├── health.controller.ts       # HTTP handlers cho liveness & readiness
│   │   └── index.ts
│   ├── middlewares/
│   │   ├── errorHandler.middleware.ts # Chuẩn hóa mọi lỗi thành error envelope
│   │   ├── httpLogger.middleware.ts   # Request/response logger gắn requestId
│   │   ├── notFound.middleware.ts     # Chuyển route không tồn tại thành 404 AppError
│   │   ├── requestId.middleware.ts    # Đọc/tạo x-request-id cho mỗi request
│   │   ├── validate.middleware.ts     # Validate body/query/params bằng Zod
│   │   └── index.ts
│   ├── models/
│   │   ├── health.model.ts            # Domain types & HealthCheckProvider port
│   │   └── index.ts
│   ├── routes/
│   │   ├── health.routes.ts           # Routes cho /api/v1/health và /live
│   │   └── index.ts                   # Tổng hợp API router theo API_PREFIX
│   ├── services/
│   │   ├── health.service.ts          # Use case tổng hợp trạng thái sống/sẵn sàng
│   │   └── index.ts
│   ├── types/
│   │   └── express.d.ts               # Mở rộng Express.Request (requestId)
│   ├── utils/
│   │   ├── apiResponse.ts             # Helper tạo envelope success/error chuẩn
│   │   ├── appError.ts                # Lớp AppError & bảng mã lỗi ERROR_CODES
│   │   ├── asyncHandler.ts            # Wrapper bắt lỗi promise cho Express handler
│   │   └── index.ts
│   ├── app.ts                         # Express app factory -> build thành dist/app.js
│   └── index.ts                       # Server bootstrap -> build thành dist/index.js
├── test/
│   ├── unit/
│   │   ├── config/env.test.ts
│   │   ├── middlewares/requestIdAndAsync.test.ts
│   │   ├── middlewares/validateAndError.test.ts
│   │   ├── services/health.service.test.ts
│   │   └── utils/appError.test.ts
│   └── integration/
│       └── health.integration.test.ts
├── .env.example
├── .gitignore
├── .prettierignore
├── .prettierrc
├── eslint.config.mjs
├── openapi.yaml
├── package.json
├── tsconfig.build.json
├── tsconfig.json
├── vitest.config.ts
└── README.md
```

---

## 4. Cài đặt & Chạy local

### Yêu cầu môi trường

- **Node.js** `>= 20.0.0` (khuyến nghị Node 22/24 LTS)
- **npm** `>= 10`

### Các bước khởi chạy

```bash
cd backend

# 1. Cài đặt dependencies
npm install

# 2. Tạo file biến môi trường local (file .env đã được gitignore)
cp .env.example .env

# 3. Chạy server ở chế độ development (hot-reload với tsx + pino-pretty)
npm run dev
```

### Chạy bản build production (`dist/index.js`)

```bash
cd backend
npm run build
npm start
```

Sau khi chạy `npm run build`, thư mục `dist/` sẽ chứa mã JavaScript đã biên dịch (`dist/app.js`, `dist/index.js`, kèm `.d.ts` và source maps).

---

## 5. Biến môi trường (`.env`)

Tất cả biến môi trường được kiểm tra bằng Zod trong [src/config/env.ts](src/config/env.ts). Server sẽ **dừng ngay lúc khởi động** với thông báo lỗi rõ ràng nếu cấu hình sai.

| Biến                  | Mặc định                | Mô tả                                                                                                                            |
| --------------------- | ----------------------- | -------------------------------------------------------------------------------------------------------------------------------- |
| `NODE_ENV`            | `development`           | `development` \| `test` \| `production`. Khi `development` sẽ bật `pino-pretty` và trả stack trace cho lỗi 500 chưa xử lý.       |
| `HOST`                | `0.0.0.0`               | Địa chỉ bind của HTTP server.                                                                                                    |
| `PORT`                | `3000`                  | Cổng lắng nghe (`1..65535`).                                                                                                     |
| `API_PREFIX`          | `/api/v1`               | Tiền tố cho toàn bộ API routes (bắt buộc bắt đầu bằng `/`).                                                                      |
| `SHUTDOWN_TIMEOUT_MS` | `10000`                 | Thời gian chờ tối đa (ms) để đóng kết nối khi nhận `SIGINT`/`SIGTERM`.                                                           |
| `LOG_LEVEL`           | `info`                  | Mức log Pino (`fatal` \| `error` \| `warn` \| `info` \| `debug` \| `trace` \| `silent`). Trong `test` luôn tự động đặt `silent`. |
| `CORS_ORIGIN`         | `http://localhost:3000` | Danh sách origin hợp lệ phân tách bằng dấu `,` (`*` bị chặn khi `NODE_ENV=production` và tự động tắt `credentials`).             |
| `JSON_BODY_LIMIT`     | `100kb`                 | Giới hạn kích thước JSON payload đầu vào.                                                                                        |
| `APP_NAME`            | `fridgewise-backend`    | Tên service hiển thị trong log và health report.                                                                                 |
| `APP_VERSION`         | `0.1.0`                 | Phiên bản service hiển thị trong readiness report.                                                                               |
| `SUPABASE_URL`        | _(tùy chọn)_            | URL của Supabase project (`https://<project-ref>.supabase.co`).                                                                  |
| `SUPABASE_ANON_KEY`   | _(tùy chọn)_            | Khóa công khai (anon key) dùng cho các request tới Supabase Auth/PostgREST theo JWT người dùng.                                  |
| `SUPABASE_API_KEY`    | _(tùy chọn)_            | Khóa API phía server/script cho các tác vụ quản trị Supabase.                                                                    |
| `DATABASE_URL`        | _(tùy chọn)_            | Chuỗi kết nối PostgreSQL khi cần truy cập DB trực tiếp.                                                                          |

> **Bảo mật:** Tuyệt đối không commit file `.env` hay đưa `SUPABASE_API_KEY`, `DATABASE_URL`, JWT, ảnh OCR hoặc thông tin cá nhân vào code/log/README.

---

## 6. Chuẩn Request / Response & Error Envelope

### Correlation ID (`x-request-id`)

- Mọi request đi qua `requestIdMiddleware` đều nhận được một `requestId` (tái sử dụng header `x-request-id` nếu hợp lệ theo `[A-Za-z0-9._-]{1,128}`, hoặc tự sinh UUID).
- Server luôn gắn lại header `x-request-id` trong response và đính kèm vào `error.requestId` khi có lỗi.

### Response thành công

```json
{
  "success": true,
  "data": { ... },
  "meta": { ... }
}
```

_(Trường `meta` chỉ xuất hiện khi truyền vào.)_

### Response lỗi chuẩn hóa

```json
{
  "success": false,
  "error": {
    "code": "VALIDATION_ERROR",
    "message": "Request validation failed",
    "details": [
      {
        "location": "body",
        "path": "name",
        "message": "Required"
      }
    ],
    "requestId": "550e8400-e29b-41d4-a716-446655440000"
  }
}
```

Các mã lỗi ổn định được định nghĩa trong `ERROR_CODES` ([src/utils/appError.ts](src/utils/appError.ts)):

- `VALIDATION_ERROR` (`400`)
- `UNAUTHORIZED` (`401`)
- `FORBIDDEN` (`403`)
- `NOT_FOUND` (`404`)
- `CONFLICT` (`409`)
- `PAYLOAD_TOO_LARGE` (`413`)
- `UNSUPPORTED_MEDIA_TYPE` (`415`)
- `RATE_LIMITED` (`429`)
- `INTERNAL_ERROR` (`500`)
- `SERVICE_UNAVAILABLE` (`503`)

---

## 7. Endpoints hiện có

| Method | Path                  | Mô tả                                                                                      | Status                                      |
| ------ | --------------------- | ------------------------------------------------------------------------------------------ | ------------------------------------------- |
| `GET`  | `/health`             | Infrastructure liveness probe (nhẹ, không gọi dependency ngoài).                           | `200`                                       |
| `GET`  | `/api/v1/health/live` | Liveness endpoint dưới versioned API prefix.                                               | `200`                                       |
| `GET`  | `/api/v1/health`      | Readiness endpoint chạy qua đầy đủ `route → controller → service → HealthCheckProvider[]`. | `200` (`ok`/`degraded`) hoặc `503` (`down`) |

Ví dụ kiểm tra nhanh bằng `curl`:

```bash
curl -i http://localhost:3000/api/v1/health
```

---

## 8. Scripts, Kiểm thử & Quality Gates

| Lệnh                       | Mục đích                                                                                                                                                                     |
| -------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `npm run dev`              | Chạy server dev với hot-reload (`tsx watch src/index.ts`)                                                                                                                    |
| `npm run build`            | Biên dịch TypeScript `src/` → `dist/` (`app.js`, `index.js`)                                                                                                                 |
| `npm start`                | Chạy bản production đã build (`node dist/index.js`)                                                                                                                          |
| `npm run typecheck`        | Kiểm tra toàn bộ type (`tsc -p tsconfig.json --noEmit`)                                                                                                                      |
| `npm run lint`             | Chạy ESLint + kiểm tra Clean Architecture import boundaries                                                                                                                  |
| `npm run lint:fix`         | Tự động sửa các lỗi ESLint có thể fix                                                                                                                                        |
| `npm run format`           | Format toàn bộ codebase bằng Prettier                                                                                                                                        |
| `npm run format:check`     | Kiểm tra format theo chuẩn Prettier                                                                                                                                          |
| `npm test`                 | Chạy toàn bộ unit + integration tests với Vitest                                                                                                                             |
| `npm run test:unit`        | Chỉ chạy tests trong `test/unit/`                                                                                                                                            |
| `npm run test:integration` | Chỉ chạy HTTP tests trong `test/integration/`                                                                                                                                |
| `npm run test:coverage`    | Chạy test và xuất báo cáo coverage (`coverage/`)                                                                                                                             |
| `npm run check`            | **Full quality gate:** `format:check` + `lint` + `typecheck` + `test` + `build`                                                                                              |
| `npm run test:live`        | Test tích hợp với Supabase thật (`test/live/`), chỉ chạy khi có `F06_LIVE=1` + tài khoản test qua biến môi trường; xem hợp đồng F06 §8.2                                     |
| `npm run smoke`            | Smoke API không phá hủy với Supabase thật (`scripts/smoke/`), cần backend đang chạy + `SMOKE_EMAIL`/`SMOKE_PASSWORD`; xem [scripts/smoke/README.md](scripts/smoke/README.md) |

Trước khi tạo PR, hãy đảm bảo chạy `npm run check` đạt 0 lỗi.

---

## 9. Hướng dẫn mở rộng khi thêm một Feature mới

Khi triển khai một operation đã có trong [OpenAPI contract](openapi.yaml) và [DB schema](../docs/DATA_MODEL.md), hãy thêm module (ví dụ `inventory` hoặc `fridges`) theo thứ tự từ trong ra ngoài:

1. **Định nghĩa Domain & Port Interface (`src/models/<feature>.model.ts`)**:
   - Tạo entity types và repository/provider interface (ví dụ `FridgeRepository`).
   - Không import Express, Supabase SDK hay HTTP types vào `models/`.
2. **Viết Use Case / Service (`src/services/<feature>.service.ts`)**:
   - Nhận repository interface qua constructor (Dependency Injection).
   - Thực thi business invariants (ví dụ kiểm tra membership, idempotency, transaction boundaries) và ném `AppError` khi vi phạm rule.
   - Viết unit test trong `test/unit/services/<feature>.service.test.ts` bằng fake/in-memory repository.
3. **Tạo Repository Adapter (`src/repositories/` hoặc `src/adapters/` khi tích hợp DB)**:
   - Implement interface trong `src/models/` để kết nối Supabase PostgreSQL/Storage.
4. **Tạo Validation Schema & Controller (`src/controllers/<feature>.controller.ts`)**:
   - Dùng `validateRequest(...)` với Zod schema để kiểm tra `params`, `query`, `body`.
   - Controller chỉ map dữ liệu giữa HTTP và Service, trả về `buildSuccessResponse(...)`.
5. **Đăng ký Route (`src/routes/<feature>.routes.ts` & `src/routes/index.ts`)**:
   - Bọc async handlers bằng `asyncHandler(...)` và gắn middleware xác thực/phân quyền phù hợp.
6. **Viết Integration Test (`test/integration/<feature>.integration.test.ts`)**:
   - Gọi `createApp(...)` với dependency giả lập/test container qua `supertest` mà không cần mở port mạng.

---

## 10. Tài liệu liên quan trong Repo

- [README tổng dự án](../README.md)
- [Kiến trúc hệ thống](../docs/ARCHITECTURE.md)
- [API Contracts](../docs/API_CONTRACTS.md)
- [OpenAPI 3.1](openapi.yaml) — DTO, errors, examples và feature map 25 màn hình
- [Mô hình dữ liệu Supabase](../docs/DATA_MODEL.md)
- [Nhật ký quyết định kiến trúc](../docs/DECISIONS.md)
- [Quy trình đóng góp & Git workflow](../CONTRIBUTING.md)
