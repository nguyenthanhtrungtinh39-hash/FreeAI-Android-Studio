# PyzAgent

PyzAgent là ứng dụng Android AI coding theo hướng **local-first**. Chức năng AI cốt lõi chạy trực tiếp trên điện thoại bằng model GGUF và llama.cpp; không cần API key của OpenAI, Claude, Gemini, DeepSeek, Groq, OpenRouter hoặc nhà cung cấp AI khác.

## AI local

- Runtime: llama.cpp Android AAR (dev.ffmpegkit-maintained:llama-android:0.1.1), chạy CPU/NEON.
- Model: người dùng tự nhập tệp GGUF; model không được đóng gói trong APK.
- Sau khi nhập và nạp model, chat inference chạy trên thiết bị, không gửi prompt tới máy chủ AI.
- Không cần API key, tài khoản cloud hoặc phí theo token.
- Runtime hiện hỗ trợ ABI arm64-v8a, Android API 24 trở lên. Thiết bị 32-bit/x86 không được hỗ trợ bởi AAR này.
- Context mặc định 2048 token, tối đa 384 token đầu ra mỗi lượt trong cấu hình hiện tại. Có thể điều chỉnh sau khi đo RAM và hiệu năng thực tế.
- Gợi ý thử model nhỏ 0.5B–1.5B ở lượng tử hóa Q4; tốc độ và khả năng phụ thuộc model, RAM, CPU, nhiệt độ và bộ nhớ trống. Không đảm bảo tương đương Claude hay các model cloud lớn.

### Dùng AI local

1. Mở tab **Models**.
2. Chọn **Nhập model GGUF** và chọn tệp .gguf đã có trên điện thoại.
3. Chọn **Nạp model vào bộ nhớ**.
4. Quay lại **Chat**, nhập yêu cầu và gửi.
5. Khi không dùng nữa, chọn **Giải phóng bộ nhớ model** để trả RAM cho Android.

Model có thể chiếm hàng trăm MB đến vài GB. Hãy kiểm tra dung lượng trống trước khi nhập. Nếu nạp model thất bại hoặc Android đóng ứng dụng do thiếu RAM, thử model nhỏ hơn.

## Agent team và giới hạn hiện tại

Các vai trò được thiết kế: Planner, UI Designer, Android Developer, Reviewer, Bug Fixer và Build Agent. Chat đã gọi model GGUF local. Màn hình Agents có nút chạy pipeline tuần tự sáu vai trò trên cùng model local; đây không phải sáu model độc lập. Workspace có thể nhập ZIP dự án, liệt kê/đọc tệp văn bản và yêu cầu AI đề xuất sửa một tệp; người dùng phải xem trước và xác nhận lưu, bản gốc được sao lưu. Chưa có áp dụng patch nhiều file tự động, chạy lệnh build trực tiếp trong app hoặc tự sửa lỗi theo log.

Tệp đính kèm trong Chat hiện mới hiển thị tên tệp; chưa được đưa nội dung vào ngữ cảnh model. Workspace hiện là vùng riêng trong ứng dụng, chưa đồng bộ GitHub. Không được hiểu danh sách Agent là các model độc lập hoặc là tính năng coding tự động hoàn chỉnh.

## Quyền riêng tư và mạng

- Suy luận local không cần mạng sau khi model đã có trên thiết bị.
- Tải model, cập nhật ứng dụng và GitHub Actions cần Internet.
- Không tích hợp trường nhập API key và không gọi API model cloud trong luồng AI chính.

## Build

GitHub Actions workflow: .github/workflows/android-build.yml
- Trigger: push lên main hoặc chạy thủ công.
- Build: gradle assembleDebug --no-daemon
- Artifact: PyzAgent-Debug-APK

## Công nghệ

- Android native Java + Kotlin bridge.
- Gradle 8.9, AGP 8.7.3, JDK 17.
- compileSdk 35, targetSdk 35, minSdk 24.
- llama.cpp GGUF runtime, CPU/NEON.
- WorkspaceFileManager và ChatStore là các lớp nền tảng; chưa phải một coding agent tự động hoàn chỉnh.