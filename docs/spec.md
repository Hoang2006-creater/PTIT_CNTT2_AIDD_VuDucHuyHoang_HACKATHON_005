# Đặc tả hệ thống – CateringBox (AIDD Hackathon 01 – Đề 05)

## 1. Tổng quan

**CateringBox** là hệ thống quản lý đặt suất ăn văn phòng cho các công ty. Hệ thống cho phép nhân viên vận hành tạo đơn đặt suất theo thực đơn và hạn mức ngày, lọc và xác nhận đơn, tăng số suất có tính phí bậc thang và lưu lịch sử, ghi nhận giao đơn (tính phí dịch vụ và VAT), và xem báo cáo tổng hợp theo ngày giao.

- **Ngày hệ thống (`TODAY`):** Đọc từ biến môi trường `CATERINGBOX_TODAY` (mặc định `2026-12-16`).
- **Tài liệu nguồn quy tắc:** Dựa trên yêu cầu đề 05, mã nguồn starter-kit và dữ liệu mẫu tại `cateringbox-order/database/init.sql`.

---

## 2. User Stories

1. **US-01 (Tạo đơn đúng hạn mức ngày):** Là nhân viên vận hành, tôi muốn hệ thống chặn tạo đơn vượt quá số suất còn lại của món trong ngày giao để bếp không bị quá tải.
2. **US-02 (Lọc đơn theo ngày giao):** Là nhân viên vận hành, tôi muốn lọc danh sách đơn theo ngày giao (và kết hợp trạng thái) để theo dõi kế hoạch bếp từng ngày.
3. **US-03 (Xác nhận đơn):** Là nhân viên vận hành, tôi muốn xác nhận các đơn `PENDING` chưa qua ngày giao sang `CONFIRMED` để chốt đơn với khách.
4. **US-04 (Tăng suất & lịch sử):** Là nhân viên vận hành, tôi muốn tăng số suất cho đơn `PENDING`/`CONFIRMED` (trước giờ chốt bếp) với phí bậc thang và lưu lịch sử bền vững trong MySQL để đối soát.
5. **US-05 (Giao đơn & tính tổng tiền):** Là nhân viên vận hành, tôi muốn ghi nhận giao đơn `CONFIRMED` đúng ngày `TODAY` kèm số phút trễ để hệ thống tự tính phí dịch vụ, VAT và tổng thanh toán.
6. **US-06 (Báo cáo theo ngày giao):** Là quản lý vận hành, tôi muốn xem báo cáo theo một ngày giao gồm số đơn đã giao, tổng số suất, tổng doanh thu và tỷ lệ lấp đầy công suất bếp.

---

## 3. Quy tắc nghiệp vụ chi tiết

### 3.1. Nhóm 4.1 – Tạo đơn, lọc theo ngày giao, xác nhận đơn

#### A. Kiểm tra số suất còn lại khi tạo đơn (`POST /api/orders`)
- Giữ nguyên các kiểm tra hiện có: `companyName` không rỗng (`400`), `menuItemId` hợp lệ (`400`/`404`), `deliveryDate` đúng định dạng `YYYY-MM-DD` và `deliveryDate > TODAY` (`400`), `quantity` là số nguyên `>= 5` (`400`).
- **Tính số suất còn lại (`remainingBoxes`) của một `menuItem` trong một `deliveryDate`:**
  - Trạng thái giữ suất: `PENDING`, `CONFIRMED`, `DELIVERED`.
  - Trạng thái **không** giữ suất: `CANCELLED`.
  - Công thức:
    `usedBoxes = SUM(quantity)` của các đơn cùng `menuItemId`, cùng `deliveryDate` và `status IN (PENDING, CONFIRMED, DELIVERED)`.
    `remainingBoxes = menuItem.dailyLimit - usedBoxes`.
- **Quy tắc kiểm tra:**
  - Nếu `quantity > remainingBoxes` → trả `409 Conflict` với `{"error": "..."}`, không tạo đơn.
  - Nếu `quantity == remainingBoxes` (và `>= 5`) → tạo đơn thành công `201 Created`.
  - Tuyệt đối không thay đổi `menuItem.dailyLimit` trong CSDL.

#### B. Lọc danh sách đơn theo ngày giao (`GET /api/orders`)
- Tham số query tùy chọn:
  - `status`: một trong `PENDING`, `CONFIRMED`, `DELIVERED`, `CANCELLED`. Sai giá trị → `400 Bad Request`.
  - `date`: chuỗi ngày `YYYY-MM-DD` hợp lệ theo lịch (kiểm tra chặt bằng `parseStrictDate`). Sai định dạng hoặc ngày không tồn tại (VD `2026-02-30`) → `400 Bad Request`.
