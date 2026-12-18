# PHIẾU NỘP BÀI – HACKATHON 01

- **Mã đề:** 05
- **Họ và tên:** Vũ Đức Huy Hoàng
- **Lớp:** HN-CNTT2
- **Link repository GitHub:** https://github.com/Hoang2006-creater/PTIT_CNTT2_AIDD_VuDucHuyHoang_HACKATHON_005
- **Hệ điều hành:** Windows
- **Phiên bản Java, Node.js:** OpenJDK 17.0.21.1 (Temurin), Node.js v22.18.0 (npm 10.9.3)

---

## 1. Tài liệu chuẩn bị trước khi giao việc cho agent (mục 4.5)

Ghi đường dẫn các tệp quy ước dự án, đặc tả và kế hoạch trong repository (giảng viên chấm trực tiếp trên các tệp này). Ghi rõ tệp và mục chứa quyết định của bạn về trường hợp tăng suất sau giờ chốt bếp (mục 4.3):

```text
- Quy ước dự án: AGENTS.md
- Đặc tả hệ thống: docs/spec.md
- Kế hoạch triển khai: docs/plan.md
- Quyết định về trường hợp tăng suất sau giờ chốt bếp (mục 4.3):
  Tệp: docs/spec.md – Mục 3.3. Quy tắc tự quyết mục 4.3 – Tăng suất sau giờ chốt bếp (Đơn giao ngày mai).
  Nội dung: Không cho phép tăng suất đối với đơn giao ngày mai (deliveryDate == TODAY + 1), trả HTTP 409 Conflict; chỉ áp dụng cho thao tác tăng suất, không áp dụng cho tạo hoặc xác nhận đơn.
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

### Phần T02 – Lọc theo ngày giao và xác nhận đơn (đã chạy thật trên DB nạp sạch từ `database/init.sql`, `CATERINGBOX_TODAY=2026-12-16`)

```shell
# Ca 1: Lọc theo ngày 2026-12-18
GET http://localhost:8080/api/orders?date=2026-12-18

# Ca 2: Lọc kết hợp ngày 2026-12-18 và trạng thái PENDING
GET http://localhost:8080/api/orders?date=2026-12-18&status=PENDING

# Ca 3: Lọc ngày không hợp lệ (2026-13-01)
GET http://localhost:8080/api/orders?date=2026-13-01

# Ca 4: Xác nhận đơn #2 (PENDING, giao đúng TODAY 2026-12-16)
POST http://localhost:8080/api/orders/2/confirm

# Ca 5: Xác nhận lại đơn #2 (đã CONFIRMED)
POST http://localhost:8080/api/orders/2/confirm

# Ca 6a & 6b: Xác nhận đơn CANCELLED (#8) và DELIVERED (#11)
POST http://localhost:8080/api/orders/8/confirm
POST http://localhost:8080/api/orders/11/confirm

# Ca 7: Xác nhận đơn không tồn tại (#999)
POST http://localhost:8080/api/orders/999/confirm

# Ca 8: Xác nhận đơn PENDING quá ngày giao (chèn tạm bản ghi delivery_date='2026-12-15', id=23, rồi xoá sau khi test)
POST http://localhost:8080/api/orders/23/confirm
```

```text
Ca 1  | Mong đợi: HTTP 200, danh sách ID [5, 6, 7, 8] tăng dần
      | Thực tế : HTTP 200 | IDs=[5,6,7,8]

Ca 2  | Mong đợi: HTTP 200, danh sách ID [5, 7] tăng dần
      | Thực tế : HTTP 200 | IDs=[5,7]

Ca 3  | Mong đợi: HTTP 400
      | Thực tế : HTTP 400 | {"error":"date is not a valid calendar date"}

