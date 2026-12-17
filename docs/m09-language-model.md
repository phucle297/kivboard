# M09: Từ điển và mô hình ngôn ngữ

[English](m09-language-model.en.md) · [Lộ trình](roadmap.md)

KivBoard đếm cụm một, hai và ba tiếng trên thiết bị, tách riêng tiếng Anh và tiếng Việt. Dữ liệu trong `core/data/` gồm câu và cụm từ viết cho dự án, được quản lý phiên bản bằng Git. Rust chuẩn hóa chữ thường và NFC. Mỗi dấu câu hoặc xuống dòng phân tách các ví dụ.

Sau dấu cách, bàn phím xét tối đa hai tiếng vừa nhập trong cùng câu. Ví dụ, gõ `xin ` rồi chọn `chào` sẽ gợi ý `bạn`. Mô hình ưu tiên cụm ba tiếng, sau đó xét cặp tiếng và tần suất chung. Nếu chưa gặp tiếng cuối, bàn phím không đoán. Thanh gợi ý hiển thị tối đa ba lựa chọn. Khi đang gõ một tiếng, thanh này hiển thị chữ đang gõ cùng các phương án hoàn thành hoặc sửa lỗi.

Trong **Typing**, tùy chọn **Predict next word** bật hoặc tắt dự đoán độc lập với **Learn typed words**. Ngữ cảnh dự đoán không được lưu vào từ điển. Bàn phím bỏ qua ô mật khẩu, ô lọc và các ô yêu cầu tắt gợi ý hoặc tắt học cá nhân. **Vibrate on keypress** dùng phản hồi xúc giác của Android và tuân theo cài đặt hệ thống.

Đây là dữ liệu khởi đầu để kiểm tra hành vi. Dự án chưa phân phối dữ liệu ESDB hoặc Wiktionary và chưa có số đo độ phủ cho phát hành. Khi bổ sung nguồn bên ngoài, áp dụng [điều kiện M00](m00-android-research.md#nguồn-từ-điển-cho-m09).
