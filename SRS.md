# SRS - Tính năng "Kiểm soát Hạn mức & Cảnh báo Chuyển khoản"
### Dự án: CoreBanking (Java Spring Boot) — Đề 07

---

## 1. Tổng quan (Overview)

### 1.1. Bối cảnh
Gần đây tình trạng lừa đảo chuyển tiền trực tuyến gia tăng. Giám đốc Quản trị Rủi ro
yêu cầu bổ sung tính năng **kiểm soát hạn mức chuyển tiền trong ngày (Daily Limit)** cho
luồng chuyển khoản (Core API) của hệ thống Core Banking, nhằm:
- Giới hạn tổng số tiền một tài khoản có thể chuyển đi trong 1 ngày.
- Tự động cảnh báo/chặn giao dịch khi vượt hạn mức.
- Cho phép khách hàng tự điều chỉnh hạn mức của mình (tăng khi cần chuyển nhiều hơn,
  giảm để tự bảo vệ tài khoản).

### 1.2. Phạm vi (Scope)
Bao gồm:
- Thiết kế dữ liệu lưu trữ lịch sử giao dịch phục vụ truy vấn tổng tiền theo ngày.
- API chuyển khoản (Core API) có kiểm tra hạn mức trước khi thực hiện.
- API cập nhật hạn mức ngày của tài khoản.
- API tra cứu số tiền đã dùng trong ngày.
- Xử lý ngoại lệ trả về đúng mã lỗi nghiệp vụ.

Không bao gồm (out of scope): tính năng thông báo qua email/SMS khi vượt hạn mức,
xác thực OTP cho giao dịch lớn, hạn mức theo từng loại giao dịch (rút tiền ATM, thanh
toán thẻ...) — có thể mở rộng ở phần sau.

### 1.3. Đối tượng sử dụng (Actors)
| Actor | Mô tả |
|---|---|
| Khách hàng (Customer) | Gọi API chuyển khoản, xem/điều chỉnh hạn mức tài khoản của mình |
| Hệ thống Core Banking | Tự động tính toán, kiểm tra và ghi nhận giao dịch |
| Admin/Vận hành (ngoài phạm vi đề bài, có thể mở rộng) | Theo dõi, báo cáo giao dịch bất thường |

---

## 2. Yêu cầu nghiệp vụ (Business Requirements)

1. **BR-01**: Mỗi tài khoản ngân hàng (`BankAccount`) có một hạn mức chuyển tiền trong
   ngày — `dailyLimit` (mặc định **50.000.000 VNĐ** nếu không cấu hình riêng).
2. **BR-02**: Mỗi khi khách hàng gọi API thực hiện lệnh chuyển khoản, hệ thống **bắt buộc**
   phải:
   a. Tính tổng số tiền tài khoản nguồn **đã chuyển thành công** trong ngày hôm nay
      (theo giờ hệ thống, 00:00:00 → 23:59:59.999).
   b. Cộng thêm số tiền của giao dịch mới vào tổng đó.
   c. Nếu tổng sau khi cộng **vượt quá** `dailyLimit` → **chặn giao dịch lại ngay lập tức**,
      không trừ tiền, không ghi log giao dịch, trả lỗi rõ ràng cho khách hàng.
   d. Nếu **không vượt** → cho phép giao dịch tiếp tục (trừ tiền, cộng tiền, ghi log).
3. **BR-03**: Hệ thống phải cung cấp API cho phép khách hàng **tự cập nhật tăng/giảm**
   hạn mức ngày của tài khoản mình (không cần phê duyệt từ nhân viên ngân hàng ở phạm vi
   đề bài này).
4. **BR-04**: Khi giao dịch bị chặn do vượt hạn mức, hệ thống phải trả về:
   - HTTP Status Code: `429 Too Many Requests`
   - Nội dung thông báo: `"Quý khách đã vượt hạn mức giao dịch trong ngày"`
5. **BR-05**: Thuật toán tính tổng tiền theo ngày phải được tối ưu — tính toán ở tầng
   cơ sở dữ liệu (aggregate query), không tải toàn bộ lịch sử giao dịch về tầng ứng dụng
   rồi cộng dồn thủ công.

## 3. Yêu cầu phi chức năng (Non-functional Requirements)