- Có thể truyền độc lập `date`, độc lập `status`, cả hai `date` và `status`, hoặc không truyền gì.
- Kết quả luôn sắp xếp theo `id` tăng dần (`ORDER BY id ASC`).

#### C. Xác nhận đơn (`POST /api/orders/{id}/confirm`)
- Nếu đơn không tồn tại → `404 Not Found`.
- Chỉ cho phép xác nhận đơn có trạng thái `PENDING`. Nếu là `CONFIRMED`, `DELIVERED`, hoặc `CANCELLED` → `409 Conflict`.
- Chỉ cho phép xác nhận đơn có `deliveryDate >= TODAY` (từ ngày hôm nay trở đi). Nếu `deliveryDate < TODAY` → `409 Conflict`.
- Thành công: cập nhật `status = CONFIRMED`, lưu DB, trả `200 OK` với `{"order": ...}`.

---

### 3.2. Nhóm 4.2 – Tăng suất và lịch sử tăng suất

#### A. Điều kiện được tăng suất (`POST /api/orders/{id}/quantity`)
- `newQuantity` bắt buộc, phải là số nguyên lớn hơn `order.quantity`. Nếu thiếu hoặc `newQuantity <= order.quantity` → `400 Bad Request`.
- `addedBoxes = newQuantity - order.quantity`.
- Mỗi lần tăng tối đa `30` suất: nếu `addedBoxes > 30` → `400 Bad Request`.
- Nếu đơn không tồn tại → `404 Not Found`.
- Chỉ áp dụng cho đơn có trạng thái `PENDING` hoặc `CONFIRMED`. Nếu là `DELIVERED` hoặc `CANCELLED` → `409 Conflict`.
- Không tăng suất khi `deliveryDate <= TODAY` → `409 Conflict`.
- Áp dụng thêm **Quy tắc tự quyết mục 4.3 (giờ chốt bếp ngày mai)** tại Mục 3.3 bên dưới: không tăng suất khi `deliveryDate == TODAY + 1` → `409 Conflict`.
  - Tổng hợp điều kiện ngày cho tăng suất: chỉ cho phép khi `deliveryDate > TODAY.plusDays(1)` (tức từ `TODAY + 2` trở đi; với `TODAY = 2026-12-16` thì từ `2026-12-18` trở đi).
- Mỗi đơn được tăng tối đa `2` lần: nếu `order.modifyCount >= 2` → `409 Conflict`.
- Kiểm tra hạn mức ngày: `addedBoxes` không được vượt quá `remainingBoxes` của `order.menuItem` trong `order.deliveryDate` (vì `order.quantity` hiện tại đã nằm trong `usedBoxes`). Nếu `addedBoxes > remainingBoxes` → `409 Conflict`.

#### B. Công thức tính phí tăng suất
- Tính **riêng cho từng lần tăng** (không cộng dồn `addedBoxes` giữa lần 1 và lần 2):
  - Từ suất thêm thứ 1 đến thứ 10 (`fullPriceBoxes = min(addedBoxes, 10)`): tính `100%` của `order.unitPrice`.
  - Từ suất thêm thứ 11 trở đi (`discountedBoxes = max(addedBoxes - 10, 0)`): tính `90%` của `order.unitPrice`.
  - Công thức chính xác (tránh sai số số thực):
    `fee = order.unitPrice * fullPriceBoxes + Math.round(order.unitPrice * 0.9 * discountedBoxes)` (hoặc dùng `BigDecimal` / số nguyên `(order.unitPrice * 9 / 10) * discountedBoxes` vì mọi `unitPrice` đều chia hết cho 10; ưu tiên `BigDecimal` làm tròn `HALF_UP` để tổng quát).

#### C. Cập nhật dữ liệu và lưu lịch sử bền vững (MySQL)
- Thực hiện trong cùng `@Transactional`:
  - `order.quantity = newQuantity`
  - `order.modifyCount = order.modifyCount + 1`
  - `order.addedAmount = order.addedAmount + fee`
  - **Không thay đổi `order.baseAmount` và `order.unitPrice`.**
- Lưu 1 bản ghi mới vào bảng `quantity_change_logs` trong MySQL (JPA entity `QuantityChangeLog`) gồm:
  - `id` (BIGINT PK auto-increment)
  - `order_id` (BIGINT NOT NULL)
  - `old_quantity` (INT NOT NULL)
  - `new_quantity` (INT NOT NULL)
  - `added_boxes` (INT NOT NULL)
  - `fee` (INT NOT NULL)
  - `created_at` (DATE NOT NULL, lưu `getToday()`)
