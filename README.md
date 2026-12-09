# PyzAgent 0.6

PyzAgent là Android AI workspace theo hướng **local-first**, kết hợp hội thoại, hỗ trợ lập trình, workspace và các vai trò agent. Mục tiêu thiết kế lấy cảm hứng từ trải nghiệm ChatGPT và Claude Code; đây không phải bản sao hay mô hình Claude/GPT được nhúng bên trong.

## AI local, không API key

- Runtime: llama.cpp Android AAR `dev.ffmpegkit-maintained:llama-android:0.1.1`, CPU/NEON.
- Người dùng tự nhập model GGUF; model không được đóng gói trong APK.
- Sau khi model được nạp, suy luận diễn ra trên điện thoại; prompt không được gửi tới nhà cung cấp AI cloud.
- Không cần API key hoặc phí theo token.
- Runtime hiện hỗ trợ ARM64, Android API 24 trở lên; không có GPU acceleration trong gói runtime này.
- Cấu hình mặc định hiện tại: context 1536 token, 2 luồng CPU, tối đa 160 token đầu ra. Đây là cấu hình tiết kiệm tài nguyên ban đầu, không phải tốc độ tối ưu đã được benchmark trên mọi thiết bị.
- Model 0.5B–1.5B Q4 là điểm bắt đầu nhẹ hơn; model lớn hơn có thể chậm, nóng hoặc thiếu RAM tùy điện thoại.

### Bắt đầu

1. Mở tab **Models**.
2. Chọn **Nhập model GGUF** và chọn tệp .gguf.
3. Chọn **Nạp model vào bộ nhớ**.
4. Quay lại **Chat** để hỏi; tab **Agents** để chạy pipeline.

## Các khu vực

- **Chat:** hội thoại local, các chế độ Ask / Code / Plan và lưu lịch sử.
- **Agents:** Planner, UI Designer, Developer, Reviewer, Bug Fixer và Build Agent chạy tuần tự bằng cùng một model local. Đây là các vai trò prompt, không phải sáu model độc lập.
- **Files:** nhập ZIP dự án, liệt kê/đọc tệp văn bản, yêu cầu AI đề xuất thay thế một tệp; người dùng xem trước và xác nhận lưu, bản gốc được sao lưu.
- **Models:** nhập, nạp và giải phóng model GGUF.
- **Pyz Evolution Lab:** dùng model local để phân tích danh sách tệp workspace và tạo báo cáo đề xuất nâng cấp, test và rollback. Công cụ chưa tự sửa mã nguồn, tự phát hành hay tự cập nhật ứng dụng.

## Giới hạn cần biết

- Chat hiện tạo câu trả lời hoàn chỉnh, chưa có token streaming thực sự.
- Đính kèm trong Chat hiện mới ghi nhận tên tệp, chưa trích xuất nội dung vào prompt.
- Agent pipeline tạo báo cáo nhiều vai trò; chưa tự động áp dụng patch nhiều file, chạy Gradle trong app hoặc tự sửa lỗi theo log.
- Workspace là vùng riêng trong ứng dụng, chưa đồng bộ GitHub trực tiếp.
- Khả năng và tốc độ phụ thuộc model, RAM, CPU, nhiệt độ và dung lượng trống. Không thể cam kết model nhỏ trên điện thoại ngang Claude/GPT cloud.

## Tự nâng cấp an toàn

Pyz Evolution hiện chỉ tạo kế hoạch nâng cấp. Một vòng phát hành đúng chuẩn cần có: đề xuất thay đổi, diff, kiểm tra tĩnh, build/test trên CI, lưu bản ổn định trước đó và cho phép quay lui. Không tự ý ghi đè mã nguồn hoặc phát hành khi chưa có kiểm tra và phê duyệt.

## Build APK

GitHub Actions workflow: `.github/workflows/android-build.yml`

- Trigger: push lên `main` hoặc chạy thủ công.
- Build: `gradle assembleDebug --no-daemon`
- Artifact: `PyzAgent-Debug-APK`

## Công nghệ

- Android native Java + Kotlin bridge.
- AGP 8.7.3, Gradle 8.9, JDK 17.
- compileSdk 35, targetSdk 35, minSdk 24.
- llama.cpp GGUF runtime, CPU/NEON.
