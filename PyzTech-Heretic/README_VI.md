# PyzTech Heretic Hybrid — MVP scaffold

## Tình trạng
- Android native dashboard: có.
- Kết nối HTTP tới bridge: có.
- Python status/inspect bridge: có.
- Lõi Heretic/PyTorch thực thi chỉnh sửa mô hình: chưa tích hợp.
- Quantization, benchmark, export mô hình thực tế: chưa tích hợp.
- APK được biên dịch bằng GitHub Actions; xem tab Actions > workflow > Artifacts.

## Kiến trúc
Android APK -> HTTP bridge -> Termux hoặc GPU cloud -> Heretic runtime.
Không nhúng API key vào APK. Khi dùng cloud, hãy dùng HTTPS và xác thực; không public bridge không xác thực ra Internet.

## Chạy bridge trong Termux (tùy chọn)
```sh
pkg install python
cd PyzTech-Heretic/engine
python server.py
```
Bridge mặc định lắng nghe 127.0.0.1:8765. APK mặc định gọi địa chỉ này.

## Heretic upstream
https://github.com/p-e-w/heretic
Repository upstream đã được archived. Đây là scaffold Android/bridge độc lập, không chứa mã nguồn lõi Heretic.
Đọc AGPL-3.0 và các điều khoản upstream trước khi phân phối mã sửa đổi.
