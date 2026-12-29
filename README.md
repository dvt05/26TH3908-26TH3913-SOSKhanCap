# SOS Khẩn Cấp

Dự án thi kết thúc học phần **Lập trình Thiết bị Di động (SOT379)**

## Nhóm sinh viên thực hiện (Lớp LTĐHNT)
- Vũ Tiến Đạt — `26TH3908`
- Nguyễn Văn Phong — `26TH3913`

## Chức năng đã hoàn thiện (5 Giai đoạn)
1. **Đăng ký & Đăng nhập email:** Firebase Authentication, tự giữ phiên đăng nhập, báo lỗi tiếng Việt.
2. **Quản lý tối đa 2 người thân khẩn cấp:** Chọn từ danh bạ hoặc nhập số tay, 1 Người chính & 1 Người phụ, thêm/xóa/đổi Người chính lưu SQLite.
3. **Kích hoạt SOS thủ công:** Đếm ngược 5 giây kèm nút Hủy, lấy GPS (kèm fallback khi tắt GPS), gửi SMS có link Google Maps cho cả 2 người, gọi Người chính (chặn tuyệt đối 113/114/115).
4. **Cảm biến lắc 3 lần & Chạy nền:** Foreground Service (`specialUse|location`) kèm `PARTIAL_WAKE_LOCK` giữ cảm biến khi tắt màn hình, thông báo đếm ngược có nút Hủy, thông báo bấm gọi từ nền, màn hình Cài đặt (nội dung SMS, độ nhạy lắc, bật/tắt chạy nền bằng `SharedPreferences`).
5. **Lịch sử SOS & Đồng bộ Cloud:** Lưu lịch sử offline-first vào SQLite và đồng bộ hai chiều lên Cloud Firestore theo từng tài khoản.
