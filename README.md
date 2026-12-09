# FreeAI Android Studio

Bộ khung phát triển ứng dụng Android miễn phí, ưu tiên làm việc trên điện thoại Android.

## Mục tiêu
- Dùng các AI có giao diện web/app miễn phí theo cách thủ công hoặc bán tự động, không cần AI API key.
- Chia vai trò: UI Designer, Android Developer, Code Reviewer.
- GitHub là nơi lưu mã nguồn và trao đổi thay đổi.
- GitHub Actions tự build APK Debug khi push code.

> Lưu ý: Không có API key thì không thể tự động gọi các mô hình AI từ workflow. Bạn gửi yêu cầu cho từng AI, lấy kết quả rồi đưa thay đổi vào GitHub. GitHub Actions chỉ build/test code, không phải AI.

## Quy trình
1. Mở `agent-prompts/UI-DESIGNER.md`, gửi prompt cho AI thiết kế.
2. Đưa mô tả/ảnh giao diện và yêu cầu chức năng cho AI lập trình theo `agent-prompts/ANDROID-DEVELOPER.md`.
3. Gửi diff hoặc các file đã sửa cho AI kiểm tra theo `agent-prompts/CODE-REVIEWER.md`.
4. Commit/push code lên nhánh `main`.
5. Vào tab **Actions** để xem build. APK nằm trong artifact **FreeAI-Debug-APK**.

## Build trên GitHub
Workflow: `.github/workflows/android-build.yml`
- Chạy khi push lên `main` hoặc chạy thủ công từ Actions.
- Build lệnh `gradle assembleDebug`.
- Upload APK dưới dạng artifact trong 14 ngày.

## Dùng trên Android
Có thể sửa file bằng GitHub web trên điện thoại. Không cần PC. Không đưa mật khẩu, token, API key hoặc dữ liệu riêng tư vào prompt/commit.

## Cấu trúc
- `app/`: ứng dụng Android mẫu Java.
- `agent-prompts/`: prompt cho 3 vai trò AI.
- `.github/workflows/`: tự động build APK.

## Bắt đầu
Mở `app/src/main/java/com/example/freeai/MainActivity.java` để thay giao diện mẫu. Xem `agent-prompts/PROJECT-BRIEF.md` để mô tả ứng dụng cần làm.