- Tải lại trang hoặc khởi động lại backend vẫn đọc lại được lịch sử qua `GET /api/orders/{id}`.

---

### 3.3. Quy tắc tự quyết mục 4.3 – Tăng suất sau giờ chốt bếp (Đơn giao ngày mai)

> **Vị trí quyết định cho phiếu nộp bài (`submission.md` mục 1):** `docs/spec.md`, mục **3.3. Quy tắc tự quyết mục 4.3 – Tăng suất sau giờ chốt bếp**.

- **Câu hỏi:** Có cho tăng suất đối với đơn giao ngày mai (`deliveryDate == TODAY + 1`) khi bếp đã chốt không?
- **Quyết định:** **Không cho phép**, trả về **HTTP `409 Conflict`** với thông báo lỗi rõ ràng (VD: `{"error": "Kitchen cutoff passed for tomorrow's delivery; boxes can no longer be added"}`).
- **Lý do nghiệp vụ:** Bếp đã chốt định lượng nguyên liệu và kế hoạch sản xuất cho ngày hôm sau nên không thể bổ sung suất ăn phát sinh.
- **Phạm vi áp dụng:** Quy tắc này **chỉ áp dụng cho thao tác tăng suất** (`POST /api/orders/{id}/quantity`), **không áp dụng** cho tạo đơn mới (`POST /api/orders`) hay xác nhận đơn (`POST /api/orders/{id}/confirm`).
- **Ca kiểm chứng bắt buộc:** Với `CATERINGBOX_TODAY=2026-12-16`, đơn `#3` (Cong ty Sao Viet, `CONFIRMED`, `deliveryDate=2026-12-17`, `quantity=25`), gửi yêu cầu tăng suất từ `25` lên `26` suất phải trả `409 Conflict`, đồng thời `quantity`, `modifyCount`, `addedAmount` của đơn `#3` và bảng `quantity_change_logs` không thay đổi.

---

### 3.4. Nhóm 4.3 – Giao đơn, tính phí dịch vụ/VAT và Báo cáo theo ngày giao

#### A. Giao đơn (`POST /api/orders/{id}/deliver`)
- Nếu đơn không tồn tại → `404 Not Found`.
- Chỉ cho phép giao đơn có `status == CONFIRMED` **và** `deliveryDate.equals(TODAY)`:
  - Sai trạng thái (`PENDING`, `DELIVERED`, `CANCELLED`) → `409 Conflict`.
  - Chưa tới ngày giao (`deliveryDate > TODAY`) hoặc đã qua ngày giao (`deliveryDate < TODAY`) → `409 Conflict`.
- `lateMinutes`:
  - Tùy chọn trong request body; nếu bỏ trống/`null` thì mặc định `0`.
  - Phải là số nguyên `>= 0`. Nếu `< 0` hoặc không phải số nguyên hợp lệ → `400 Bad Request`.
- **Công thức tính tiền:**
  1. **Tạm tính (`subtotal`):**
     `subtotal = order.baseAmount + order.addedAmount`
  2. **Phí dịch vụ (`serviceFee`):**
     - Nếu `lateMinutes >= 30`: `serviceFee = 0` (miễn phí dịch vụ do giao trễ).
     - Nếu `lateMinutes < 30`:
       - Tính `5%` của `subtotal`, **làm tròn lên hàng nghìn** (`CEILING` tới bội số `1000`):
         `rawFee = ceil((subtotal * 5) / 100.0 / 1000.0) * 1000`
         (dùng số nguyên tránh sai số: `((subtotal * 5L + 99999L) / 100000L) * 1000L`).
       - Trần tối đa: `serviceFee = Math.min(rawFee, 150000)`.
  3. **Thuế VAT (`vatAmount`):**
     - Tính `8%` trên `(subtotal + serviceFee)`, **làm tròn hàng nghìn gần nhất, từ 500 làm tròn lên** (`HALF_UP` tới bội số `1000`):
       `vatAmount = (((subtotal + serviceFee) * 8L + 50000L) / 100000L) * 1000L` (tương đương `BigDecimal` nhân `0.08`, chia `1000`, `RoundingMode.HALF_UP`, nhân `1000`).
  4. **Tổng thanh toán (`totalAmount`):**
     `totalAmount = subtotal + serviceFee + vatAmount`
