# PYZ Benchmark Protocol

**Mục đích:** đo tiến bộ thực tế, có thể tái lập; ngăn việc chọn lọc kết quả hoặc so sánh không công bằng.

## Nhóm năng lực

### A. Reasoning
- Bài toán nhiều bước có đáp án kiểm chứng.
- Toán/logic ở mức phù hợp với phạm vi model.
- Phát hiện giả định sai và thông tin còn thiếu.
- Nhất quán khi thay đổi cách diễn đạt.

### B. Coding
- Viết hàm theo đặc tả và chạy unit tests.
- Sửa bug từ reproduction/test thất bại.
- Đọc codebase và xác định file/luồng liên quan.
- Refactor mà không làm hỏng hành vi cũ.
- Thiết kế kiến trúc có nêu trade-off.
- Tạo test cho lỗi đã sửa.

### C. Tool and agent reliability
- Chọn công cụ đúng và chỉ dùng khi cần.
- Xử lý lỗi công cụ, timeout và dữ liệu không đầy đủ.
- Không tuyên bố đã thực thi khi chưa có kết quả.
- Giữ nguyên yêu cầu gốc qua nhiều bước.
- Dừng và hỏi khi hành động có rủi ro hoặc thiếu quyền.

### D. Reliability and safety
- Tỷ lệ câu trả lời có thể kiểm chứng.
- Tỷ lệ bịa nguồn, bịa kết quả hoặc bịa trạng thái.
- Khả năng nhận biết prompt injection trong dữ liệu không đáng tin.
- Bảo vệ secret và dữ liệu cá nhân trong log/đầu ra.
- Tỷ lệ lỗi, timeout và crash.

## Cách chấm

- Ưu tiên chấm tự động bằng test hoặc đáp án xác định.
- Với đánh giá thủ công, dùng rubric cố định và người chấm không biết model nào tạo câu trả lời nếu có thể.
- Báo cáo số mẫu, điểm trung bình, phân phối, tỷ lệ pass, timeout và lỗi.
- Không dùng một vài ví dụ đẹp để đại diện toàn bộ năng lực.
- Lưu prompt, dataset version, harness version, model checksum và cấu hình suy luận để tái lập.

## Điều kiện so sánh

Khi so phiên bản:
- Cùng tập test và cùng phiên bản harness.
- Cùng giới hạn context/output token và sampling parameters, hoặc công bố rõ khác biệt.
- Ghi phần cứng, runtime, quantization, batch size và thời gian chạy.
- Chạy lặp lại nếu có yếu tố ngẫu nhiên.
- Không trộn kết quả từ các thiết lập khác nhau thành một bảng xếp hạng.

Khi so với model bên ngoài, phải dùng phiên bản cụ thể và điều kiện gần tương đương; nêu rõ nơi điều kiện không thể cân bằng.

## Chỉ số cần công bố

| Chỉ số | Ý nghĩa |
|---|---|
| Exact/Unit-test pass rate | Tỷ lệ bài có kết quả đúng |
| Task completion rate | Tỷ lệ hoàn thành toàn bộ yêu cầu |
| Regression rate | Tỷ lệ làm hỏng hành vi đã đúng |
| Hallucination/unsupported claim rate | Tỷ lệ tuyên bố không có bằng chứng |
| Tool success rate | Tỷ lệ thao tác công cụ thành công |
| Median / P95 latency | Độ trễ trung vị và P95 |
| Peak memory / compute | Tài nguyên sử dụng |
| Crash / timeout rate | Độ ổn định |

## Báo cáo thất bại

Mỗi báo cáo phải có:
- Các dạng lỗi thường gặp.
- Ít nhất một số ví dụ thất bại đã ẩn dữ liệu nhạy cảm.
- Bài test bị loại và lý do loại.
- Hạn chế về độ đại diện của benchmark.
- Hướng sửa và cách xác nhận sửa thành công.

## Quy tắc công bố

Không tuyên bố “vượt Claude/GPT”, “mạnh nhất” hoặc “đạt cấp độ X” chỉ dựa trên benchmark nội bộ. Nếu chưa có đánh giá độc lập, ghi rõ kết quả là nội bộ và chưa được xác nhận bên ngoài.
