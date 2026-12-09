# PYZ Technical Roadmap

Lộ trình này phân biệt rõ sản phẩm hiện tại với mục tiêu model độc lập. Các giai đoạn có thể chồng lấn, nhưng không được bỏ qua cổng kiểm chứng.

## Baseline — PyzAgent 0.8 (hiện trạng)

- Android app chạy model GGUF do người dùng cung cấp.
- Agent là các vai trò prompt chạy trên cùng provider.
- Evolution Lab tạo báo cáo, chưa tự triển khai thay đổi.
- Chưa có trọng số foundation model do PYZ tự huấn luyện.
- Chưa có model server PYZ độc lập và benchmark công khai.

Baseline này là mốc đối chiếu, không phải tuyên bố về năng lực model PYZ.

## Phase 1 — Engineering foundation

**Mục tiêu:** biến repo thành dự án có thể kiểm thử, đo lường và phát hành có kỷ luật.

Công việc:
- Chuẩn hóa cấu trúc tài liệu, kiến trúc và sơ đồ luồng dữ liệu.
- Tạo test cho parser/import ZIP, workspace, lưu lịch sử, agent pipeline và model-provider contract.
- Tạo bộ tác vụ coding nội bộ có đáp án kiểm chứng và tiêu chí chấm.
- Ghi lại thời gian phản hồi, bộ nhớ, lỗi, tỷ lệ hoàn thành và điều kiện thiết bị.
- Sửa README và UI để không mô tả sai model hiện tại.

**Exit criteria:** CI chạy test và build; benchmark baseline có thể chạy lại; mọi giới hạn chính được ghi công khai.

## Phase 2 — Server-first PYZ runtime

**Mục tiêu:** chuyển điện thoại thành client/workspace; inference chạy trên máy chủ do dự án kiểm soát.

Công việc:
- Định nghĩa API versioned cho chat, streaming, health, model metadata và job trạng thái.
- Thiết kế xác thực người dùng, TLS, rate limit, quota, timeout và hủy tác vụ.
- Thiết kế chính sách retention; mặc định không lưu prompt lâu hơn cần thiết.
- Thêm provider abstraction để Android có thể chọn server PYZ hoặc chế độ thử nghiệm khác.
- Triển khai staging server, logging không chứa nội dung nhạy cảm, metrics và quy trình rollback.
- Chỉ kết nối model đã được xác định nguồn gốc và license.

**Exit criteria:** app kết nối staging ổn định; kiểm thử quyền truy cập và riêng tư đạt; không có secret nhúng trong APK; có tài liệu vận hành.

**Ràng buộc thực tế:** inference server cần GPU/CPU và ngân sách vận hành. Không dùng API key của nhà cung cấp AI không có nghĩa là hạ tầng tự vận hành miễn phí.

## Phase 3 — Model adaptation and specialization

**Mục tiêu:** tạo năng lực PYZ chuyên biệt có thể đo được, trước khi tuyên bố model nền độc lập.

Công việc:
- Chọn baseline open-weight phù hợp và kiểm tra giấy phép.
- Xây dữ liệu huấn luyện/tinh chỉnh có nguồn gốc, quyền sử dụng và bộ lọc chất lượng.
- Tạo pipeline fine-tuning/continued pretraining có versioning.
- Tạo tập đánh giá riêng cho code reasoning, debugging, repository understanding và tool use.
- So sánh baseline với checkpoint sau huấn luyện; kiểm tra contamination và regression.

**Exit criteria:** checkpoint, tokenizer/config, data card, model card và báo cáo benchmark được lưu version; kết quả cải thiện lặp lại được.

Lưu ý: fine-tuning một model nền có sẵn chưa đồng nghĩa tự xây foundation model từ đầu. Phải mô tả chính xác cấp độ đóng góp.

## Phase 4 — Independent model research

**Mục tiêu:** từng bước làm chủ kiến trúc, dữ liệu, huấn luyện và trọng số.

Công việc nghiên cứu:
- Xác định thiết kế tokenizer, architecture, objective và scaling hypothesis.
- Xây data pipeline, deduplication, filtering, licensing/provenance.
- Thực nghiệm quy mô nhỏ trước; đo compute, chất lượng và khả năng mở rộng.
- Huấn luyện checkpoint thử nghiệm, lưu đầy đủ cấu hình và seed.
- Đánh giá độc lập, red-team và so sánh với baseline.
- Chỉ tăng quy mô khi thí nghiệm nhỏ chứng minh hiệu quả.

**Exit criteria:** có checkpoint thực sự do PYZ train, quy trình tái lập, hồ sơ dữ liệu/kiến trúc và đánh giá độc lập.

**Thực tế tài nguyên:** foundation model cạnh tranh cần lượng dữ liệu, GPU compute, kỹ thuật phân tán, nhân lực và chi phí lớn. Không thể tạo ra chỉ bằng thay đổi Android app hoặc chạy trên điện thoại.

## Phase 5 — Public release and developer trust

- Công bố model card, data card, benchmark harness và ví dụ thất bại.
- Mở chương trình cộng đồng thử nghiệm có hướng dẫn tái lập.
- Công bố changelog và so sánh từng phiên bản.
- Có chính sách báo lỗi, bảo mật, xử lý sự cố và deprecation.
- Chỉ đưa ra tuyên bố so sánh khi có bằng chứng đủ mạnh.

## Ưu tiên thực hiện tiếp theo

1. Hoàn thiện test và benchmark baseline cho app 0.8.
2. Chốt API contract và kiến trúc server-first, chưa vội viết inference server thiếu model.
3. Xác định nguồn compute và ngân sách thực tế.
4. Chọn baseline open-weight có license phù hợp để nghiên cứu.
5. Sau khi có pipeline đánh giá mới bắt đầu huấn luyện/tinh chỉnh.
