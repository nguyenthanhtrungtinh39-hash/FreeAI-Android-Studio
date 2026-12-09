# PYZ Development Charter

**Phiên bản tài liệu:** 1.0  
**Phạm vi:** mọi thành phần mang tên PYZ — model, dữ liệu, huấn luyện, đánh giá, inference server, Android client, agent và quy trình phát hành.

## Sứ mệnh

Phát triển một hệ thống AI do dự án PYZ kiểm soát, tập trung vào suy luận và kỹ thuật phần mềm; chứng minh tiến bộ bằng kết quả có thể tái lập, thay vì tuyên bố quảng bá.

## Năm nguyên tắc không được phá vỡ

### 1. Intelligence First
- Ưu tiên chất lượng suy luận, độ đúng, khả năng chia nhỏ bài toán, nhận biết thiếu dữ kiện và tự kiểm tra.
- Đánh giá câu trả lời theo kết quả thực thi/kiểm chứng, không chỉ theo độ dài hoặc vẻ tự tin.
- Khi không biết, model phải nói rõ mức không chắc chắn và yêu cầu thông tin cần thiết.

### 2. Coding Excellence
- Hiểu cấu trúc dự án trước khi sửa.
- Ưu tiên patch nhỏ, có phạm vi, có test và có thể rollback.
- Đánh giá cả khả năng đọc code, debug, thiết kế, kiểm thử, bảo trì và giải thích quyết định.
- Không được tuyên bố đã build/chạy thành công nếu chỉ mới tạo mã nguồn.

### 3. Independent Model
- Phân biệt rõ: ứng dụng PYZ, agent PYZ, model nền được tích hợp, model được tinh chỉnh và model có trọng số tự huấn luyện.
- Ghi nhận nguồn gốc dữ liệu, code, tokenizer, kiến trúc và checkpoint.
- Không đổi tên model bên ngoài rồi quảng bá là trọng số PYZ tự tạo.
- Mục tiêu dài hạn là năng lực mô hình và trọng số do dự án phát triển, với hồ sơ provenance rõ ràng.

### 4. Continuous Evolution
- Mỗi phiên bản có mục tiêu định lượng trước khi làm.
- Dùng cùng benchmark, prompt, giới hạn token và phần cứng khi so sánh.
- Theo dõi cả cải thiện lẫn hồi quy; không chọn lọc chỉ số có lợi.
- Mọi nâng cấp cần ghi changelog, kết quả test, known issues và rollback plan.

### 5. Trust & Reliability
- Minh bạch về giới hạn, lỗi, nguồn dữ liệu và chi phí hạ tầng.
- Bảo vệ dữ liệu người dùng; không gửi prompt tới dịch vụ AI ngoài dự án nếu chưa được thông báo và cho phép rõ ràng.
- Không lưu secret trong mã nguồn, log hoặc báo cáo.
- Kiểm thử bảo mật, quyền truy cập và hành vi an toàn trước phát hành.

## Quy tắc tuyên bố năng lực

Mọi tuyên bố như “mạnh hơn”, “ngang bằng”, “nhanh hơn”, “tốt nhất” phải đi kèm:
1. Đối tượng so sánh và phiên bản cụ thể.
2. Bộ benchmark và phương pháp chấm.
3. Điều kiện phần cứng, tham số suy luận.
4. Kết quả thô, số mẫu, tỷ lệ lỗi và ví dụ thất bại.
5. Ngày chạy và cách tái lập.

Nếu thiếu bằng chứng, chỉ được mô tả đó là mục tiêu hoặc giả thuyết.

## Các cổng chất lượng trước phát hành

- **Gate A — Source:** provenance, giấy phép, dữ liệu và thay đổi được ghi lại.
- **Gate B — Function:** unit/integration tests đạt; không có lỗi blocker đã biết.
- **Gate C — Evaluation:** benchmark chạy cùng điều kiện; báo cáo có cả điểm mạnh và yếu.
- **Gate D — Safety & Privacy:** kiểm tra quyền, dữ liệu nhạy cảm, prompt injection và log.
- **Gate E — Release:** build tái lập, checksum, changelog, model card, rollback.

Không đạt gate nào thì không quảng bá bản phát hành là ổn định.
