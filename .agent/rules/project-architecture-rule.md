---
trigger: always_on
description: Quy tắc kiến trúc, database, bảo mật, AI Agentic RAG, UI và kiểm chứng cho toàn bộ hệ thống Weverse/Smedia (BE, FE, AI).
---

# Project Architecture & Engineering Rules (Smedia / Weverse)

Bộ quy tắc kỹ thuật dùng chung cho cả nhóm khi phát triển và bảo trì workspace `CS445`.

## 1. Kiến trúc tổng thể & Tiêu chuẩn hoàn thiện
- **Frontend (`project-illit-formula-one-team-FE`):** Next.js 16 / React 19 (`:3000`), gọi REST/SSE trực tiếp tới BE và AI service (không tạo tầng BFF API route dư thừa trừ khi có yêu cầu rõ ràng).
- **Backend (`project-illit-formula-one-team-BE/smedia`):** Spring Boot 4.0.6 Monolith (`:8080/api/v1`), tổ chức package-by-feature (`auth`, `user`, `fandom`, `post`, `interaction`, `event`, `livestream`, `dm`, `fanletter`, `notification`, `search`, `audit`, `common`).
- **AI Service (`project-illit-formula-one-team-AI`):** Python FastAPI Agentic RAG (`:8000/api/v1/ai`), tách độc lập ngang hàng BE & FE.
- **Xuất DB (`db-exports/`):** Luôn đặt ngoài thư mục Git của BE, FE và AI để tránh commit nhầm dữ liệu thật.
- **Chất lượng tính năng:** Không làm tính năng nửa vời hay hời hợt (không để mock/stub dang dở khi đã nối luồng thật); mọi chức năng phải hoàn chỉnh từ validate đầu vào, xử lý lỗi, phân quyền đến kiểm tra thực tế.

## 2. Database & Docker
- **Hai PostgreSQL tách biệt:**
  - `smedia-postgres` (`postgres:16-alpine`, host `:5433`, DB `smedia`, 40 bảng Social + Commerce).
  - `smedia-ai-postgres` (`pgvector/pgvector:pg16`, host `:5434`, DB `smedia_rag`, vector + chat history).
  - **Không** đổi image của `smedia-postgres` từ Alpine (`musl`) sang Debian `pgvector` (`glibc`) trên cùng volume `smedia_pgdata` để tránh hỏng collation/index.
- **Schema & Migration hiện tại:**
  - Ở `dev` (`application-dev.yaml`), JPA/Hibernate chạy `ddl-auto: update` cho các `@Entity` Java.
  - Ở `prod` (`application-prod.yaml`), giữ `hibernate.ddl-auto: validate` và `app.seed-initial-data: false`.
  - **Không** đặt script SQL tham chiếu bảng do Hibernate quản lý (như `"user"`) vào `BE/docker/postgres/init/`, vì `docker-entrypoint-initdb.d` chạy trước khi Spring Boot tạo bảng. Mọi script đồng bộ schema viết dạng idempotent (`IF NOT EXISTS`) trong `BE/docker/postgres/migrations/`.
  - Luôn bọc dấu ngoặc kép cho tên bảng trùng từ khóa SQL: `"user"` và `"order"`.
- **Xuất/Nạp SQL trên Windows PowerShell 5.1:** Dùng `pg_dump ... -f /tmp/file.sql` rồi `docker cp` ra ngoài; **không** dùng toán tử `>` trong PowerShell vì dễ xuất ra UTF-16 làm lỗi `psql`/`pg_restore`.

## 3. Bảo mật, Auth & Secrets
- **Tách biến cấu hình công khai và bí mật:**
  - `application.yaml` (BE) và `*.example` (FE/BE/AI) chỉ giữ cấu hình chung không nhạy cảm hoặc placeholder.
  - Mọi bí mật và cấu hình môi trường riêng (`JWT_SECRET`, mật khẩu DB, `GEMINI_API_KEY`, `SUPABASE_SERVICE_ROLE_KEY`, `seed-default-password`...) đặt trong `application-dev.yaml`, `.env`, `FE/.env.local`, `AI/.env` (đều đã gitignore).
  - **Tuyệt đối không commit** các file env/dev YAML, file `*.dump`, hoặc `*_full.sql` lên Git.