Ca 4  | Mong đợi: HTTP 200, status=CONFIRMED
      | Thực tế : HTTP 200 | {"order":{"id":2,"menuItem":{"id":2,"name":"Com suon nuong","unitPrice":50000,"dailyLimit":50},"companyName":"Cong ty Minh Long","deliveryDate":"2026-12-16","quantity":20,"unitPrice":50000,"baseAmount":1000000,"status":"CONFIRMED","modifyCount":0,"addedAmount":0,"lateMinutes":0,"serviceFee":0,"vatAmount":0,"totalAmount":0,"deliveredDate":null}}

Ca 5  | Mong đợi: HTTP 409
      | Thực tế : HTTP 409 | {"error":"Only PENDING orders can be confirmed"}

Ca 6a | Mong đợi: HTTP 409 (CANCELLED)
      | Thực tế : HTTP 409 | {"error":"Only PENDING orders can be confirmed"}

Ca 6b | Mong đợi: HTTP 409 (DELIVERED)
      | Thực tế : HTTP 409 | {"error":"Only PENDING orders can be confirmed"}

Ca 7  | Mong đợi: HTTP 404
      | Thực tế : HTTP 404 | {"error":"Order not found"}

Ca 8  | Mong đợi: HTTP 409 (PENDING quá ngày giao)
      | Thực tế : TempOrderId=23 | HTTP 409 | {"error":"The delivery date has passed"}
```

---

## 3. Bằng chứng chạy thật – mục 4.2 (Tăng suất và lịch sử)

Ghi các ca: thêm 1–10 suất, thêm từ 11 suất, thêm vượt số suất còn lại, tăng suất lần 3, số suất mới sai, đơn đã tới ngày giao, xem lịch sử.

```shell
# Nạp sạch database/init.sql, CATERINGBOX_TODAY=2026-12-16, bảng quantity_change_logs tự tạo bởi JPA ddl-auto=update
# Ca 1: Đơn #5 (40 suất, còn 5 suất) tăng 40 -> 46 (vượt suất còn lại)
POST http://localhost:8080/api/orders/5/quantity   Body: {"newQuantity":46}

# Ca 2: Đơn #5 tăng 40 -> 45 (thêm 5 suất, bậc 1-10 = 100%)
POST http://localhost:8080/api/orders/5/quantity   Body: {"newQuantity":45}

# Ca 3: Đơn #7 (20 suất, unitPrice=48000) tăng 20 -> 35 (thêm 15 suất: 10*100% + 5*90%)
POST http://localhost:8080/api/orders/7/quantity   Body: {"newQuantity":35}

# Ca 4: Đơn #7 tăng lần 2: 35 -> 40 (thêm 5 suất, tính phí riêng từng lần = 5*48000)
POST http://localhost:8080/api/orders/7/quantity   Body: {"newQuantity":40}

# Ca 5: Đơn #9 (đã modifyCount=2) tăng lần 3: 18 -> 19
POST http://localhost:8080/api/orders/9/quantity   Body: {"newQuantity":19}

# Ca 6: Đơn #1 giao hôm nay (2026-12-16) tăng 30 -> 31
POST http://localhost:8080/api/orders/1/quantity   Body: {"newQuantity":31}

# Ca 7: Đơn #8 (CANCELLED), #11 (DELIVERED), #999 (không tồn tại)
POST http://localhost:8080/api/orders/8/quantity   Body: {"newQuantity":15}
POST http://localhost:8080/api/orders/11/quantity  Body: {"newQuantity":30}
POST http://localhost:8080/api/orders/999/quantity Body: {"newQuantity":30}

# Ca 8: newQuantity sai (thiếu, bằng, nhỏ hơn, số thập phân, chuỗi, thêm > 30 suất)
POST http://localhost:8080/api/orders/10/quantity  Body: {} | {"newQuantity":20} | {"newQuantity":15} | {"newQuantity":25.5} | {"newQuantity":"25"}
POST http://localhost:8080/api/orders/21/quantity  Body: {"newQuantity":41}

