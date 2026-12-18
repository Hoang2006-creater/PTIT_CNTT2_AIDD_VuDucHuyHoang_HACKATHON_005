# AGENTS.md – Quy ước dự án CateringBox (AIDD Hackathon 01 – Đề 05)

Tài liệu này quy định các nguyên tắc kỹ thuật, kiến trúc và quy trình làm việc bắt buộc khi phát triển dự án **CateringBox** trong thư mục `starter-kit/`. Mọi thay đổi mã nguồn phải tuân thủ tuyệt đối và có thể kiểm chứng được.

---

## 1. Công nghệ và môi trường chuẩn

- **Backend:** Java 17, Spring Boot 3.3.5, Spring Web, Spring Data JPA, Gradle (`gradlew.bat` trên Windows), MySQL 8 (`mysql-connector-j`).
- **Frontend:** React 18, Vite 5 (cổng `5173`, proxy `/api` → `http://localhost:8080`).
- **Cơ sở dữ liệu:** MySQL 8 (`cateringbox_db`, UTF-8 `utf8mb4_unicode_ci`), Hibernate `ddl-auto=update`.
- **Cấu hình môi trường:** Đọc từ `cateringbox-order/.env` thông qua `spring.config.import=optional:file:../.env[.properties]` (chạy backend từ thư mục `cateringbox-order/backend/`).

---

## 2. Kiến trúc và quy ước mã nguồn

1. **Tuân thủ kiến trúc phân lớp hiện có của Backend (`com.cateringbox`):**
   - `controller/`: Chỉ nhận request, gọi `Service` và trả response JSON/HTTP status. Không chứa logic nghiệp vụ hay truy vấn DB trực tiếp.
   - `service/`: Chứa toàn bộ quy tắc nghiệp vụ, kiểm tra dữ liệu đầu vào, tính toán tiền/phí/VAT/báo cáo và điều phối transaction (`@Transactional` khi ghi nhiều bảng).
   - `repository/`: Giao tiếp CSDL qua Spring Data JPA (`JpaRepository`).
   - `dto/`: Đối tượng request/response API (không tái sử dụng entity làm request body).
   - `model/`: JPA Entity và Enum (`MealOrder`, `MenuItem`, `OrderStatus`, bảng lịch sử tăng suất mới).
   - `exception/`: Sử dụng `ApiException` và `GlobalExceptionHandler` hiện có.
2. **Quy ước đặt tên:**
   - Mọi tên tệp, lớp, hàm, biến, hằng số, DTO, endpoint API và bảng/cột MySQL mới phải dùng **tiếng Anh có nghĩa**, nhất quán với codebase hiện tại (`camelCase` cho Java/JS, `PascalCase` cho class/component, `snake_case` cho bảng/cột SQL).
3. **Backend là nguồn chân lý (Single Source of Truth) cho nghiệp vụ:**
   - Mọi quy tắc kiểm tra trạng thái, số suất còn lại, ngày giao, giờ chốt bếp, giới hạn số lần/số suất tăng, tính phí/VAT/tổng tiền và báo cáo đều phải được kiểm tra và tính toán ở Backend.
   - Frontend chỉ hỗ trợ UX (disabled/validate cơ bản, hiển thị thông báo lỗi từ API) và không thay thế kiểm tra của Backend.
4. **Định dạng lỗi API thống nhất:**
   - Mọi lỗi nghiệp vụ hoặc đầu vào phải ném `ApiException(HttpStatus, message)` để `GlobalExceptionHandler` trả JSON dạng:
     ```json
     {"error": "..."}
     ```
   - Dùng đúng mã HTTP:
     - `400 Bad Request`: Thiếu trường bắt buộc, sai kiểu/định dạng (`YYYY-MM-DD`, số nguyên âm, `newQuantity <= quantity`, vượt 30 suất/lần, sai tham số lọc/báo cáo).
     - `404 Not Found`: Không tìm thấy món ăn hoặc đơn hàng theo `id`.
     - `409 Conflict`: Vi phạm trạng thái đơn, vượt số suất còn lại, quá ngày giao, đã tới ngày giao, vi phạm giờ chốt bếp ngày mai, hoặc đã hết 2 lần tăng suất.
