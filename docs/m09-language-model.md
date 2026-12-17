# M09: Từ điển và mô hình ngôn ngữ

[English](m09-language-model.en.md) · [Lộ trình](roadmap.md)

KivBoard đếm cụm một, hai và ba tiếng trên thiết bị, tách riêng tiếng Anh và tiếng Việt. Dữ liệu trong `core/data/` gồm câu và cụm từ viết cho dự án, được quản lý phiên bản bằng Git. Rust chuẩn hóa chữ thường và NFC. Mỗi dấu câu hoặc xuống dòng phân tách các ví dụ.

Sau dấu cách, bàn phím xét tối đa hai tiếng vừa nhập trong cùng câu. Ví dụ, gõ `xin ` rồi chọn `chào` sẽ gợi ý `bạn`. Mô hình ưu tiên cụm ba tiếng, sau đó xét cặp tiếng và tần suất chung. Nếu chưa gặp tiếng cuối, bàn phím không đoán. Thanh gợi ý hiển thị tối đa ba lựa chọn. Khi đang gõ một tiếng, thanh này hiển thị chữ đang gõ cùng các phương án hoàn thành hoặc sửa lỗi.

Trong **Typing**, tùy chọn **Predict next word** bật hoặc tắt dự đoán độc lập với **Learn typed words**. Ngữ cảnh dự đoán không được lưu vào từ điển. Bàn phím bỏ qua ô mật khẩu, ô lọc và các ô yêu cầu tắt gợi ý hoặc tắt học cá nhân. **Vibrate on keypress** dùng phản hồi xúc giác của Android và tuân theo cài đặt hệ thống.

## Nguồn và cách đo

KivBoard kết hợp câu tự soạn với thống kê từ [Tatoeba](https://tatoeba.org/en/downloads) ngày 12-12-2026. Bản xuất chi tiết gồm câu và tên người đóng góp. Tên tác giả, đường dẫn, SHA-256 và [CC BY 2.0 FR](https://creativecommons.org/licenses/by/2.0/fr/) có trong [tatoeba.txt](../android/app/src/main/assets/tatoeba.txt) và phần Manage KivBoard. Không đóng gói câu gốc. Dự án không dùng ESDB hoặc Wiktionary trong bản này.

[Trình tạo dữ liệu](../core/data/import_tatoeba.py) bỏ câu thiếu tác giả, câu quá dài và một số tên riêng, từ nhạy cảm hoặc mảnh từ. Chương trình chuẩn hóa NFC, đếm một đến ba tiếng trong từng cụm rồi giới hạn số mục theo tần suất và ngữ cảnh. Bộ tiếng Việt đi cùng gói ngôn ngữ, bộ tiếng Anh có sẵn trong ứng dụng. Bàn phím dùng dữ liệu nhỏ trong khi nạp bảng mở rộng trên luồng nền.

Xem [hướng dẫn tái tạo và đánh giá](m09-language-model.en.md#reproduction). Trên tập giữ lại, tỉ lệ đoán trúng trong ba lựa chọn tăng từ 15,1% lên 38,4% với tiếng Việt và từ 3,4% lên 36,3% với tiếng Anh. Các câu có thể gần giống nhau. Kết quả chỉ mô tả bản xuất đã lọc, không đại diện cho tin nhắn thực tế hoặc bàn phím khác.