| Mã | Yêu cầu |
|---|---|
| NFR-01 | Việc tính tổng giao dịch trong ngày phải chạy với độ trễ thấp, tận dụng index DB |
| NFR-02 | Giao dịch chuyển khoản phải đảm bảo tính toàn vẹn (atomic) — dùng `@Transactional`, nếu 1 bước lỗi thì rollback toàn bộ |
| NFR-03 | Số tiền phải dùng kiểu `BigDecimal` để tránh sai số làm tròn |
| NFR-04 | API phải yêu cầu xác thực (JWT) — không cho phép gọi ẩn danh |
| NFR-05 | Thông báo lỗi phải rõ ràng, đúng ngôn ngữ (tiếng Việt) để hiển thị trực tiếp cho khách hàng |

---

## 4. Thiết kế dữ liệu (Data Model)

### 4.1. `BankAccount` (bổ sung field mới)

| Field | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | Long | PK, auto increment | |
| accountNumber | String | unique, not null | Số tài khoản |
| balance | BigDecimal(19,4) | not null | Số dư hiện tại |
| currency | String | not null | Mặc định "VND" |
| accountType | Enum | not null | CHECKING / SAVINGS / CREDIT |
| status | Enum | not null | ACTIVE / LOCKED / CLOSED |
| **dailyLimit** | **BigDecimal(19,4)** | **not null** | **Hạn mức chuyển tiền tối đa/ngày, mặc định 50.000.000** |
| createdAt | LocalDateTime | not null | Tự sinh khi tạo bản ghi |
| customer | Customer (FK) | not null | Chủ tài khoản |

### 4.2. `TransactionHistory` (entity mới)

| Field | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| id | Long | PK, auto increment | |
| fromAccount | BankAccount (FK, lazy) | not null | Tài khoản chuyển (trừ tiền) |
| toAccount | BankAccount (FK, lazy) | not null | Tài khoản nhận (cộng tiền) |
| amount | BigDecimal(19,4) | not null | Số tiền giao dịch |
| description | String(255) | nullable | Nội dung/diễn giải chuyển khoản |
| status | Enum (`SUCCESS`, `FAILED`) | not null | Trạng thái giao dịch |
| transactionTime | LocalDateTime | not null | Thời điểm ghi nhận giao dịch |

**Index**: `idx_from_account_time (from_account_id, transaction_time)` — tối ưu cho
truy vấn `SUM(amount) WHERE from_account_id = ? AND transaction_time BETWEEN ? AND ?`.

**Lý do thiết kế 1 bảng lưu cả 2 chiều (from/to) thay vì 2 bảng riêng:**
- Truy vấn "tổng tiền đã chuyển đi trong ngày" của 1 tài khoản chỉ cần 1 câu query
  duy nhất trên 1 bảng (`WHERE from_account_id = :id`), không phải `UNION`/`JOIN` phức tạp.
- Vẫn giữ được khả năng tra cứu chiều nhận tiền (`to_account_id`) khi cần đối soát,
  làm báo cáo, hoặc mở rộng tính năng "hạn mức nhận tiền" sau này.
- Đảm bảo tính nhất quán: 1 giao dịch chuyển khoản = 1 bản ghi duy nhất, tránh trùng lặp
  dữ liệu giữa 2 bảng.

