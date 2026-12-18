# PHIẾU NỘP BÀI – HACKATHON 01

- **Mã đề:** 05
- **Họ và tên:**
- **Lớp:**
- **Link repository GitHub:**
- **Hệ điều hành:** (Windows / macOS)
- **Phiên bản Java, Node.js:**

---

## 1. Tài liệu chuẩn bị trước khi giao việc cho agent (mục 4.5)

Ghi đường dẫn các tệp quy ước dự án, đặc tả và kế hoạch trong repository (giảng viên chấm trực tiếp trên các tệp này). Ghi rõ tệp và mục chứa quyết định của bạn về trường hợp tăng suất sau giờ chốt bếp (mục 4.3):

```text
(Ghi tại đây)
```

---

## 2. Bằng chứng chạy thật – mục 4.1 (Sửa lỗi tạo đơn, lọc theo ngày giao, xác nhận đơn)

Ghi đầu vào và kết quả chạy thật: ca thành công và ca lỗi (VD: tạo đơn vượt số suất còn lại, tạo đơn bằng đúng số suất còn lại, lọc ngày `2026-12-18` kèm trạng thái, ngày sai, xác nhận đơn đã qua ngày giao, xác nhận đơn không tồn tại).

### Phần T01 – Sửa lỗi tạo đơn vượt số suất còn lại (đã chạy thật trên DB nạp sạch từ `database/init.sql`, `CATERINGBOX_TODAY=2026-12-16`)

```shell
# Ca 1: Món 4 (dailyLimit=30, đơn #4 đã giữ 25 suất), ngày 2026-12-19, tạo 10 suất
POST http://localhost:8080/api/orders
Body: {"menuItemId":4,"companyName":"Cong ty Kiem Thu 1","deliveryDate":"2026-12-19","quantity":10}

# Ca 2: Món 4, ngày 2026-12-19, tạo đúng 5 suất còn lại
POST http://localhost:8080/api/orders
Body: {"menuItemId":4,"companyName":"Cong ty Kiem Thu 2","deliveryDate":"2026-12-19","quantity":5}

# Ca 3: Món 4, ngày 2026-12-19, tạo thêm 5 suất sau khi đã hết suất
POST http://localhost:8080/api/orders
Body: {"menuItemId":4,"companyName":"Cong ty Kiem Thu 3","deliveryDate":"2026-12-19","quantity":5}

# Ca 4: Tạo đơn dưới 5 suất (quantity=4)
POST http://localhost:8080/api/orders
Body: {"menuItemId":4,"companyName":"Cong ty Kiem Thu 4","deliveryDate":"2026-12-20","quantity":4}

# Ca 5: Món 2 (dailyLimit=50, ngày 2026-12-18 chỉ có đơn #8 CANCELLED 12 suất), tạo 50 suất
POST http://localhost:8080/api/orders
Body: {"menuItemId":2,"companyName":"Cong ty Kiem Thu 5","deliveryDate":"2026-12-18","quantity":50}

# Ca 6: Kiểm tra MySQL sau các lần tạo đơn (daily_limit không đổi, không ghi đơn lỗi)
SELECT id, name, daily_limit FROM menu_items ORDER BY id;
SELECT id, menu_item_id, company_name, delivery_date, quantity, status FROM meal_orders WHERE id >= 23 ORDER BY id;
```

```text
Ca 1 | Mong đợi: HTTP 409, không ghi DB
     | Thực tế : HTTP 409 | {"error":"Not enough boxes left for this menu item on that day (remaining: 5)"}

Ca 2 | Mong đợi: HTTP 201, tạo đơn thành công
     | Thực tế : HTTP 201 | {"order":{"id":23,"menuItem":{"id":4,"name":"Com chay thap cam","unitPrice":40000,"dailyLimit":30},"companyName":"Cong ty Kiem Thu 2","deliveryDate":"2026-12-19","quantity":5,"unitPrice":40000,"baseAmount":200000,"status":"PENDING","modifyCount":0,"addedAmount":0,"lateMinutes":0,"serviceFee":0,"vatAmount":0,"totalAmount":0,"deliveredDate":null}}

Ca 3 | Mong đợi: HTTP 409, không ghi DB
     | Thực tế : HTTP 409 | {"error":"Not enough boxes left for this menu item on that day (remaining: 0)"}

Ca 4 | Mong đợi: HTTP 400, không ghi DB
     | Thực tế : HTTP 400 | {"error":"quantity must be a whole number >= 5"}

Ca 5 | Mong đợi: HTTP 201 (đơn #8 CANCELLED không chiếm suất nên còn đủ 50 suất)
     | Thực tế : HTTP 201 | {"order":{"id":24,"menuItem":{"id":2,"name":"Com suon nuong","unitPrice":50000,"dailyLimit":50},"companyName":"Cong ty Kiem Thu 5","deliveryDate":"2026-12-18","quantity":50,"unitPrice":50000,"baseAmount":2500000,"status":"PENDING","modifyCount":0,"addedAmount":0,"lateMinutes":0,"serviceFee":0,"vatAmount":0,"totalAmount":0,"deliveredDate":null}}

Ca 6 | Mong đợi: daily_limit giữ nguyên (60, 50, 40, 30, 40, 30); chỉ có 2 đơn mới #23 và #24
     | Thực tế :
       menu_items: (1, 60), (2, 50), (3, 40), (4, 30), (5, 40), (6, 30)
       meal_orders (id >= 23):
         23 | menu_item_id=4 | Cong ty Kiem Thu 2 | 2026-12-19 | 5  | PENDING
         24 | menu_item_id=2 | Cong ty Kiem Thu 5 | 2026-12-18 | 50 | PENDING
```

---

## 3. Bằng chứng chạy thật – mục 4.2 (Tăng suất và lịch sử)

Ghi các ca: thêm 1–10 suất, thêm từ 11 suất, thêm vượt số suất còn lại, tăng suất lần 3, số suất mới sai, đơn đã tới ngày giao, xem lịch sử.

```shell
(Lệnh hoặc thao tác đã chạy)
```

```text
(Kết quả)
```

---

## 4. Bằng chứng chạy thật – mục 4.3 (Giao đơn và báo cáo)

Ghi các ca: giao đúng giờ, phí dịch vụ chạm trần, giao trễ từ 30 phút, số phút trễ sai, giao đơn chưa xác nhận hoặc chưa tới ngày giao, tăng suất sau giờ chốt bếp (theo quyết định của bạn), báo cáo một ngày, báo cáo sai tham số.

```shell
(Lệnh hoặc thao tác đã chạy)
```

```text
(Kết quả)
```

---

## 5. Phản biện mã agent – mục 4.4 (`sample-agent.diff`)

| STT | Đoạn mã lỗi | Hậu quả khi chạy thật (ví dụ bằng dữ liệu mẫu) | Cách sửa đúng |
|---|---|---|---|
| 1 | | | |
| 2 | | | |
| 3 | | | |

---

## 6. Git, phạm vi sửa và build (mục 4.5)

Dán kết quả `git log --oneline`, `git diff --stat <commit đầu> HEAD`, `git status` và `npm run build` (trong `frontend/`). Ghi 1–2 câu nhận xét: có tệp nào bị sửa ngoài phạm vi không.

```text
(Dán kết quả tại đây)
```
