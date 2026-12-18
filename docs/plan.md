# Kế hoạch triển khai – CateringBox (AIDD Hackathon 01 – Đề 05)

Kế hoạch chia thành **7 task độc lập (`T01` → `T07`)** theo đúng thứ tự phụ thuộc nghiệp vụ. Mỗi task phải qua kiểm thử thực tế, kiểm tra `git diff --stat` đúng phạm vi rồi mới commit.

---

## T01 – Sửa kiểm tra số suất còn lại khi tạo đơn (Mục 4.1)

- **Mục tiêu:** Sửa lỗ hổng tạo đơn không kiểm tra hạn mức ngày của món ăn; chỉ tính trạng thái giữ suất (`PENDING`, `CONFIRMED`, `DELIVERED`), không tính `CANCELLED`, không sửa `menu_items.daily_limit`.
- **Phạm vi file dự kiến:**
  - `cateringbox-order/backend/src/main/java/com/cateringbox/repository/MealOrderRepository.java`
  - `cateringbox-order/backend/src/main/java/com/cateringbox/service/MealOrderService.java`
  - `cateringbox-order/backend/src/test/java/com/cateringbox/service/MealOrderServiceTest.java` (tạo mới cho unit test)
- **Tiêu chí hoàn thành:**
  - Tạo đơn vượt số suất còn lại trả `409 Conflict` (`{"error":"..."}`).
  - Tạo đơn bằng đúng số suất còn lại trả `201 Created`.
  - Đơn `CANCELLED` không chiếm suất; `menu_items.daily_limit` trong DB giữ nguyên sau mọi lần tạo đơn.
- **Ca thành công:**
  - Tạo đơn món `#1` (`Com ga xoi mo`, `dailyLimit=60`) ngày `2026-12-18` (đang dùng `40+15=55`) với `quantity=5` → `201`.
  - Tạo đơn món `#2` ngày `2026-12-18` (đơn `#8` `CANCELLED` 12 suất) với `quantity=50` → `201`.
- **Ca lỗi:**
  - Tạo đơn món `#1` ngày `2026-12-18` với `quantity=6` → `409`.
- **Cách kiểm tra thực tế:**
  - Chạy `.\gradlew.bat test` trong `cateringbox-order/backend`.
  - Reset DB bằng `init.sql`, chạy backend, gọi `POST /api/orders` bằng `Invoke-RestMethod` cho ca `quantity=6` (`409`) và `quantity=5` (`201`), kiểm tra lại `GET /api/menu-items` thấy `dailyLimit` món `#1` vẫn là `60`.

---

## T02 – Lọc theo ngày giao và xác nhận đơn (Mục 4.1)

- **Mục tiêu:** Bổ sung lọc `date=YYYY-MM-DD` kết hợp `status` (sắp xếp ID tăng dần) cho `GET /api/orders`, thêm API xác nhận đơn `POST /api/orders/{id}/confirm` và cập nhật UI lọc ngày + nút xác nhận.
- **Phạm vi file dự kiến:**
  - `cateringbox-order/backend/src/main/java/com/cateringbox/controller/MealOrderController.java`
  - `cateringbox-order/backend/src/main/java/com/cateringbox/service/MealOrderService.java`
  - `cateringbox-order/backend/src/main/java/com/cateringbox/repository/MealOrderRepository.java`
  - `cateringbox-order/frontend/src/api/ordersApi.js`
  - `cateringbox-order/frontend/src/App.jsx`
  - `cateringbox-order/frontend/src/styles.css` (nếu cần căn chỉnh layout bộ lọc/nút)
  - `cateringbox-order/backend/src/test/java/com/cateringbox/service/MealOrderServiceTest.java`
- **Tiêu chí hoàn thành:**
  - `GET /api/orders` lọc đúng theo `date`, `status`, hoặc cả hai, luôn sắp theo `id` tăng dần; sai định dạng ngày trả `400`.
  - `POST /api/orders/{id}/confirm` chỉ xác nhận đơn `PENDING` có `deliveryDate >= TODAY`; sai trạng thái hoặc quá ngày giao trả `409`; không tồn tại trả `404`.
  - Frontend có ô lọc ngày giao kết hợp dropdown trạng thái và nút xác nhận đơn `PENDING`.
