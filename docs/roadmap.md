# Lộ trình KivBoard

KivBoard làm bàn phím Android trước, ưu tiên nhập tiếng Việt. Rust core dùng chung cho logic nhập liệu; Android và iOS tự quản lý tích hợp hệ điều hành, vòng đời bàn phím và hiển thị. Các lựa chọn có chi phí thay đổi lớn vẫn cần được kiểm chứng ở M00.

**Việc tiếp theo: M00.** Thử cách nối Android và iOS với Rust, kiểm tra composing text và Unicode, rồi xác định nguồn dữ liệu tiếng Việt/Anh được phép phân phối. Thử trên một trường nhập thông thường và một trường mật khẩu Android trước khi chốt hợp đồng cho M02.

ID giữ nguyên để tham chiếu. M01 có thể làm song song với M00 vì chỉ dựng các điểm vào build; các milestone trong từng giai đoạn không nhất thiết chạy theo số thứ tự. Chỉ đánh dấu hoàn thành khi có kết quả kiểm chứng phù hợp.

## Nền tảng và luồng nhập tiếng Việt

Kết thúc giai đoạn khi có thể bật bàn phím trên Android, nhập/sửa/xóa và commit văn bản tiếng Việt trong ứng dụng khác, với các ca bố cục và composing text được kiểm tra.

- [ ] M00 — Research: kiểm chứng cầu nối Rust, hành vi IME, nguồn dữ liệu và giấy phép. Chốt ranh giới dữ liệu nhạy cảm, quyền hệ điều hành và kịch bản đo trên thiết bị thật trước khi xây tính năng.
- [x] M01 — Repository Foundation: đã build và kiểm tra chữ ký APK debug, chạy Android Lint từ Gradle Wrapper và chạy `cargo test --workspace --locked` tại máy dev. Repo có hai job GitLab CI tương ứng. Chưa có test hành vi hay bàn phím để bật ở mốc này.
- [ ] M02 — Shared Core: thống nhất hợp đồng sự kiện phím, composing text và edit action. Kiểm tra hợp đồng bằng fixture và thử một vòng gọi qua ranh giới Android/Rust; chưa cần đóng gói iOS.
- [ ] M03 — Layout Engine: bố cục trả về vị trí phím nhất quán theo kích thước màn hình, kể cả các điểm nằm trên biên phím.
- [ ] M04 — Android IME: người dùng bật, chọn và nhập bàn phím qua IME hệ thống; ngắt composing khi đổi trường hoặc mất kết nối nhập liệu.
- [ ] M05 — Renderer: hiển thị bố cục và trạng thái phím từ dữ liệu của layout engine.
- [ ] M06 — Responsive Modes: kiểm tra các bố cục theo chiều màn hình và kích thước cửa sổ.
- [ ] M07 — Vietnamese: kiểm tra nhập, sửa và commit tiếng Việt bằng bộ fixture dấu và tổ hợp Unicode; M00 chốt phương thức nhập ưu tiên.

## Chất lượng gõ

Kết thúc giai đoạn khi tập đo cố định cho thấy cải thiện so với bàn phím cơ sở, và người dùng có thể tắt sửa lỗi hoặc học từ nội dung nhập.

- [ ] M08 — English & Multilingual
- [ ] M09 — Dictionary & LM
- [ ] M10 — Spatial Touch
- [ ] M11 — Adaptive Hitbox
- [ ] M12 — Autocorrection
- [ ] M13 — Personalization
- [ ] M14 — Glide Typing

Đo chất lượng từ M07; M09 dùng dữ liệu đã duyệt giấy phép, M11 dùng tín hiệu từ M10, M12 dùng từ điển và tập đo. M13 cần mặc định riêng tư và không học trong trường nhạy cảm; M14 dựa trên layout engine và mô hình ngôn ngữ.

## Tính năng và cổng phát hành Android

Tính năng thử nghiệm không chặn bản phát hành nếu nằm ngoài phạm vi đã chốt. M23–M26 tổng hợp bằng chứng cho bản phát hành; chúng bắt đầu sớm và chạy song song với các milestone tính năng.

- [ ] M15 — Layout Editor
- [ ] M16 — Voice
- [ ] M17 — Clipboard
- [ ] M18 — Emoji & Media
- [ ] M19 — Themes
- [ ] M20 — Settings
- [ ] M21 — Neural LM
- [ ] M22 — Additional Features
- [ ] M23 — Accessibility
- [ ] M24 — Security
- [ ] M25 — Performance
- [ ] M26 — Typing Quality
- [ ] M27 — Android Alpha
- [ ] M28 — Android Beta
- [ ] M29 — Android Release

Kiểm tra khả năng truy cập từ renderer, quyền/luồng dữ liệu trước Voice và Clipboard, ngân sách bộ nhớ/độ trễ trước Neural LM. Alpha yêu cầu luồng nhập chính trên thiết bị thật. Beta kiểm tra trên nhiều thiết bị, rà lỗi và chất lượng gõ. Release yêu cầu các cổng M23–M26 đạt tiêu chí đã chốt và gói phát hành được kiểm tra. Chỉ làm M22 sau khi xác định rõ phạm vi và tiêu chí.

## iOS và bảo trì

Giữ việc kiểm chứng khả năng tái dùng core trong M00; chỉ dựng extension iOS khi đã có hợp đồng core ổn định. Dùng thiết bị thật để kiểm tra giới hạn extension và hành vi với trường nhập dành riêng cho bàn phím hệ thống. Phát hành iOS có cổng chất lượng và quyền riêng tư riêng.

- [ ] M30 — iOS Foundation
- [ ] M31 — iOS Renderer
- [ ] M32 — iOS Intelligence
- [ ] M33 — iOS Features
- [ ] M34 — iOS Release
- [ ] M35 — Maintenance
