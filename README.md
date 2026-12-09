# PyzAgent

Bộ điều phối quy trình làm ứng dụng Android bằng nhiều AI, ưu tiên thao tác trực tiếp trên điện thoại và không yêu cầu AI API key.

## Cách hoạt động

Ứng dụng hỗ trợ mở ChatGPT, Gemini, Claude hoặc DeepSeek. Khi bấm **Sao chép prompt + mở AI đã chọn**, ứng dụng sao chép nhiệm vụ vào clipboard rồi mở app AI (nếu đã cài) hoặc trang web tương ứng.

Người dùng dán prompt và gửi trong AI. Khi có kết quả, quay lại PyzAgent, dán vào ô kết quả và lưu. Những bước sau tự ghép các kết quả đã lưu vào prompt mới.

## Pipeline

1. Project Manager: phân tích yêu cầu, lập kế hoạch.
2. UI/UX: đặc tả màn hình và luồng trải nghiệm.
3. Android Developer: viết Java Android và hướng dẫn thay file.
4. Code Reviewer: kiểm tra độc lập, tìm lỗi.
5. Bug Fixer: sửa lỗi dựa trên báo cáo review.
6. Release/Build: checklist build và kiểm thử APK.

## Giới hạn cần biết

- Không có API key: ứng dụng không thể tự gọi model nền, tự đọc câu trả lời trong app AI khác hoặc tự gửi tin nhắn.
- Clipboard + mở app được tự động; thao tác dán/gửi do người dùng thực hiện. Tự động thao tác giao diện bằng Accessibility có thể không ổn định, cần quyền nhạy cảm và không được bật ngầm.
- GitHub Actions là hệ thống build, không phải AI. Workflow build APK khi push lên nhánh main.
- Kết quả AI được lưu cục bộ trong SharedPreferences của ứng dụng. Không lưu thông tin bí mật hoặc khóa truy cập trong prompt.

## Build

GitHub Actions workflow: `.github/workflows/android-build.yml`
- Trigger: push lên `main` hoặc chạy thủ công.
- Lệnh: `gradle assembleDebug --no-daemon`
- Artifact: `PyzAgent-Debug-APK`

## Yêu cầu

- Android minSdk 23.
- Java Android native.
- Có thể dùng app AI hoặc web AI; cần đăng nhập riêng trong dịch vụ AI nếu dịch vụ yêu cầu.

## Agent core (đang triển khai)

Mã nguồn hiện có các lớp nền tảng:
- `ModelProvider`: hợp đồng chung cho engine local GGUF hoặc provider khác.
- `AgentRole`: sáu vai trò chuyên môn với system prompt riêng.
- `AgentOrchestrator`: chạy tuần tự nhiều vai trò trên cùng một provider, truyền kết quả trước cho vai trò sau, hỗ trợ hủy và callback tiến trình.
- `ChatStore`: lưu hội thoại và tin nhắn trong SQLite cục bộ.
- `ChatTurn`: kiểu dữ liệu hội thoại dùng chung.

**Giới hạn hiện tại:** chưa có implementation `ModelProvider` chạy suy luận, vì vậy AgentOrchestrator chưa thể tự trả lời cho tới khi engine model được tích hợp. Giao diện hiện tại vẫn dùng quy trình mở AI bên ngoài và dán kết quả thủ công. Các lớp nền tảng này không phải bằng chứng rằng AI local đã hoạt động.

## Kế hoạch tích hợp runtime

Runtime local cần hỗ trợ ABI của thiết bị, quản lý file GGUF qua Android Storage Access Framework, kiểm tra RAM/dung lượng, chạy suy luận nền có thể hủy, và không tải model vào APK. Giữ minSdk 23 là tiêu chí tương thích; không thêm thư viện làm tăng minSdk nếu chưa có phương án thay thế và kiểm thử.