- **Ca thành công:**
  - `GET /api/orders?date=2026-12-18&status=PENDING` → trả `#5`, `#7`.
  - `POST /api/orders/2/confirm` (`deliveryDate=2026-12-16 == TODAY`) → `200`, `status=CONFIRMED`.
- **Ca lỗi:**
  - `GET /api/orders?date=2026-02-30` → `400`.
  - `POST /api/orders/1/confirm` (đã `CONFIRMED`) → `409`.
  - `POST /api/orders/999/confirm` → `404`.
  - Unit test xác nhận đơn `PENDING` có `deliveryDate < TODAY` → `409`.
- **Cách kiểm tra thực tế:**
  - Chạy `.\gradlew.bat test` và gọi API thật bằng `Invoke-RestMethod`.
  - Kiểm tra UI tại `http://localhost:5173` và chạy `npm.cmd run build` trong `frontend/`.

---

## T03 – Tăng suất, tính phí bậc thang, giờ chốt bếp và lưu lịch sử (Mục 4.2 + Quy tắc tự quyết 4.3)

- **Mục tiêu:** Xây dựng chức năng tăng suất (`POST /api/orders/{id}/quantity`) và xem chi tiết kèm lịch sử (`GET /api/orders/{id}`), áp dụng quy tắc giờ chốt bếp ngày mai (`409`), lưu bảng `quantity_change_logs` trong MySQL và hiển thị trên Frontend.
- **Phạm vi file dự kiến:**
  - `cateringbox-order/backend/src/main/java/com/cateringbox/model/QuantityChangeLog.java` (mới)
  - `cateringbox-order/backend/src/main/java/com/cateringbox/repository/QuantityChangeLogRepository.java` (mới)
  - `cateringbox-order/backend/src/main/java/com/cateringbox/dto/ChangeQuantityRequest.java` (mới)
  - `cateringbox-order/backend/src/main/java/com/cateringbox/controller/MealOrderController.java`
  - `cateringbox-order/backend/src/main/java/com/cateringbox/service/MealOrderService.java`
  - `cateringbox-order/frontend/src/api/ordersApi.js`
  - `cateringbox-order/frontend/src/App.jsx`
  - `cateringbox-order/frontend/src/styles.css`
  - `cateringbox-order/backend/src/test/java/com/cateringbox/service/MealOrderServiceTest.java`
- **Tiêu chí hoàn thành:**
  - Chỉ tăng suất đơn `PENDING`/`CONFIRMED`, `newQuantity > quantity`, `addedBoxes <= 30`, `modifyCount < 2`, `addedBoxes <= remainingBoxes`, `deliveryDate > TODAY + 1`.
  - Phí tính riêng từng lần: 1–10 suất 100%, từ suất 11 tính 90%.
  - Cập nhật `quantity`, `modifyCount`, `addedAmount`, giữ nguyên `baseAmount`.
  - Lưu lịch sử vào `quantity_change_logs` trong MySQL; tải lại trang vẫn còn.
- **Ca thành công:**
  - Đơn `#7` (`2026-12-18`, `qty=20`, `unitPrice=48000`, còn 20 suất): tăng lên `28` (thêm 8 suất) → `fee=384000`, `modifyCount=1`, `baseAmount=960000`.
  - Tăng từ 11 suất trở lên (VD đơn `#10` `2026-12-21`, `qty=20`, `unitPrice=55000`, tăng lên `32`, thêm 12 suất) → `fee = 10*55000 + 2*49500 = 649000`.
  - Gọi `GET /api/orders/{id}` thấy danh sách lịch sử đúng số lần tăng.
- **Ca lỗi:**
  - Đơn `#3` (`deliveryDate=2026-12-17 == TODAY + 1`): tăng `25 → 26` → `409` (giờ chốt bếp), dữ liệu không đổi.
  - Đơn `#1` (`deliveryDate=2026-12-16 == TODAY`): tăng suất → `409`.
  - Đơn `#9` (`modifyCount=2`): tăng lần 3 → `409`.
  - Đơn `#4` (còn 5 suất): thêm 6 suất → `409`.
  - `newQuantity <= quantity`, `null`, hoặc thêm `31` suất → `400`.