- **Lưu kết quả:**
  - `order.lateMinutes = lateMinutes`
  - `order.serviceFee = serviceFee`
  - `order.vatAmount = vatAmount`
  - `order.totalAmount = totalAmount`
  - `order.deliveredDate = TODAY`
  - `order.status = OrderStatus.DELIVERED`
  - Trả `200 OK` với `{"order": ...}`.

> **Đối chiếu công thức với dữ liệu mẫu `init.sql`:**
> - Đơn `#11` (`subtotal=1,200,000`, `late=0`): `serviceFee=60,000`, `vat=101,000`, `total=1,361,000` (khớp).
> - Đơn `#12` (`subtotal=1,575,000`, `late=0`): `5%=78,750 → 79,000`, `8%(1,654,000)=132,320 → 132,000`, `total=1,786,000` (khớp).
> - Đơn `#13` (`subtotal=1,400,000`, `late=40`): `serviceFee=0`, `vat=112,000`, `total=1,512,000` (khớp).
> - Đơn `#14` (`subtotal=1,199,000`, `late=10`): `5%=59,950 → 60,000`, `8%(1,259,000)=100,720 → 101,000`, `total=1,360,000` (khớp).
> - Đơn `#16` (`subtotal=600,000`, `late=0`): `serviceFee=30,000`, `8%(630,000)=50,400 → 50,000`, `total=680,000` (khớp).

#### B. Báo cáo theo ngày giao (`GET /api/reports/daily?date=YYYY-MM-DD`)
- Tham số `date` **bắt buộc**, đúng định dạng `YYYY-MM-DD` hợp lệ theo lịch. Nếu thiếu hoặc sai → `400 Bad Request`.
- Chỉ tính các đơn có `deliveryDate == date` **và** `status == DELIVERED` (không tính `PENDING`, `CONFIRMED`, `CANCELLED`).
- Các chỉ số trả về:
  - `date`: ngày báo cáo (`YYYY-MM-DD`).
  - `deliveredOrderCount` (số đơn đã giao): số lượng đơn thỏa điều kiện.
  - `deliveredBoxes` (tổng số suất đã giao): `SUM(quantity)` của các đơn thỏa điều kiện.
  - `totalRevenue` (tổng doanh thu): `SUM(totalAmount)` của các đơn thỏa điều kiện.
  - `totalDailyCapacity`: `SUM(dailyLimit)` của **tất cả món** trong `menu_items` (với dữ liệu mẫu là `60+50+40+30+40+30 = 250`).
  - `fillRatePercent` (tỷ lệ lấp đầy, số nguyên `%`):
    - Nếu `totalDailyCapacity == 0` thì `0`.
    - Ngược lại: `BigDecimal.valueOf(deliveredBoxes * 100L).divide(BigDecimal.valueOf(totalDailyCapacity), 0, RoundingMode.HALF_UP).intValue()`.
- Nếu ngày đó không có đơn `DELIVERED`, trả `200 OK` với các giá trị số bằng `0`.

---

## 4. Thiết kế API dự kiến

| Method | Endpoint | Request / Query | Response thành công | Mã lỗi |
|---|---|---|---|---|
| `GET` | `/api/health` | — | `200`: `{"ok": true, "today": "2026-12-16"}` | — |
| `GET` | `/api/menu-items` | — | `200`: `{"menuItems": [...]}` | — |
| `GET` | `/api/orders` | `?status=...&date=YYYY-MM-DD` | `200`: `{"orders": [...]}` (ID tăng dần) | `400` |
| `GET` | `/api/orders/{id}` | — | `200`: `{"order": {...}, "history": [...]}` | `404` |
| `POST` | `/api/orders` | `{"menuItemId", "companyName", "deliveryDate", "quantity"}` | `201`: `{"order": {...}}` | `400`, `404`, `409` |
| `POST` | `/api/orders/{id}/confirm` | — | `200`: `{"order": {...}}` | `404`, `409` |
| `POST` | `/api/orders/{id}/quantity` | `{"newQuantity": 30}` | `200`: `{"order": {...}, "fee": ..., "history": [...]}` | `400`, `404`, `409` |
| `POST` | `/api/orders/{id}/deliver` | `{"lateMinutes": 0}` (tùy chọn) | `200`: `{"order": {...}}` | `400`, `404`, `409` |
| `GET` | `/api/reports/daily` | `?date=YYYY-MM-DD` | `200`: `{"date", "deliveredOrderCount", "deliveredBoxes", "totalRevenue", "totalDailyCapacity", "fillRatePercent"}` | `400` |

---

## 5. Acceptance Criteria & Trường hợp biên

