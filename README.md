# PyzAgent 0.8 — PYZ Project

PyzAgent là ứng dụng Android workspace/điều khiển AI của dự án PYZ. Mục tiêu dài hạn là nghiên cứu và phát triển một mô hình AI độc lập mang bản sắc PYZ, có năng lực suy luận và lập trình được đánh giá công khai.

> **Trạng thái trung thực:** phiên bản 0.8 hiện là ứng dụng Android dùng model GGUF do người dùng cung cấp hoặc endpoint server tự quản lý. Dự án **chưa có foundation model riêng, chưa có bộ trọng số PYZ tự huấn luyện và chưa phải đối thủ đã được benchmark của Claude/GPT**. Tên PYZ là định hướng dự án, không phải tuyên bố về năng lực mô hình hiện tại.

## Năm nguyên tắc phát triển

1. **Intelligence First** — ưu tiên suy luận, lập kế hoạch, giải quyết vấn đề và khả năng tự kiểm tra.
2. **Coding Excellence** — ưu tiên hiểu codebase, kiến trúc, sửa lỗi, viết test và hoàn thiện phần mềm.
3. **Independent Model** — tiến tới kiến trúc, dữ liệu huấn luyện, pipeline và trọng số do dự án kiểm soát; không chỉ đổi tên một model có sẵn.
4. **Continuous Evolution** — mọi phiên bản phải có thay đổi kiểm chứng được, benchmark cùng điều kiện và báo cáo hồi quy.
5. **Trust & Reliability** — minh bạch nguồn gốc model, giới hạn, quyền riêng tư, lỗi và kết quả kiểm thử.

Chi tiết và các cổng phát hành nằm trong:
- [PYZ Development Charter](docs/PYZ_CHARTER.md)
- [Lộ trình kỹ thuật](docs/ROADMAP.md)
- [Quy trình benchmark](docs/BENCHMARK_PROTOCOL.md)
- [Mẫu Model Card](docs/MODEL_CARD_TEMPLATE.md)
- [PYZ Training Lab](training/README.md)
  - Có bộ smoke benchmark 8 tình huống để đo lựa chọn/call công cụ của model khi chạy server thật; chưa có kết quả đánh giá model thật được ghi nhận.
- [PYZ Dataset Card](training/DATASET_CARD.md)
- [Kiến trúc PYZ v2](docs/PYZ_ARCHITECTURE_V2.md)
- [Chiến lược tài nguyên miễn phí](docs/FREE_COMPUTE_STRATEGY.md)
- [Ranh giới triển khai server](server/README.md)

## Trạng thái ứng dụng Android 0.8

- **Chat:** hội thoại với model GGUF được nạp trên thiết bị; có chế độ Ask / Code / Plan và lưu lịch sử. Tệp đính kèm văn bản/mã nguồn được đọc có giới hạn 48 KB; định dạng nhị phân và tên tệp có dấu hiệu chứa bí mật không được đưa vào prompt.
- **Agents:** Planner, UI Designer, Developer, Reviewer, Bug Fixer và Build Agent. Task graph kiểm tra dependency/cycle và chỉ truyền kết quả của task phụ thuộc. Luồng chính chạy Planner trước, sau đó UI Designer và Android Developer có thể chạy song song, rồi Reviewer → Bug Fixer → Build Agent. Chỉ chạy song song khi mọi provider được chọn khai báo hỗ trợ; model local mặc định vẫn chạy tuần tự. Có nút yêu cầu dừng pipeline; một HTTP inference đang chạy có thể cần chờ provider phản hồi. Router cho phép ánh xạ từng vai trò tới server/model deployment riêng.
- **Files:** nhập ZIP dự án, đọc tệp văn bản có giới hạn 2 MiB, chọn tệp văn bản trực tiếp từ Workspace hoặc nhập đường dẫn, yêu cầu AI sửa/tạo một hay nhiều tệp từ model local/server, xem trước và xác nhận áp dụng. Để tạo tệp mới, thêm dấu `+` trước đường dẫn. Luồng nhiều tệp hiện giới hạn 3 tệp/3.000 ký tự với server hoặc 2 tệp/1.200 ký tự local. Bộ patch kiểm tra nội dung gốc, chặn đường dẫn nhạy cảm, sao lưu và rollback giao dịch.
- **Models:** có thể chọn GGUF local hoặc endpoint HTTPS tự quản lý tương thích OpenAI Chat Completions. Client hỗ trợ bearer token và lưu token mã hóa bằng Android Keystore. Với server PYZ thử nghiệm, người dùng có thể cấu hình endpoint `/v1/agent/completions` thay cho `/v1/chat/completions` để bật vòng lặp công cụ có giới hạn; giao diện hiển thị tên công cụ và trạng thái thành công/lỗi, không hiển thị tham số hay dữ liệu thô. Repository có gateway Transformers/PyTorch prototype, nhưng chưa có server PYZ được triển khai sẵn.
- **Evolution Lab:** phân tích workspace và tạo đề xuất sửa nhiều tệp có bước xem trước/xác nhận. Chưa tự chạy Gradle/test trong sandbox, tự phát hành hay tự nâng cấp ứng dụng.