# Ca 9: Kiểm tra trực tiếp MySQL & khởi động lại Backend rồi gọi GET /api/orders/7
SELECT id, order_id, old_quantity, new_quantity, added_quantity, fee, created_at FROM quantity_change_logs ORDER BY id;
GET http://localhost:8080/api/orders/7
```

```text
Ca 1  | Mong đợi: HTTP 409
      | Thực tế : HTTP 409 | {"error":"Not enough boxes left for this menu item on that day (remaining: 5)"}

Ca 2  | Mong đợi: HTTP 200, fee=225000, baseAmount giữ nguyên 1800000
      | Thực tế : HTTP 200 | qty=45, base=1800000, added=225000, mod=1, fee=225000, histCount=1

Ca 3  | Mong đợi: HTTP 200, fee=696000, baseAmount giữ nguyên 960000
      | Thực tế : HTTP 200 | qty=35, base=960000, added=696000, mod=1, fee=696000, histCount=1

Ca 4  | Mong đợi: HTTP 200, fee=240000 (tính riêng lần 2), addedAmount=936000, modifyCount=2
      | Thực tế : HTTP 200 | qty=40, base=960000, added=936000, mod=2, fee=240000, histCount=2

Ca 5  | Mong đợi: HTTP 409 (lần 3)
      | Thực tế : HTTP 409 | {"error":"Maximum change limit (2) reached"}

Ca 6  | Mong đợi: HTTP 409 (đã tới ngày giao TODAY)
      | Thực tế : HTTP 409 | {"error":"The delivery day has come; boxes can no longer be added"}

Ca 7  | Mong đợi: #8 -> 409, #11 -> 409, #999 -> 404
      | Thực tế :
        #8  -> HTTP 409 | {"error":"Only PENDING or CONFIRMED orders can be changed"}
        #11 -> HTTP 409 | {"error":"Only PENDING or CONFIRMED orders can be changed"}
        #999-> HTTP 404 | {"error":"Order not found"}

Ca 8  | Mong đợi: tất cả HTTP 400
      | Thực tế :
        missing -> HTTP 400 | {"error":"newQuantity is required"}
        equal   -> HTTP 400 | {"error":"newQuantity must be greater than the current quantity"}
        less    -> HTTP 400 | {"error":"newQuantity must be greater than the current quantity"}
        decimal -> HTTP 400 | {"error":"newQuantity must be a whole integer"}
        string  -> HTTP 400 | {"error":"newQuantity must be a whole integer"}
        add>30  -> HTTP 400 | {"error":"One change adds at most 30 boxes"}

Ca 9  | Mong đợi: MySQL lưu đủ 3 dòng lịch sử; sau khi restart Backend gọi GET /api/orders/7 vẫn trả đủ 2 dòng lịch sử của đơn #7
      | Thực tế :
        MySQL quantity_change_logs:
          1 | order_id=5 | 40 -> 45 (+5)  | fee=225000 | 2026-12-16
          2 | order_id=7 | 20 -> 35 (+15) | fee=696000 | 2026-12-16
          3 | order_id=7 | 35 -> 40 (+5)  | fee=240000 | 2026-12-16
        GET /api/orders/7 (sau restart Backend): HTTP 200 | history=[{id:2,oldQuantity:20,newQuantity:35,addedQuantity:15,fee:696000,createdAt:"2026-12-16"},{id:3,oldQuantity:35,newQuantity:40,addedQuantity:5,fee:240000,createdAt:"2026-12-16"}]
