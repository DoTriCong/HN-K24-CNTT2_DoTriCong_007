# LỊCH SỬ PHẢN HỒI VÀ YÊU CẦU (PROMPT HISTORY)

Tài liệu này ghi lại chi tiết các bước yêu cầu (Prompts) và phản hồi từ AI trong suốt quá trình xây dựng tính năng "Kiểm soát hạn mức và Cảnh báo" của dự án Core Banking.

---

## Bước 1: Phân tích & Đặc tả yêu cầu hạn mức chuyển khoản

### **Yêu cầu (Prompt 1)**
> "Chào bạn, tôi đang làm một dự án Core Banking phát triển trên nền tảng Java Spring Boot và MySQL. Tôi cần bổ sung tính năng 'Kiểm soát hạn mức và Cảnh báo' cho luồng chuyển khoản. Yêu cầu chi tiết như sau:
> 
> 1. Mỗi tài khoản ngân hàng (`BankAccount`) cần có thêm trường hạn mức chuyển tiền hàng ngày (`dailyLimit`) với giá trị mặc định là 50.000.000 VNĐ.
> 2. Hãy thiết kế cấu trúc thực thể `TransactionHistory` lưu trữ thông tin lịch sử giao dịch chuyển khoản để có thể tính tổng số tiền một tài khoản đã chuyển đi trong ngày hôm nay. Thiết kế này cần tối ưu hóa hiệu suất truy vấn trong cơ sở dữ liệu.
> 3. Hãy phân tích và viết mã giả (pseudocode) mô tả thuật toán truy vấn và cộng dồn số tiền giao dịch trong ngày hiện tại. Hãy xuất tài liệu này thành file `SRS.md`."