5. **Ngày hệ thống (`TODAY`):**
   - Mọi logic phụ thuộc ngày hiện tại **bắt buộc** gọi `mealOrderService.getToday()` đọc từ cấu hình `CATERINGBOX_TODAY` (mặc định `2026-12-16`).
   - **Cấm** dùng `LocalDate.now()`, `new Date()`, `CURDATE()` hay đồng hồ thực tế của máy trong logic nghiệp vụ.
6. **Không hard-code dữ liệu nghiệp vụ:**
   - Không hard-code ID món, ID đơn, đơn giá, hạn mức món hay ngày giao cụ thể trong logic nghiệp vụ Backend/Frontend (chỉ cho phép các hằng số quy tắc như `MIN_ORDER_QUANTITY = 5`, `MAX_MODIFY_COUNT = 2`, `MAX_ADDED_BOXES = 30`, `SERVICE_FEE_CAP = 150000`, v.v.).
7. **Không làm thay đổi trạng thái entity ngoài ý muốn:**
   - Không sửa đổi thuộc tính của JPA managed entity (ví dụ `menuItem.setDailyLimit(...)`) để tính giá trị tạm thời, tránh Hibernate tự động `UPDATE` sai dữ liệu xuống MySQL.

---

## 3. Phạm vi bất khả xâm phạm (Không được sửa)

- **Không sửa** `cateringbox-order/database/init.sql` gốc (schema bảng mới do JPA entity tạo qua `ddl-auto=update`).
- **Không sửa** và **không tự ý áp dụng** `sample-agent.diff`.
- **Không tạo** dự án mới, không thay đổi bộ công nghệ (Java/Spring Boot/MySQL/React/Vite).
- **Không triển khai** các tính năng ngoài phạm vi đề (đăng nhập, phân quyền, thanh toán online, CRUD thực đơn, chức năng huỷ đơn mới, Docker, triển khai VPS).

---

## 4. Quy ước Git và bảo mật

- **Tuyệt đối không commit:**
  - `.env` hoặc bất kỳ tệp chứa mật khẩu/bí mật nào.
  - `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, `frontend/dist/`, `*.log`, `.idea/`, `*.iml`.
- Kiểm tra `git status` và `git diff --stat` trước mỗi lần commit để bảo đảm chỉ sửa các tệp thuộc đúng phạm vi task.
- Chia commit nhỏ, rõ ràng theo từng nhóm công việc (tài liệu, từng task T01–T07, phiếu nộp bài).

---

## 5. Quy trình thực hiện và kiểm chứng mỗi task

Với mỗi task trong `docs/plan.md`, agent **bắt buộc** thực hiện theo trình tự:

1. Đọc lại yêu cầu task trong `docs/spec.md` và `docs/plan.md`.
2. Chỉ sửa các tệp trong phạm vi dự kiến của task; nếu phát sinh tệp ngoài phạm vi, phải giải thích rõ trước khi sửa.
3. Chạy kiểm thử thật sau khi hoàn thành (unit/integration test bằng `gradlew.bat test`, gọi API thật bằng `Invoke-RestMethod`/`curl` trên backend đang chạy với MySQL thật, và kiểm tra `npm run build` / UI khi có sửa frontend).
4. Báo cáo đầy đủ trước khi commit:
   - Danh sách tệp đã tạo/sửa.
   - Kết quả chạy lệnh kiểm thử thật (ca thành công và ca lỗi).
   - Xác nhận không ảnh hưởng các chức năng trước đó.
5. **Nghiêm cấm bịa đặt kết quả kiểm thử** hoặc tạo bằng chứng giả. Mọi bằng chứng ghi vào `submission.md` phải đến từ lần chạy thực tế.
