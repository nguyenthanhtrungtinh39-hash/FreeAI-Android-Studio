# PYZ Google Colab notebook

Notebook huấn luyện QLoRA thử nghiệm nằm tại:

- [Mở notebook trong Google Colab](https://colab.research.google.com/github/nguyenthanhtrungtinh39-hash/FreeAI-Android-Studio/blob/feature/pyz-tool-runtime-v1/training/colab/PYZ_LoRA_Colab.ipynb)
- [Xem file notebook trên GitHub](https://github.com/nguyenthanhtrungtinh39-hash/FreeAI-Android-Studio/blob/feature/modal-gpu-inference/training/colab/PYZ_LoRA_Colab.ipynb)

## Cách chạy

1. Mở notebook trong Colab.
2. Chọn **Runtime → Change runtime type → GPU** nếu GPU được cung cấp cho tài khoản.
3. Chạy từng cell theo thứ tự từ trên xuống.
4. Nếu notebook hỏi quyền Google Drive, chỉ cấp khi muốn lưu kết quả vào Drive của mình.
5. Nếu runtime mất kết nối, chạy lại notebook; dữ liệu trong máy ảo Colab có thể mất nếu chưa sao lưu.

## Cấu hình và giới hạn

- Model mặc định: `Qwen/Qwen3-8B-Base` with QLoRA 4-bit NF4.
- Chế độ: QLoRA SFT, một epoch smoke-test, context 1024; yêu cầu CUDA GPU tương thích.
- Dataset hiện tại: 12 mẫu train, 3 validation, benchmark 30 tác vụ.
- Notebook không tự push adapter lên GitHub và không yêu cầu GitHub token.
- Notebook không huấn luyện foundation model từ đầu; nó chỉ tạo adapter cho model nền đã chọn.
- Dataset mẫu quá nhỏ để chứng minh cải thiện năng lực tổng quát. Cần bổ sung dữ liệu có nguồn gốc/giấy phép rõ ràng và đánh giá độc lập trước khi dùng thực tế.
- Colab miễn phí không đảm bảo GPU hoặc thời lượng chạy; xem [FAQ chính thức của Colab](https://research.google.com/colaboratory/faq.html).

Không nhập mật khẩu, token, OAuth secret hoặc khóa riêng tư vào notebook.