### 4.3. `TransactionStatus` (enum mới)
```
SUCCESS, FAILED
```
(`FAILED` dự phòng cho việc mở rộng ghi log các giao dịch thất bại do lỗi hệ thống,
hiện tại giao dịch vượt hạn mức bị chặn hoàn toàn nên KHÔNG tạo bản ghi log, theo đúng
yêu cầu đề bài "trước khi lưu log giao dịch và trừ tiền, phải tính sum() ... nếu vượt,
ném ra exception".)

---

## 5. Thuật toán (Pseudo-code)

### 5.1. Tính tổng tiền đã chuyển trong ngày

```
FUNCTION getTotalTransferredToday(accountId):
    startOfDay = today at 00:00:00.000          // ví dụ: 2026-07-07 00:00:00
    startOfNextDay = startOfDay + 1 day         // 2026-07-08 00:00:00 (exclusive upper bound)

    total = SELECT COALESCE(SUM(amount), 0)
            FROM transaction_histories
            WHERE from_account_id = accountId
              AND status = 'SUCCESS'
              AND transaction_time >= startOfDay
              AND transaction_time <  startOfNextDay

    RETURN total
```

*Ghi chú tối ưu:*
- Dùng `>=` và `<` (nửa khoảng, half-open interval) thay vì `BETWEEN` để tránh sai lệch
  ở mốc `23:59:59.999999` khi cột có độ chính xác cao hơn giây.
- `COALESCE(SUM(...), 0)` đảm bảo trả về `0` thay vì `NULL` khi tài khoản chưa có giao
  dịch nào trong ngày → không cần xử lý null ở tầng service.
- Query chạy hoàn toàn ở tầng DB (aggregate function), kết hợp index
  `(from_account_id, transaction_time)` giúp DB chỉ quét đúng dải bản ghi cần thiết,
  không phải load toàn bộ lịch sử về ứng dụng.

### 5.2. Luồng xử lý chuyển khoản (Core API)

```
FUNCTION transfer(fromAccNo, toAccNo, amount, description):
    IF fromAccNo == toAccNo:
        THROW 400 "Tài khoản nguồn và đích không được trùng nhau"

    fromAccount = findAccountByNumber(fromAccNo)     // không có -> 404
    toAccount   = findAccountByNumber(toAccNo)       // không có -> 404

    IF fromAccount.status != ACTIVE OR toAccount.status != ACTIVE:
        THROW 403 "Tài khoản không ở trạng thái hoạt động"

    IF fromAccount.balance < amount:
        THROW 400 "Số dư tài khoản không đủ để thực hiện giao dịch"

    // ======= BƯỚC BẮT BUỘC: tính tổng & kiểm tra hạn mức TRƯỚC khi trừ tiền/lưu log =======
    totalToday = getTotalTransferredToday(fromAccount.id)
    totalAfter = totalToday + amount

    IF totalAfter > fromAccount.dailyLimit:
        THROW 429 "Quý khách đã vượt hạn mức giao dịch trong ngày"
    // ======================================================================================

    // Chỉ thực hiện các bước dưới đây nếu KHÔNG vượt hạn mức
    fromAccount.balance -= amount
    toAccount.balance   += amount
    SAVE fromAccount
    SAVE toAccount

    transactionLog = NEW TransactionHistory(
        fromAccount, toAccount, amount, description,
        status = SUCCESS, transactionTime = now()
    )
    SAVE transactionLog

    RETURN TransferResponse(
        transactionId = transactionLog.id,
        remainingDailyLimit = fromAccount.dailyLimit - totalAfter,
        balanceAfter = fromAccount.balance,
        ...
    )
```

Toàn bộ hàm chạy trong 1 transaction (`@Transactional`) — nếu bất kỳ bước nào (trừ
tiền, cộng tiền, lưu log) thất bại giữa chừng, toàn bộ thay đổi sẽ được rollback,
đảm bảo không xảy ra tình trạng trừ tiền nhưng không ghi log hoặc ngược lại.

### 5.3. Cập nhật hạn mức ngày

```
FUNCTION updateDailyLimit(accountNumber, newLimit):
    IF newLimit <= 0:
        THROW 400 "Hạn mức phải lớn hơn 0"

    account = findAccountByNumber(accountNumber)   // không có -> 404
    account.dailyLimit = newLimit
    SAVE account
    RETURN account
```

---

## 6. Thiết kế API

| Method | Endpoint | Mô tả | Auth |
|---|---|---|---|
| POST | `/api/v1/transactions/transfer` | Thực hiện giao dịch chuyển khoản (kiểm tra hạn mức) | JWT |
| GET  | `/api/v1/transactions/daily-usage/{accountNumber}` | Xem tổng tiền đã chuyển trong ngày hôm nay | JWT |
| PATCH | `/api/v1/bankAccounts/{accountNumber}/daily-limit` | Khách hàng tự cập nhật hạn mức ngày | JWT |
| GET  | `/api/v1/bankAccounts` | Danh sách tài khoản | JWT |

### 6.1. POST `/api/v1/transactions/transfer`

**Request:**
```json
{
  "fromAccountNumber": "0011000123456",
  "toAccountNumber": "0011000987654",
  "amount": 20000000,
  "description": "Chuyen tien mua hang"
}
```

**Response — thành công (201 Created):**
```json
{
  "data": {
    "transactionId": 15,
    "fromAccountNumber": "0011000123456",
    "toAccountNumber": "0011000987654",
    "amount": 20000000,
    "remainingDailyLimit": 30000000,
    "fromAccountBalanceAfter": 80000000,
    "transactionTime": "2026-07-07T10:15:30"
  },
  "message": "Chuyển khoản thành công",
  "code": 200
}
```

**Response — vượt hạn mức (429 Too Many Requests):**
```json
{
  "data": null,
  "message": "Quý khách đã vượt hạn mức giao dịch trong ngày",
  "code": 429
}
```

**Response — số dư không đủ (400 Bad Request):**
```json
{
  "data": null,
  "message": "Số dư tài khoản không đủ để thực hiện giao dịch",
  "code": 400
}
```

**Response — tài khoản không tồn tại (404 Not Found):**
```json
{
  "data": null,
  "message": "Không tìm thấy tài khoản nguồn: 0011000000000",
  "code": 404
}
```

### 6.2. PATCH `/api/v1/bankAccounts/{accountNumber}/daily-limit`

**Request:**
```json
{ "dailyLimit": 100000000 }
```

**Response (200 OK):**
```json
{
  "data": {
    "id": 1,
    "accountNumber": "0011000123456",
    "balance": 80000000,
    "dailyLimit": 100000000,
    "status": "ACTIVE",
    "...": "..."
  },
  "message": "Cập nhật hạn mức chuyển tiền trong ngày thành công",
  "code": 200
}
```

### 6.3. GET `/api/v1/transactions/daily-usage/{accountNumber}`

**Response (200 OK):**
```json
{
  "data": 20000000,
  "message": "Fetched today's transferred amount",
  "code": 200
}
```

---

## 7. Xử lý ngoại lệ (Exception Handling)

| Exception | HTTP Code | Khi nào xảy ra |
|---|---|---|
| `DailyLimitExceededException` | 429 | Tổng tiền chuyển trong ngày (bao gồm giao dịch hiện tại) vượt `dailyLimit` |
| `BusinessException(404, ...)` | 404 | Không tìm thấy tài khoản nguồn/đích |
| `BusinessException(403, ...)` | 403 | Tài khoản nguồn/đích không ở trạng thái `ACTIVE` |
| `BusinessException(400, ...)` | 400 | Số dư không đủ / tài khoản nguồn = đích / dữ liệu không hợp lệ |
| `MethodArgumentNotValidException` | 400 | Lỗi validate DTO (`@NotBlank`, `@DecimalMin`...) |
| `AuthenticationException` | 401 | Chưa đăng nhập / token không hợp lệ |
| `Exception` (fallback) | 500 | Lỗi hệ thống không lường trước |

`DailyLimitExceededException` kế thừa `BusinessException` (code cố định = 429, message
mặc định = "Quý khách đã vượt hạn mức giao dịch trong ngày"), có handler riêng trong
`GlobalExceptionHandler` để đảm bảo luôn trả đúng HTTP 429 theo yêu cầu đề bài.

---

## 8. Kịch bản kiểm thử (Test Scenarios)

| # | Kịch bản | Kết quả mong đợi |
|---|---|---|
| TC-01 | Chuyển khoản với số tiền hợp lệ, chưa dùng hết hạn mức | 201, trừ/cộng tiền đúng, có log giao dịch |
| TC-02 | Tổng đã chuyển hôm nay + giao dịch mới > dailyLimit | 429, KHÔNG trừ tiền, KHÔNG tạo log |
| TC-03 | Tổng đã chuyển hôm nay + giao dịch mới = đúng bằng dailyLimit | 201 (chỉ chặn khi VƯỢT QUÁ, bằng thì vẫn cho phép) |
| TC-04 | Tài khoản nguồn không đủ số dư | 400, KHÔNG trừ tiền |
| TC-05 | Tài khoản nguồn hoặc đích không tồn tại | 404 |
| TC-06 | Tài khoản nguồn bị khóa (LOCKED) | 403 |
| TC-07 | fromAccountNumber == toAccountNumber | 400 |
| TC-08 | Cập nhật dailyLimit thành công | 200, tài khoản có hạn mức mới |
| TC-09 | Cập nhật dailyLimit <= 0 | 400 |
| TC-10 | Giao dịch được thực hiện vào ngày hôm sau | Tổng ngày mới tính lại từ 0 (không cộng dồn của ngày trước) |
| TC-11 | Gọi API transfer khi chưa đăng nhập (không có JWT) | 401 |

---

## 9. Hướng mở rộng trong tương lai

- Gửi email/SMS cảnh báo khi khách hàng dùng gần hết hạn mức (ví dụ đạt 80%).
- Phân loại hạn mức theo kênh giao dịch (Internet Banking, ATM, Mobile App...).
- Cho phép admin phê duyệt khi khách hàng yêu cầu tăng hạn mức vượt một ngưỡng nhất định.
- Thống kê/báo cáo giao dịch bất thường (nhiều giao dịch nhỏ liên tiếp để né hạn mức).
