# SOS Khẩn Cấp

Dự án thi kết thúc học phần **Lập trình Thiết bị Di động (SOT379)**

## Nhóm sinh viên thực hiện (Lớp LTĐHNT)
- Vũ Tiến Đạt — `26TH3908`
- Nguyễn Văn Phong — `26TH3913`

## Tính năng hoàn thiện
1. **Đăng ký & Đăng nhập email:** Firebase Authentication, tự giữ phiên đăng nhập, báo lỗi tiếng Việt.
2. **Dashboard trạng thái thiết bị & nút SOS động:** Hiển thị trực tiếp trạng thái GPS, SIM, Mạng, Lắc nền; nút SOS có hiệu ứng vòng sóng nhịp thở; lối tắt mở bàn phím quay số thủ công `113 / 114 / 115` (`ACTION_DIAL`, tuyệt đối không tự gọi).
3. **Quản lý tối đa 2 người thân khẩn cấp:** Chọn từ danh bạ hoặc nhập số tay, 1 Người chính & 1 Người phụ, thêm/xóa/đổi Người chính lưu SQLite.
4. **Kích hoạt SOS thủ công & Báo động phần cứng:** Đếm ngược 5 giây kèm thanh tiến trình & nút Hủy, lấy GPS (timeout 3 giây + fallback), gửi SMS có link Google Maps + tóm tắt y tế cho cả 2 người, gọi Người chính, kết hợp **còi hú báo động** (`STREAM_ALARM`) và **đèn Flash nháy mã Morse SOS** (`... --- ...`).
5. **Cảm biến lắc 3 lần & Chạy nền:** Foreground Service (`specialUse|location`) kèm `PARTIAL_WAKE_LOCK` giữ cảm biến khi tắt màn hình, thông báo đếm ngược có nút Hủy, thông báo bấm gọi từ nền, màn hình Cài đặt (`SharedPreferences`).
6. **Thẻ Y tế Khẩn cấp (Medical ID):** Lưu họ tên, nhóm máu, dị ứng, bệnh nền, ghi chú cứu hộ và tùy chọn tự đính kèm vào SMS SOS.
7. **Lịch sử SOS & Đồng bộ Cloud:** Lưu lịch sử offline-first vào SQLite và đồng bộ hai chiều lên Cloud Firestore theo từng tài khoản.