## Runtime hiện tại

- Android native Java + Kotlin bridge.
- AGP 8.7.3, Gradle 8.9, JDK 17.
- compileSdk 35, targetSdk 35, minSdk 24.
- Runtime local tùy chọn: `dev.ffmpegkit-maintained:llama-android:0.1.1`, suy luận GGUF trên CPU/NEON.
- Runtime server tùy chọn: provider HTTPS tương thích `/v1/chat/completions`, phản hồi không streaming. Gateway có test API và test giả lập chính sách nạp runtime CPU/CUDA; chưa thay thế smoke test với model thật.
- Cấu hình bridge hiện tại: context 1024, 2 luồng CPU, GPU layers 0; chat thường tối đa 96 token, luồng sửa tệp được cấp tối đa 384 token và giới hạn context nhỏ.
- Không có GPU acceleration trong cấu hình local hiện tại. Chế độ server chỉ hoạt động khi người dùng tự triển khai endpoint tương thích.
- Người dùng tự chọn model GGUF; model không được đóng gói trong APK.
- Không cần API key nhà cung cấp AI và prompt không được chuyển tới API AI bên ngoài trong luồng local hiện tại.
- Hiệu năng phụ thuộc model, RAM, CPU, nhiệt độ và thiết bị. Chưa có benchmark đa thiết bị đủ để đưa ra cam kết tốc độ.

## Định hướng kiến trúc

Ứng dụng Android có ranh giới provider để chuyển giữa local GGUF và endpoint HTTPS. Client hỗ trợ bearer token, lưu bằng Android Keystore; server prototype có xác thực bearer, model allow-list, giới hạn request theo cửa sổ thời gian và giới hạn số lượt inference đồng thời trong một process. Bộ giới hạn hiện chỉ dùng bộ nhớ process và một bearer token cấu hình chung; chưa phối hợp giữa nhiều worker, chưa có quota theo người dùng. Gateway chưa có streaming, model-driven tool-call protocol, RAG hoặc runtime vLLM và chưa đủ điều kiện public production. Server đã có API công cụ allow-list riêng gồm calculator và unit converter, cùng endpoint agent thử nghiệm có thể xử lý tối đa 3 lời gọi công cụ theo JSON nghiêm ngặt. Giao diện chat Android đã hỗ trợ endpoint agent và hiển thị trace công cụ; độ tin cậy của việc model tự chọn công cụ vẫn chưa được xác nhận bằng model thật. Xem [kiến trúc v2](docs/PYZ_ARCHITECTURE_V2.md) và [chiến lược compute miễn phí](docs/FREE_COMPUTE_STRATEGY.md).

Không sử dụng API key hoặc dịch vụ suy luận trả phí của nhà cung cấp AI bên ngoài làm lõi sản phẩm. Hạ tầng máy chủ tự vận hành vẫn cần GPU/CPU, lưu trữ, điện và chi phí vận hành; “không API key” không đồng nghĩa “không tốn tài nguyên”.

## Tiêu chuẩn công bố năng lực

Mỗi bản phát hành model cần ghi rõ:
- Tên và phiên bản chính xác; nguồn gốc kiến trúc/trọng số.
- Dữ liệu huấn luyện hoặc tinh chỉnh ở mức có thể công bố, giấy phép và lọc dữ liệu.
- Phần cứng, framework, cấu hình giải mã và điều kiện chạy benchmark.
- Kết quả trên bộ bài kiểm tra cố định, cả điểm số lẫn ví dụ thất bại.
- So sánh với phiên bản trước trong cùng điều kiện; nêu rõ thay đổi có ý nghĩa thống kê hay chưa.
- Giới hạn đã biết, rủi ro, cách báo lỗi và quy trình khắc phục.

## Phát triển và build APK

GitHub Actions: `.github/workflows/android-build.yml`
- Trigger: push lên `main` hoặc chạy thủ công.
- Build: `gradle assembleDebug --no-daemon`
- Artifact: `PyzAgent-Debug-APK`

Build CI thành công chỉ xác nhận APK được biên dịch và đóng gói; không thay thế kiểm thử cài đặt, chạy thực tế trên thiết bị hoặc benchmark model.

## Nguyên tắc an toàn khi tự nâng cấp

Không cho agent tự ý ghi đè mã nguồn, secret, cấu hình build hay phát hành. Một thay đổi cần có diff rõ ràng, kiểm tra tĩnh, test, build CI, phê duyệt của người dùng, bản sao lưu và phương án rollback. Không đưa thông tin nhạy cảm vào prompt hoặc log.