```

---

## 4. Bằng chứng chạy thật – mục 4.3 (Giao đơn và báo cáo)

Ghi các ca: giao đúng giờ, phí dịch vụ chạm trần, giao trễ từ 30 phút, số phút trễ sai, giao đơn chưa xác nhận hoặc chưa tới ngày giao, tăng suất sau giờ chốt bếp (theo quyết định của bạn), báo cáo một ngày, báo cáo sai tham số.

### Tăng suất sau giờ chốt bếp (Quy tắc tự quyết tại `docs/spec.md` mục 3.3 – đã chạy thật ở T03)

```shell
# TODAY=2026-12-16, đơn #3 giao ngày mai (2026-12-17, CONFIRMED, quantity=25), tăng 25 -> 26
POST http://localhost:8080/api/orders/3/quantity   Body: {"newQuantity":26}
GET  http://localhost:8080/api/orders/3
```

```text
Mong đợi: HTTP 409, dữ liệu đơn #3 không thay đổi (quantity=25, modifyCount=0, addedAmount=0, history=[])
Thực tế : HTTP 409 | {"error":"Kitchen cutoff passed for tomorrow's delivery; boxes can no longer be added"}
          GET /api/orders/3 -> qty=25, mod=0, added=0, histCount=0
```

### Phần T04 – Giao đơn, phí dịch vụ và VAT (đã chạy thật trên DB nạp sạch từ `database/init.sql`, `CATERINGBOX_TODAY=2026-12-16`)

```shell
# Ca 1: Đơn #1 (CONFIRMED, 2026-12-16, subtotal=1350000), giao đúng giờ (lateMinutes=0)
POST http://localhost:8080/api/orders/1/deliver    Body: {"lateMinutes":0}

# Ca 2: Thử giao lại, xác nhận, tăng suất đơn #1 sau khi đã DELIVERED
POST http://localhost:8080/api/orders/1/deliver    Body: {"lateMinutes":0}
POST http://localhost:8080/api/orders/1/confirm
POST http://localhost:8080/api/orders/1/quantity   Body: {"newQuantity":35}

# Ca 3: Đơn #20 (CONFIRMED, 2026-12-16, subtotal=1100000), giao trễ 30 phút (miễn phí dịch vụ)
POST http://localhost:8080/api/orders/20/deliver   Body: {"lateMinutes":30}

# Ca 4: Các ca lỗi (PENDING #2, chưa tới ngày #3, không tồn tại #999, lateMinutes sai)
POST http://localhost:8080/api/orders/2/deliver    Body: {"lateMinutes":0}
POST http://localhost:8080/api/orders/3/deliver    Body: {"lateMinutes":0}
POST http://localhost:8080/api/orders/999/deliver  Body: {"lateMinutes":0}
POST http://localhost:8080/api/orders/2/deliver    Body: {"lateMinutes":-1} | {"lateMinutes":1.5} | {"lateMinutes":"abc"}

# Ca 5: Fixture tạm ngày 2026-12-16 (chèn tạm vào MySQL rồi xoá sau khi test, không sửa init.sql)
# - Fixture late=29 (base=1000000)
# - Fixture subtotal=1224000 (late=0 -> 5%=61200 làm tròn lên 62000)
# - Fixture subtotal=3200000 (late=0 -> 5%=160000 chạm trần 150000)
# - Fixture VAT 500 VND (base=506250, late=30 -> 8%=40500 làm tròn lên 41000 theo HALF_UP)

# Ca 6: Kiểm tra dữ liệu đã lưu trong MySQL qua GET /api/orders/1
GET  http://localhost:8080/api/orders/1
```

```text
Ca 1 | Thực tế: HTTP 200 | status=DELIVERED, late=0, fee=68000, vat=113000, total=1531000, deliveredDate=2026-12-16

Ca 2 | Thực tế:
       deliver again  -> HTTP 409 | {"error":"Only CONFIRMED orders can be delivered"}
       confirm        -> HTTP 409 | {"error":"Only PENDING orders can be confirmed"}
       changeQuantity -> HTTP 409 | {"error":"Only PENDING or CONFIRMED orders can be changed"}

Ca 3 | Thực tế: HTTP 200 | status=DELIVERED, late=30, fee=0, vat=88000, total=1188000, deliveredDate=2026-12-16