### **Phản hồi từ hệ thống**
*   Phân tích cấu trúc thực thể `BankAccount` và tạo cấu trúc lưu trữ `TransactionHistory` với **chỉ mục kết hợp (Composite Index)** trên `(source_account_id, created_at)` để tối ưu hóa truy vấn tính tổng tiền.
*   Viết mã giả thuật toán kiểm soát hạn mức giao dịch dựa trên khoảng thời gian từ `00:00:00` đến `23:59:59` của ngày hiện tại và lưu vào file [SRS.md](file:///E:/CoreBanking-main/SRS.md).

---

## Bước 2: Thiết kế cơ sở dữ liệu và viết mã lớp Repository

### **Yêu cầu (Prompt 2)**
> "Hãy lập trình phần thực thể (Entities) và tầng lưu trữ (Repositories) cho tính năng hạn mức:
> 
> 1. Cập nhật `BankAccount` để bổ sung trường `dailyLimit` sử dụng kiểu dữ liệu `BigDecimal` tránh sai số thập phân.
> 2. Tạo mới thực thể `TransactionHistory` liên kết nhiều-một (ManyToOne) với `BankAccount` (cho cả tài khoản nguồn và đích), lưu trữ số tiền (`amount`), mô tả (`description`), và thời gian tạo (`createdAt`).
> 3. Cập nhật `BankAccountRepository` để tìm kiếm tài khoản theo số tài khoản (`accountNumber`).
> 4. Tạo mới `TransactionHistoryRepository` chứa truy vấn JPQL tính tổng số tiền giao dịch trong ngày hôm nay của một tài khoản nguồn sử dụng hàm `SUM()` và `COALESCE()` để trả về `0` nếu chưa có giao dịch nào."

### **Phản hồi từ hệ thống**
*   Cập nhật [BankAccount.java](file:///E:/CoreBanking-main/src/main/java/com/banking/models/entities/BankAccount.java) với trường `dailyLimit` có giá trị mặc định là `50000000.0000`.
*   Tạo thực thể [TransactionHistory.java](file:///E:/CoreBanking-main/src/main/java/com/banking/models/entities/TransactionHistory.java) kèm annotation `@Index`.
*   Cấu hình các truy vấn dữ liệu cần thiết trong [BankAccountRepository.java](file:///E:/CoreBanking-main/src/main/java/com/banking/models/repositories/BankAccountRepository.java) và [TransactionHistoryRepository.java](file:///E:/CoreBanking-main/src/main/java/com/banking/models/repositories/TransactionHistoryRepository.java).

---

## Bước 3: Lập trình Nghiệp vụ (Service) và Xây dựng API Endpoints

### **Yêu cầu (Prompt 3)**
> "Hãy lập trình lớp nghiệp vụ (Service) và API điều khiển (Controller):
> 
> 1. Tạo các DTO kiểm tra dữ liệu đầu vào: `TransferRequest` (gồm số tài khoản nguồn, số tài khoản đích, số tiền chuyển, mô tả) và `UpdateLimitRequest` (gồm hạn mức mới).
> 2. Viết dịch vụ `TransactionService` thực hiện nghiệp vụ chuyển khoản:
>     - Xác thực tài khoản nguồn thuộc sở hữu của khách hàng đang đăng nhập.
>     - Đảm bảo cả tài khoản nguồn và đích đều đang hoạt động (`ACTIVE`).
>     - Kiểm tra số dư tài khoản nguồn có đủ tiền để thực hiện giao dịch hay không.
>     - Tính tổng tiền đã chuyển trong ngày hôm nay, cộng với số tiền giao dịch mới. Nếu vượt quá hạn mức `dailyLimit`, ném lỗi vượt hạn mức.
>     - Trừ tiền tài khoản nguồn, cộng tiền tài khoản đích và ghi lịch sử giao dịch.
> 3. Cung cấp API cập nhật hạn mức ngày (`updateDailyLimit`) cho tài khoản ngân hàng của chính khách hàng đăng nhập.
> 4. Đăng ký các endpoints trong `BankAccountController`:
>     - `POST /api/v1/bankAccounts/transfer`: Thực hiện chuyển khoản.
>     - `PUT /api/v1/bankAccounts/{accountNumber}/limit`: Cập nhật hạn mức giao dịch ngày."

### **Phản hồi từ hệ thống**
*   Xây dựng các lớp DTO [TransferRequest.java](file:///E:/CoreBanking-main/src/main/java/com/banking/models/dto/TransferRequest.java) và [UpdateLimitRequest.java](file:///E:/CoreBanking-main/src/main/java/com/banking/models/dto/UpdateLimitRequest.java).
*   Lập trình logic nghiệp vụ kiểm soát hạn mức chặt chẽ trong [TransactionService.java](file:///E:/CoreBanking-main/src/main/java/com/banking/models/services/TransactionService.java).
*   Đăng ký các endpoint REST trong [BankAccountController.java](file:///E:/CoreBanking-main/src/main/java/com/banking/controllers/BankAccountController.java).

---

## Bước 4: Xử lý Ngoại lệ và Trả về mã lỗi HTTP tiêu chuẩn

### **Yêu cầu (Prompt 4)**
> "Khi khách hàng chuyển tiền vượt hạn mức, tôi muốn hệ thống trả về mã lỗi HTTP là 429 (Too Many Requests) cùng với thông báo chính xác: 'Quý khách đã vượt hạn mức giao dịch trong ngày'. Hãy đảm bảo thông báo này được xử lý thông qua cơ chế xử lý ngoại lệ toàn cục (`GlobalExceptionHandler`) và định dạng dữ liệu trả về theo mẫu `ApiResponse` chung của hệ thống."

### **Phản hồi từ hệ thống**
*   Lớp `BusinessException` được ném ra từ Service với mã code `429` và thông điệp lỗi tương ứng.
*   [GlobalExceptionHandler.java](file:///E:/CoreBanking-main/src/main/java/com/banking/advice/GlobalExceptionHandler.java) tự động bắt `BusinessException`, trả về HTTP Status `429` và body JSON bọc qua `ApiResponse.error(429, "Quý khách đã vượt hạn mức giao dịch trong ngày")`.

---

## Bước 5: Viết các Test Cases và kiểm thử hệ thống

### **Yêu cầu (Prompt 5)**
> "Hãy viết các JUnit test cases trong `CoreBankingApplicationTests.java` để kiểm thử toàn diện các luồng nghiệp vụ sau:
> 
> 1. Giao dịch chuyển tiền thành công khi số tiền nằm trong hạn mức ngày.
> 2. Giao dịch chuyển tiền thất bại (trả về lỗi HTTP 429 và thông báo vượt hạn mức) khi một giao dịch đơn lẻ vượt quá hạn mức ngày.
> 3. Giao dịch chuyển tiền thất bại khi tổng các giao dịch cộng dồn trong ngày hôm nay vượt quá hạn mức.
> 4. Khách hàng tự cập nhật tăng hạn mức thành công, sau đó thực hiện giao dịch lớn vượt hạn mức cũ nhưng nằm trong hạn mức mới thành công.
> 
> Đồng thời, hãy kiểm tra kết nối cơ sở dữ liệu và cấu hình lại mật khẩu kết nối MySQL trong `application.properties` nếu mật khẩu mặc định bị sai trên môi trường kiểm thử."

### **Phản hồi từ hệ thống**
*   Sửa lỗi cấu hình kết nối cơ sở dữ liệu thành công trong [application.properties](file:///E:/CoreBanking-main/src/main/resources/application.properties) (`spring.datasource.password=123456`).
*   Viết 5 kịch bản kiểm thử tích hợp đầy đủ trong [CoreBankingApplicationTests.java](file:///E:/CoreBanking-main/src/test/java/com/banking/CoreBankingApplicationTests.java).
*   Chạy lệnh `./gradlew test` kiểm thử toàn bộ dự án, kết quả biên dịch thành công và tất cả các test cases đều đạt (Pass).