- **Cách kiểm tra thực tế:**
  - Chạy `.\gradlew.bat test`.
  - Gọi API thật trên backend, tải lại trang web hoặc khởi động lại backend và gọi `GET /api/orders/{id}` để xác nhận lịch sử lưu bền vững trong MySQL.

---

## T04 – Giao đơn, phí dịch vụ và VAT (Mục 4.3)

- **Mục tiêu:** Thêm chức năng giao đơn (`POST /api/orders/{id}/deliver`) tính phí dịch vụ (5%, làm tròn lên hàng nghìn, trần `150000`, miễn khi trễ `>= 30` phút) và VAT (8% trên tạm tính + phí dịch vụ, làm tròn hàng nghìn `HALF_UP`), lưu kết quả và cập nhật giao diện Frontend.
- **Phạm vi file dự kiến:**
  - `cateringbox-order/backend/src/main/java/com/cateringbox/dto/DeliverOrderRequest.java` (mới)
  - `cateringbox-order/backend/src/main/java/com/cateringbox/controller/MealOrderController.java`
  - `cateringbox-order/backend/src/main/java/com/cateringbox/service/MealOrderService.java`
  - `cateringbox-order/frontend/src/api/ordersApi.js`
  - `cateringbox-order/frontend/src/App.jsx`
  - `cateringbox-order/frontend/src/styles.css`
  - `cateringbox-order/backend/src/test/java/com/cateringbox/service/MealOrderServiceTest.java`
- **Tiêu chí hoàn thành:**
  - Chỉ giao đơn `CONFIRMED` đúng ngày `TODAY`.
  - `lateMinutes` mặc định `0`, số âm hoặc sai kiểu trả `400`.
  - Lưu chính xác `lateMinutes`, `serviceFee`, `vatAmount`, `totalAmount`, `deliveredDate = TODAY`, `status = DELIVERED`.
- **Ca thành công:**
  - Giao đơn `#1` (`2026-12-16`, `CONFIRMED`, `base=1,350,000`, `lateMinutes=0`) → `serviceFee=68,000`, `vatAmount=113,000`, `totalAmount=1,531,000`.
  - Giao đơn `#20` (`2026-12-16`, `CONFIRMED`, `base=1,100,000`, `lateMinutes=30`) → `serviceFee=0`, `vatAmount=88,000`, `totalAmount=1,188,000`.
  - Ca phí dịch vụ chạm trần `150,000` (kiểm chứng bằng unit test và/hoặc đơn có `subtotal > 3,000,000`).
- **Ca lỗi:**
  - `lateMinutes = -5` → `400`.
  - Giao đơn `#2` (`PENDING`), `#3` (`CONFIRMED` nhưng `deliveryDate=2026-12-17 != TODAY`), `#11` (đã `DELIVERED`) → `409`.
- **Cách kiểm tra thực tế:**
  - Chạy `.\gradlew.bat test` (bao gồm đối chiếu khớp 100% với 5 đơn `DELIVERED` mẫu `#11, #12, #13, #14, #16`).
  - Gọi API thật `POST /api/orders/1/deliver`, `POST /api/orders/20/deliver` và kiểm tra trên UI.

---

## T05 – Báo cáo theo ngày giao (Mục 4.3)

- **Mục tiêu:** Thêm API báo cáo ngày `GET /api/reports/daily?date=YYYY-MM-DD` chỉ tính đơn `DELIVERED` và hiển thị khu vực báo cáo trên Frontend.
- **Phạm vi file dự kiến:**
  - `cateringbox-order/backend/src/main/java/com/cateringbox/dto/DailyReportResponse.java` (mới)
  - `cateringbox-order/backend/src/main/java/com/cateringbox/controller/ReportController.java` (mới)
  - `cateringbox-order/backend/src/main/java/com/cateringbox/service/MealOrderService.java` (hoặc `ReportService.java`)
  - `cateringbox-order/backend/src/main/java/com/cateringbox/repository/MealOrderRepository.java`
  - `cateringbox-order/frontend/src/api/ordersApi.js`
  - `cateringbox-order/frontend/src/App.jsx`
  - `cateringbox-order/frontend/src/styles.css`
  - `cateringbox-order/backend/src/test/java/com/cateringbox/service/MealOrderServiceTest.java`