Ca 4 | Thực tế:
       PENDING #2     -> HTTP 409 | {"error":"Only CONFIRMED orders can be delivered"}
       future #3      -> HTTP 409 | {"error":"Orders can only be delivered on their delivery date"}
       not found #999 -> HTTP 404 | {"error":"Order not found"}
       late=-1        -> HTTP 400 | {"error":"lateMinutes must be a non-negative integer"}
       late=1.5       -> HTTP 400 | {"error":"lateMinutes must be a non-negative integer"}
       late="abc"     -> HTTP 400 | {"error":"lateMinutes must be a non-negative integer"}

Ca 5 | Thực tế:
       Fixture late=29 (base=1000000)       -> HTTP 200 | fee=50000, vat=84000, total=1134000
       Fixture subtotal=1224000             -> HTTP 200 | fee=62000, vat=103000, total=1389000
       Fixture subtotal=3200000 (cap)       -> HTTP 200 | fee=150000, vat=268000, total=3618000
       Fixture VAT 500 (506250*8%=40500)    -> HTTP 200 | fee=0, vat=41000, total=547250

Ca 6 | Thực tế: HTTP 200 | id=1, status=DELIVERED, fee=68000, vat=113000, total=1531000, deliveredDate=2026-12-16
```

### Phần T05 – Báo cáo theo ngày giao (đã chạy thật trên DB nạp sạch từ `database/init.sql`, `CATERINGBOX_TODAY=2026-12-16`)

```shell
# Ca 1: Ngày 2026-12-15 (4 đơn DELIVERED #12, #13, #14, #16; bỏ qua #15 CANCELLED)
GET http://localhost:8080/api/reports/daily?date=2026-12-15

# Ca 2: Ngày 2026-12-14 (1 đơn DELIVERED #11)
GET http://localhost:8080/api/reports/daily?date=2026-12-14

# Ca 3: Ngày 2026-12-20 (chưa có đơn DELIVERED)
GET http://localhost:8080/api/reports/daily?date=2026-12-20

# Ca 4: Thiếu date và date sai (2026-13-01)
GET http://localhost:8080/api/reports/daily
GET http://localhost:8080/api/reports/daily?date=2026-13-01

# Ca 5: Giao đơn #1 (late=0) và #20 (late=30) ngày 2026-12-16 rồi xem báo cáo ngày 2026-12-16
GET  http://localhost:8080/api/reports/daily?date=2026-12-16
POST http://localhost:8080/api/orders/1/deliver  Body: {"lateMinutes":0}
POST http://localhost:8080/api/orders/20/deliver Body: {"lateMinutes":30}
GET  http://localhost:8080/api/reports/daily?date=2026-12-16

# Ca 6: Kiểm tra mẫu số động (tạm chỉnh daily_limit món #6 = 20 -> tổng sức chứa = 240) & làm tròn HALF_UP 90/240 = 37.5% -> 38% (khôi phục sau test)
GET http://localhost:8080/api/reports/daily?date=2026-12-12
```

```text
Ca 1 | Thực tế: HTTP 200 | {"date":"2026-12-15","deliveredOrderCount":4,"deliveredQuantity":100,"totalDailyCapacity":250,"occupancyRate":40,"revenue":5338000}

Ca 2 | Thực tế: HTTP 200 | {"date":"2026-12-14","deliveredOrderCount":1,"deliveredQuantity":25,"totalDailyCapacity":250,"occupancyRate":10,"revenue":1361000}

Ca 3 | Thực tế: HTTP 200 | {"date":"2026-12-20","deliveredOrderCount":0,"deliveredQuantity":0,"totalDailyCapacity":250,"occupancyRate":0,"revenue":0}

Ca 4 | Thực tế:
       missing -> HTTP 400 | {"error":"date must be a valid YYYY-MM-DD date"}
       invalid -> HTTP 400 | {"error":"date is not a valid calendar date"}

Ca 5 | Thực tế:
       Before deliver -> HTTP 200 | {"date":"2026-12-16","deliveredOrderCount":0,"deliveredQuantity":0,"totalDailyCapacity":250,"occupancyRate":0,"revenue":0}
       After deliver  -> HTTP 200 | {"date":"2026-12-16","deliveredOrderCount":2,"deliveredQuantity":50,"totalDailyCapacity":250,"occupancyRate":20,"revenue":2719000}

