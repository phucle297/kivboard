# M00: Nền tảng nhập liệu Android

[English](m00-android-research.en.md) · [Lộ trình](roadmap.md)

M02 có thể bắt đầu với dữ liệu mẫu tự viết, không cần từ điển. M07 ưu tiên **Telex**; M09 sẽ làm sạch và đóng gói dữ liệu sau khi đáp ứng các điều kiện phân phối dưới đây.

## Nguồn từ điển cho M09

| Ngôn ngữ | Nguồn đã kiểm tra | Điều kiện trước khi phân phối |
| --- | --- | --- |
| Anh (Mỹ) | [ESDB/SCOWL `en_US.txt`, bản 2026.02.25](https://github.com/en-wl/wordlist-diff/blob/rel-2026.02.25/en_US.txt). Đọc được 109.902 mục UTF-8 không trùng; có `color`, không có `colour`. | [Copyright](https://raw.githubusercontent.com/en-wl/wordlist-diff/rel-2026.02.25/Copyright) cho phép dùng, sửa và phân phối. Giữ thông báo bản quyền trong mọi bản sao và kèm thông báo quyền sử dụng trong tài liệu phân phối. Phạm vi chỉ gồm wordlist Mỹ này; không mở rộng kết luận sang corpus COCA, tệp affix hay cơ sở dữ liệu ESDB. |
| Việt | [Dữ liệu thô Wiktextract của Wiktionary tiếng Việt](https://kaikki.org/viwiktionary/rawdata.html), trích xuất 2026-11-03 từ dump 2026-10-02. Lọc `lang_code=vi`, lấy trường `word`, chuẩn hóa NFC và bỏ trùng: 41.797 mục, trong đó 35.494 mục có dấu cách; có `bàn phím`, `hòa` và `hoà`. | [Kaikki](https://kaikki.org/viwiktionary/) dùng giấy phép của Wiktionary. Với văn bản đủ điều kiện, chọn [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/): giữ nguồn từng mục để ghi công, ghi rõ thay đổi, phát hành dữ liệu dẫn xuất theo cùng giấy phép và không đặt thêm hạn chế. Kiểm tra ngoại lệ hoặc ghi công bổ sung cho nội dung nhập từ nguồn khác theo [điều khoản Wikimedia, mục 7](https://foundation.wikimedia.org/wiki/Policy:Terms_of_Use#7._Licensing_of_Content). |

M09 cần lưu nguồn, phiên bản, SHA-256 và quy tắc lọc; giữ dữ liệu dẫn xuất tách khỏi mã và kiểm tra điều khoản của kênh phân phối trước khi đóng gói. Bản tải Kaikki là URL cập nhật: SHA-256 của snapshot đã kiểm tra là `1f0abd21982660b5fc2eff5eb3fbacbed2d9fe8f476af794dbed0d927ffb8187`. Số mục chỉ là kết quả kiểm tra dữ liệu đầu vào, không phải chất lượng gợi ý hoặc tần suất từ. Chưa đưa dữ liệu bên thứ ba vào repo/APK; corpus huấn luyện và trọng số mô hình cần duyệt riêng.

Không chọn Viet74K hoặc từ điển Việt của LibreOffice làm mặc định: cả hai công bố GPLv2, cần đánh giá phạm vi nghĩa vụ phân phối riêng. Không dựa vào nhãn MIT của `vntk/dictionary` để duyệt dữ liệu khi dự án không mô tả rõ nguồn gốc từ điển.

## Phạm vi nhập liệu và kiểm chứng

- M02: Kotlin sở hữu phiên nhập, `InputConnection` và kiểm tra loại trường. Rust nhận sự kiện phím và đoạn đang soạn do bàn phím sở hữu, trả hành động sửa. Không đọc văn bản xung quanh trường nhập ở phiên bản đầu. Nếu cần offset, ghi rõ đơn vị; Kotlin chuyển sang UTF-16 trước khi gọi Android.
- M04: Khi đổi trường hoặc mất kết nối, xóa trạng thái soạn. Với trường mật khẩu hoặc trường chưa phân loại an toàn, chỉ nhập trực tiếp, không gọi bộ soạn, gợi ý hay học từ văn bản. Tôn trọng cờ không gợi ý và không học của ứng dụng. Luồng gõ cơ bản chạy offline, không cần mạng, micro hay quyền bổ sung; không ghi log nội dung gõ.
- M07: Dùng Telex cho bản đầu, ví dụ `Tieengs Vieetj` → `Tiếng Việt`; VNI nằm ngoài phạm vi ban đầu. Giữ bộ câu tự viết với dấu tổ hợp, emoji, xóa, đổi trường và kiểu đặt dấu. Trên emulator, so khớp văn bản đầu ra và phạm vi đang soạn trước khi đo độ trễ p50/p95 từ sự kiện phím đến lệnh cập nhật editor, cả khi khởi động mới và khi đã chạy. Lưu phiên bản Android, ABI, revision và số lần đo; chốt ngân sách ở M25 dựa trên baseline.

[Thử nghiệm JNI và Android IME](m00-android-ime.md) đã kiểm tra Unicode và chuyển sang trường mật khẩu trên Android 15. Các quy tắc ở trên là tiêu chí cho phần triển khai, chưa phải kết quả kiểm tra bàn phím hoàn chỉnh.