- **JWT đồng bộ giữa BE & AI:** Dùng chung `JWT_SECRET` (Base64 HMAC); FE lưu access token trong RAM (`inMemoryAccessToken`) và refresh qua HttpOnly cookie (`credentials: "include"`).
- **Kiểm tra đầy đủ trạng thái token:** Mọi endpoint cần đăng nhập (cả BE và AI) phải verify `tokenType == "ACCESS"`, `exp`, đồng thời kiểm tra `revoked_token`, `user.is_active` và `user.token_version`.
- **Phân quyền chặt chẽ:**
  - Luôn lấy `user_id` từ JWT đã xác thực, **không bao giờ** tin tham số `user_id` do client hoặc LLM tự truyền vào.
  - Các endpoint quản trị (`/api/v1/admin/**`, `/api/v1/ai/admin/**`) bắt buộc role `ADMIN` (hoặc `X-Internal-Sync-Key` hợp lệ riêng cho sync nội bộ).

## 4. Quy tắc Backend (`smedia`)
- Giữ ranh giới module sạch theo package-by-feature; khi code tính năng **Weverse Shop** trên 15 bảng commerce mới (`product`, `product_sku`, `cart`, `"order"`, `wallet`, `voucher`...), **không** import chéo repository của `post`, `dm`, `livestream` để sẵn sàng tách thành `shop-service` riêng nếu cần.
- Đầu vào controller phải dùng `@Valid` và gắn `@RateLimit` hợp lý cho các endpoint (nhất là auth, upload, stream, tác vụ ghi/tốn tài nguyên).
- Media upload đẩy qua Supabase Storage (`SupabaseMediaStorageService`), tránh trỏ hotlink URL bên ngoài không kiểm soát.

## 5. Quy tắc AI Agentic RAG Service (`project-illit-formula-one-team-AI`)
- Kết nối đọc sang DB `smedia` (`source_pool`) bắt buộc bật `default_transaction_read_only=on`.
- **Không** cấp tool chạy SQL tự do cho LLM; chỉ dùng các tool parameterized cố định trong `app/tools.py` (kết hợp `pgvector` Hybrid Search cho ngữ nghĩa và SQL tool chỉ đọc cho thống kê/xếp hạng/lọc thời gian thực).
- **Không** index dữ liệu riêng tư vào kho RAG dùng chung (`dm_*`, `member_profile`, `audit_log`, `notification`, `event_application`, `revoked_token`, `user.email`, `user.password`).
- Mặc định dùng embedding local CPU `fastembed` (384 chiều, cache trong volume `/app/model_cache` với `HF_HOME`, `HF_XET_CACHE`, `XDG_CACHE_HOME` và thư mục home ghi được cho `appuser`) + Gemini chat model (`gemini-3.5-flash-lite`) + sync tăng dần theo SHA-256 `content_hash` để không chạm trần quota free tier.
- Luôn bọc bắt lỗi 500 **bên trong** `CORSMiddleware` để lỗi runtime vẫn trả JSON kèm header CORS đầy đủ.
- Chatbot chỉ mở cho **user đã đăng nhập**; chỉ giữ và hiển thị đúng các citation `[n]` thực sự được AI trích dẫn trong câu trả lời.

## 6. Quy tắc Frontend (`project-illit-formula-one-team-FE`)
- Mọi base URL dịch vụ đọc từ biến môi trường (`NEXT_PUBLIC_API_BASE_URL`, `NEXT_PUBLIC_AI_API_BASE_URL`); **tuyệt đối không** hardcode URL, secret hay để lộ đường dẫn endpoint API ra giao diện người dùng.
- Khi thêm origin/port API mới (như `:8000` của AI service), cập nhật `connect-src` trong `next.config.ts` để không bị CSP chặn.
- Render nội dung AI/user qua React JSX an toàn (không dùng `dangerouslySetInnerHTML`); với link trích dẫn chỉ cho phép đường dẫn nội bộ bắt đầu bằng `/` (không phải `//`).
- Thiết kế UI gọn sạch: chỉ thêm icon khi có mục đích chức năng rõ ràng, không lạm dụng icon trang trí gây rối.
- Các widget nổi (như `WeverseAiChatWidget` góc dưới-trái) không được che chồng lên `WeverseDmWidget` (góc dưới-phải) hoặc Toast (giữa-dưới).

## 7. Kiểm chứng trước khi hoàn tất
- Thay đổi **AI (Python):** chạy `py_compile` / kiểm tra AST + import nội bộ; test endpoint/container khi có thay đổi runtime hoặc Dockerfile.
- Thay đổi **FE (Next.js):** chạy `npm run typecheck` và `npm run lint` cho các file liên quan.
- Thay đổi **BE (Spring Boot):** chạy biên dịch/test Maven (`./mvnw test` hoặc `compile`) kiểm tra không gãy bean hay schema.