Ca 6 | Thực tế: HTTP 200 | {"date":"2026-12-12","deliveredOrderCount":1,"deliveredQuantity":90,"totalDailyCapacity":240,"occupancyRate":38,"revenue":4536000}
```

---

## 5. Phản biện mã agent – mục 4.4 (`sample-agent.diff`)

| STT | Đoạn mã lỗi | Hậu quả khi chạy thật (ví dụ bằng dữ liệu mẫu) | Cách sửa đúng |
|---|---|---|---|
| 1 | `MealOrderService.listOrders` (`sample-agent.diff` dòng 235–243): đặt `if (status != null)` nằm bên trong nhánh `else` của `if (date != null)` (`if (date != null) { orders = ...findByDeliveryDateOrderByIdAsc(date); } else { ... if (status != null) ... }`). | Khi lọc đồng thời `date` và `status`, bộ lọc `status` bị bỏ qua hoàn toàn. Ví dụ gọi `GET /api/orders?date=2026-12-18&status=PENDING` trên dữ liệu `init.sql` đáng lẽ chỉ trả 2 đơn `#5`, `#7` (`PENDING`), nhưng mã lỗi trả cả 4 đơn `#5` (`PENDING`), `#6` (`CONFIRMED`), `#7` (`PENDING`), `#8` (`CANCELLED`). | Lọc theo điều kiện AND và sắp xếp `id` tăng dần: khi có cả `date` và `status` thì gọi `mealOrderRepository.findByDeliveryDateAndStatusOrderByIdAsc(date, status)` (hoặc tách khối lọc `status` ra ngoài nhánh `else`). |
| 2 | `MealOrderService.remainingBoxes` (`sample-agent.diff` dòng 259–266): gọi `menuItem.setDailyLimit(menuItem.getDailyLimit() - usedBoxes); return menuItem.getDailyLimit();` trực tiếp trên JPA managed entity `MenuItem`. | Hibernate dirty-checking tự động `UPDATE menu_items SET daily_limit = ...` xuống MySQL (đặc biệt trong `@Transactional` của `changeQuantity`), phá hỏng vĩnh viễn hạn mức ngày gốc của món. Ví dụ món `#1` (`Com ga xoi mo`, `daily_limit=60`) ngày `2026-12-18` có `#5` (40) + `#6` (15) = 55 suất; khi tăng suất đơn `#5` từ `40→45`, `daily_limit` của món `#1` trong DB bị ghi đè thành `5`, khiến mọi ngày khác cũng chỉ còn hạn mức 5 suất và làm sai mẫu số tổng sức chứa (`250 → 195`) của báo cáo tỷ lệ lấp đầy. | Không bao giờ sửa `menuItem.setDailyLimit(...)`; tính và trả về bằng biến cục bộ: `return Math.max(0, menuItem.getDailyLimit() - usedBoxes);`. |
| 3 | `MealOrderService.changeQuantity` (`sample-agent.diff` dòng 315–318): kiểm tra `if (order.getDeliveryDate().isBefore(today))` thay vì chặn cả ngày bằng `today`. | Điều kiện `isBefore(today)` cho kết quả `false` khi `deliveryDate == today`, nên không chặn tăng suất cho đơn giao đúng hôm nay. Với `CATERINGBOX_TODAY=2026-12-16`, đơn `#1` (`CONFIRMED`, giao `2026-12-16`, 30 suất) hoặc `#2` (`PENDING`, giao `2026-12-16`, 20 suất) đáng lẽ phải trả `409`, nhưng mã lỗi vẫn cho tăng suất thành công (`200`) và ghi sai vào DB/lịch sử ngay trong ngày giao. | Đổi điều kiện thành `if (!order.getDeliveryDate().isAfter(today))` (chặn `deliveryDate <= today`) trả `HTTP 409`, và bổ sung chặn `order.getDeliveryDate().equals(today.plusDays(1))` trả `HTTP 409` theo quy tắc tự quyết giờ chốt bếp. |