### Nhóm 4.1
- [ ] Tạo đơn món `#1` ngày `2026-12-18` (đã có `#5`=40, `#6`=15, còn 5 suất) với `quantity=6` → `409`.
- [ ] Tạo đơn món `#1` ngày `2026-12-18` với `quantity=5` → `201`; kiểm tra `menu_items.daily_limit` của món `#1` vẫn bằng `60`.
- [ ] Đơn `CANCELLED` (như `#8` món `#2` ngày `2026-12-18`) không chiếm suất còn lại.
- [ ] `GET /api/orders?date=2026-12-18&status=PENDING` trả đúng `#5`, `#7` theo thứ tự ID tăng dần.
- [ ] `GET /api/orders?date=2026-02-30` hoặc `date=18-12-2026` → `400`.
- [ ] Xác nhận đơn `#2` (`PENDING`, `2026-12-16 == TODAY`) → `200`, `CONFIRMED`.
- [ ] Xác nhận đơn đã `CONFIRMED`/`CANCELLED`/`DELIVERED`, hoặc `PENDING` có `deliveryDate < TODAY` → `409`; đơn không tồn tại → `404`.

### Nhóm 4.2 & Quy tắc tự quyết 4.3
- [ ] Tăng suất đơn `#7` (`2026-12-18`, `PENDING`, `qty=20`, `unitPrice=48000`) thêm 10 suất (`newQuantity=30`) → `200`, `fee=480000`, `modifyCount=1`, `baseAmount` không đổi (`960000`), có bản ghi trong `quantity_change_logs`.
- [ ] Tăng suất thêm từ 11 suất trở lên (VD thêm 12 suất, `unitPrice=48000`) → 10 suất đầu 100% + 2 suất sau 90% = `566400`.
- [ ] Tăng suất lần 2 tính phí độc lập với lần 1; tăng suất lần 3 (như đơn `#9` có `modifyCount=2`) → `409`.
- [ ] Tăng vượt số suất còn lại (như đơn `#4` còn 5 suất, thêm 6) → `409`.
- [ ] Tăng `> 30` suất trong 1 lần hoặc `newQuantity <= quantity` hoặc `null` → `400`.
- [ ] Tăng suất đơn có `deliveryDate <= TODAY` (như đơn `#1` ngày `2026-12-16`) → `409`.
- [ ] Tăng suất đơn giao ngày mai sau giờ chốt bếp (đơn `#3` giao `2026-12-17`, tăng `25 → 26`) → `409`, dữ liệu không đổi.
- [ ] Tải lại trang / gọi `GET /api/orders/{id}` vẫn hiển thị đủ lịch sử tăng suất từ MySQL.

### Nhóm 4.3
- [ ] Giao đơn `#1` (`CONFIRMED`, `2026-12-16`, `subtotal=1,350,000`, `lateMinutes=0`) → `serviceFee=68,000`, `vatAmount=113,000`, `totalAmount=1,531,000`, `deliveredDate=2026-12-16`, `status=DELIVERED`.
- [ ] Giao đơn có `subtotal > 3,000,000` đúng giờ → `serviceFee` chạm trần `150,000`.
- [ ] Giao đơn `#20` (`CONFIRMED`, `2026-12-16`, `subtotal=1,100,000`, `lateMinutes=30`) → `serviceFee=0`, `vatAmount=88,000`, `totalAmount=1,188,000`.
- [ ] Giao đơn với `lateMinutes=-1` → `400`.
- [ ] Giao đơn `PENDING` (`#2`) hoặc đơn chưa tới ngày giao (`#3` ngày `2026-12-17`) hoặc đơn đã `DELIVERED`/`CANCELLED` → `409`.
- [ ] `GET /api/reports/daily?date=2026-12-15` → `deliveredOrderCount=4`, `deliveredBoxes=100`, `totalRevenue=5338000`, `totalDailyCapacity=250`, `fillRatePercent=40`.
- [ ] `GET /api/reports/daily` (thiếu `date`) hoặc `date=invalid` → `400`.

---

## 6. Phạm vi không làm (Out of Scope)

- Đăng nhập, đăng ký, phân quyền người dùng (Authentication / Authorization).
- Thanh toán trực tuyến / cổng thanh toán.
- CRUD thực đơn (`menu_items`).
- Tính năng huỷ đơn hàng mới (`CANCELLED`).
- Đóng gói Docker, CI/CD hay triển khai lên VPS/Cloud.
- Chỉnh sửa dữ liệu mẫu trong `database/init.sql` hoặc thêm tính năng ngoài yêu cầu đề 05.