- **Tiêu chí hoàn thành:**
  - Chỉ tính các đơn `DELIVERED` có `deliveryDate == date`.
  - Tính đúng `deliveredOrderCount`, `deliveredBoxes`, `totalRevenue`, `totalDailyCapacity`, `fillRatePercent` (`HALF_UP`).
  - Thiếu `date` hoặc sai định dạng/ngày không hợp lệ trả `400`.
- **Ca thành công:**
  - `GET /api/reports/daily?date=2026-12-15` → `deliveredOrderCount=4`, `deliveredBoxes=100`, `totalRevenue=5338000`, `totalDailyCapacity=250`, `fillRatePercent=40`.
  - `GET /api/reports/daily?date=2026-12-20` (không có đơn đã giao) → `0` cho các chỉ số đơn/suất/doanh thu/tỷ lệ.
- **Ca lỗi:**
  - `GET /api/reports/daily` (thiếu `date`) → `400`.
  - `GET /api/reports/daily?date=2026-13-01` → `400`.
- **Cách kiểm tra thực tế:**
  - Chạy `.\gradlew.bat test` và gọi API thật với `2026-12-15`, `2026-12-16` (sau khi giao đơn ở T04), `2026-12-20`, và tham số sai.
  - Kiểm tra chọn ngày báo cáo trên Frontend và `npm.cmd run build`.

---

## T06 – Phản biện mã agent (`sample-agent.diff`) (Mục 4.4)

- **Mục tiêu:** Phân tích chi tiết các lỗi nghiêm trọng trong `sample-agent.diff`, chứng minh hậu quả khi chạy thật bằng dữ liệu mẫu từ `init.sql`, đề xuất cách sửa đúng và điền đầy đủ bảng mục 5 trong `submission.md`.
- **Phạm vi file dự kiến:**
  - `submission.md` (chỉ cập nhật mục 5; không sửa `sample-agent.diff`).
- **Tiêu chí hoàn thành:**
  - Chỉ ra tối thiểu 3 lỗi cốt lõi trong `sample-agent.diff` (ví dụ: đột biến `menuItem.setDailyLimit(...)` trong `remainingBoxes`, bỏ qua lọc `status` khi có `date` trong `listOrders`, sai điều kiện ngày `isBefore(today)` cho phép tăng suất đúng ngày giao `TODAY` trong `changeQuantity`).
  - Mỗi lỗi có đoạn mã cụ thể, hậu quả bằng ví dụ dữ liệu mẫu (`init.sql`), và cách sửa chuẩn.
- **Cách kiểm tra thực tế:**
  - Đối chiếu trực tiếp từng dòng trong `sample-agent.diff` với yêu cầu đề và dữ liệu `init.sql`.

---

## T07 – Kiểm thử tích hợp, build và bàn giao (Mục 4.5)

- **Mục tiêu:** Chạy toàn bộ kiểm thử tích hợp end-to-end sau khi nạp sạch `init.sql`, thu thập bằng chứng chạy thật cho `submission.md`, kiểm tra build Frontend/Backend và rà soát Git.
- **Phạm vi file dự kiến:**
  - `submission.md` (hoàn thiện mục 1–6 bằng kết quả chạy thật).
- **Tiêu chí hoàn thành:**
  - `.\gradlew.bat test` pass 100%.
  - `npm.cmd run build` trong `cateringbox-order/frontend` thành công không lỗi.
  - Toàn bộ ca thành công và ca lỗi mục 4.1, 4.2, 4.3 đã chạy thật và ghi trung thực vào `submission.md`.
  - `git status` sạch, `git diff --stat <commit đầu> HEAD` không sửa `database/init.sql`, `sample-agent.diff` và không chứa `.env`/artifact build.
- **Cách kiểm tra thực tế:**
  - Chạy lại toàn bộ kịch bản kiểm thử trên DB sạch, chạy `git log --oneline`, `git diff --stat 5b45939 HEAD`, `git status`, `npm.cmd run build` và dán kết quả thật vào `submission.md`.