---

## 6. Git, phạm vi sửa và build (mục 4.5)

Dán kết quả `git log --oneline`, `git diff --stat <commit đầu> HEAD`, `git status` và `npm run build` (trong `frontend/`). Ghi 1–2 câu nhận xét: có tệp nào bị sửa ngoài phạm vi không.

```text
=== git log --oneline ===
fad92a4 docs: review three business logic defects in agent patch
4dcbc73 feat: implement daily delivery and revenue reports
bc663e9 feat: implement order delivery service fees and VAT
7075e64 feat: implement quantity increases tiered fees and persistent history
abaa2c8 feat: add delivery date filtering and order confirmation
f5a0e40 fix: enforce daily meal capacity when creating orders
9c7c358 docs: define project rules specification and implementation plan
5b45939 chore: initial starter-kit (Exam 05 - CateringBox)

=== git diff --stat 5b45939 HEAD ===
 AGENTS.md                                          |  79 +++++
 .../controller/MealOrderController.java            |  35 +-
 .../cateringbox/controller/ReportController.java   |  23 ++
 .../com/cateringbox/dto/ChangeQuantityRequest.java |  15 +
 .../com/cateringbox/dto/DailyReportResponse.java   |  32 ++
 .../com/cateringbox/dto/DeliverOrderRequest.java   |  15 +
 .../com/cateringbox/model/QuantityChangeLog.java   |  51 +++
 .../repository/MealOrderRepository.java            |  18 +
 .../cateringbox/repository/MenuItemRepository.java |   9 +
 .../repository/QuantityChangeLogRepository.java    |   9 +
 .../com/cateringbox/service/MealOrderService.java  | 249 ++++++++++++-
 .../cateringbox/service/MealOrderServiceTest.java  | 385 +++++++++++++++++++++
 cateringbox-order/frontend/src/App.jsx             | 346 +++++++++++++++++-
 cateringbox-order/frontend/src/api/ordersApi.js    |  42 ++-
 cateringbox-order/frontend/src/styles.css          |  34 ++
 docs/plan.md                                       | 172 +++++++++
 docs/spec.md                                       | 218 ++++++++++++
 submission.md                                      | 304 +++++++++++++++-
 18 files changed, 2010 insertions(+), 26 deletions(-)

=== git status (trước commit T07) ===
 M submission.md
(Không có tệp .env, backend/build, backend/.gradle, frontend/node_modules hay frontend/dist nào bị theo dõi trong Git.)

=== .\gradlew.bat test (trong cateringbox-order/backend/) ===
BUILD SUCCESSFUL in 8s (24/24 unit tests pass trong MealOrderServiceTest)

=== npm run build (chạy npm.cmd run build trong cateringbox-order/frontend/) ===
vite v5.4.21 building for production...
✓ 32 modules transformed.
dist/index.html                   0.42 kB │ gzip:  0.29 kB
dist/assets/index-DhAt1_vp.css    1.50 kB │ gzip:  0.63 kB
dist/assets/index-CVKgwobM.js   154.32 kB │ gzip: 49.28 kB
✓ built in 1.12s

=== Kiểm thử giao diện React trên trình duyệt ===
CHƯA KIỂM (máy chưa bật Chrome Remote Debugging nên agent không thể kết nối trình duyệt; sinh viên cần mở http://localhost:5173 kiểm tra thủ công theo hướng dẫn trước khi nộp).
```

**Nhận xét phạm vi sửa:** Không có tệp nào bị sửa ngoài phạm vi đề bài; `cateringbox-order/database/init.sql` gốc và `sample-agent.diff` được giữ nguyên 100%, đồng thời `.env` và toàn bộ thư mục build/`node_modules` đều được `.gitignore` loại trừ hoàn toàn.
