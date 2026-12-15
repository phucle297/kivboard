# Lộ trình KivBoard

[English](roadmap.en.md)

KivBoard ưu tiên nhập tiếng Việt và tập trung phát hành Android trước. Rust core xử lý logic nhập liệu; Android quản lý tích hợp hệ điều hành, vòng đời bàn phím và hiển thị. Các lựa chọn có chi phí thay đổi lớn vẫn cần được kiểm chứng ở M00.

**Kiểm tra M15–M20 tại `541877a` (15/12/2026).** Build APK debug, Android Lint, 5 unit test Android và bộ test Rust đều qua. Đã thử trong ứng dụng soạn thảo riêng trên giả lập Android 15 x86_64 (440 × 900, KVM và SwiftShader), không gặp lại lỗi SurfaceControl khi mở bảng emoji từng thấy trên Android 9 tại `ae8051e2`. Android 9 không có nhận dạng giọng nói trên thiết bị.

**Việc tiếp theo: M22.** Triển khai kéo phím Space để di chuyển con trỏ. M21 cần ngân sách độ trễ và bộ nhớ từ M25 trước khi chọn mô hình.

ID giữ nguyên để tham chiếu. M01 có thể làm song song với M00 vì chỉ dựng các điểm vào build; các milestone trong từng giai đoạn không nhất thiết chạy theo số thứ tự. Chỉ đánh dấu hoàn thành khi có kết quả kiểm chứng phù hợp.

## Nền tảng và luồng nhập tiếng Việt

Kết thúc giai đoạn khi có thể bật bàn phím trên Android, nhập/sửa/xóa và commit văn bản tiếng Việt trong ứng dụng khác, với các ca bố cục và composing text được kiểm tra.

- [x] M00 — Research: [cầu nối Rust và IME](m00-android-ime.md) đã qua phép thử Unicode và trường mật khẩu trên emulator Android 15. [Kết quả nghiên cứu](m00-android-research.md) ghi nguồn dữ liệu ứng viên, điều kiện phân phối, Telex, ranh giới dữ liệu nhạy cảm và cách đo. Không cần cài lên máy thật ở mốc này.
- [x] M01 — Repository Foundation: đã build và kiểm tra chữ ký APK debug, chạy Android Lint từ Gradle Wrapper và chạy `cargo test --workspace --locked` tại máy dev. Repo có hai job GitLab CI tương ứng. Chưa có test hành vi hay bàn phím để bật ở mốc này.
- [x] M02 — Shared Core: [hợp đồng nhập liệu](m02-shared-core.md) đã qua test Rust và vòng gọi Kotlin → Rust → trình soạn trên emulator Android 15. Probe không có trong APK mặc định.
- [x] M03 — Layout Engine: Rust chia vùng bàn phím thành các hàng với độ rộng phím theo trọng số. Test kiểm tra hai kích thước, biên chung thuộc phím bên phải/bên dưới, và biên ngoài không chọn phím.
- [x] M04 — Android IME: giả lập Android 15 đã bật và chọn KivBoard, nhập và xóa trong trình soạn riêng, commit bằng dấu cách và kết thúc đoạn soạn khi đổi trường hoặc đóng bàn phím.
- [x] M05 — Renderer: các nút Android dùng cùng vùng phím do Rust tính để hiển thị và nhận chạm, với phản hồi khi nhấn. Đã kiểm tra trên giả lập Android 15.
- [x] M06 — Responsive Modes: xoay ngang không che trình soạn bằng chế độ toàn màn hình. Kiểm tra hiển thị và chạm sát biên ở 320×640, 640×320 và 420×520 trên giả lập.
- [x] M07 — Vietnamese: [Telex](m07-telex.md) đã qua test dấu thanh, chữ có dấu và Unicode tổ hợp. Giả lập Android 15 đã nhập, xóa và commit `tiếng việt`; trường mật khẩu nhận phím nguyên văn.

## Chất lượng gõ

Kết thúc giai đoạn khi tập đo cố định cho thấy cải thiện so với bàn phím cơ sở, và người dùng có thể tắt sửa lỗi hoặc học từ nội dung nhập.

- [x] M08 — English & Multilingual: nút VI/EN chốt từ đang soạn rồi đổi giữa Telex và nhập nguyên văn. Kiểm tra cả hai chế độ trên giả lập Android 15.
- [x] M09 — Dictionary & LM: [bộ dữ liệu khởi đầu](m09-language-model.md) tạo từ điển và mô hình đếm từ/cặp từ tiếng Việt và tiếng Anh chạy offline.
- [x] M10 — Spatial Touch: Rust xếp hạng phím lân cận theo khoảng cách chuẩn hóa và giữ kết quả khi bố cục đổi tỷ lệ.
- [x] M11 — Adaptive Hitbox: học độ lệch ngang trong phiên, chỉ dịch biên chung giữa phím chữ tối đa 12%. Giả lập xác nhận vùng sát biên đổi sau khi hiệu chỉnh; trường mật khẩu giữ vùng gốc.
- [x] M12 — Autocorrection: mặc định tắt. Khi bật, Space hoặc Enter sửa lỗi cách một thao tác nếu có ứng viên đứng đầu duy nhất trong từ điển đang dùng. Giả lập đối chiếu `hlelo` khi bật và tắt; tập từ hiện chỉ đủ cho thử nghiệm.
- [x] M13 — Personalization: chủ động bật mới học, tối đa 128 từ đã có trong từ điển mỗi ngôn ngữ. Dữ liệu chỉ ở trên máy và bỏ qua trường nhạy cảm; người dùng có thể xóa hoặc tắt để xóa. Giả lập kiểm tra ưu tiên từ đã học và kết quả sau khi xóa.
- [x] M14 — Glide Typing: bản thử nghiệm offline chỉ cho EN, mặc định tắt. Bật **English glide typing** trong cài đặt bàn phím, rồi vuốt qua tâm các phím chữ. Rust so đường vuốt với từ điển khởi đầu, bỏ qua đường không khớp hoặc hòa điểm và thêm dấu cách khi chốt từ. Giả lập kiểm tra `hello`, chạm phím, đường vuốt không khớp và chế độ VI. Chưa đo độ chính xác trên tập gõ thực tế.

Đo chất lượng từ M07; M09 dùng dữ liệu đã duyệt giấy phép, M11 dùng tín hiệu từ M10, M12 dùng từ điển và tập đo. M13 cần mặc định riêng tư và không học trong trường nhạy cảm; M14 dựa trên layout engine và mô hình ngôn ngữ.

## Tính năng và cổng phát hành Android

Tính năng thử nghiệm không chặn bản phát hành nếu nằm ngoài phạm vi đã chốt. M23–M26 tổng hợp bằng chứng cho bản phát hành; chúng bắt đầu sớm và chạy song song với các milestone tính năng.

- [x] M15 — Layout Editor: mục **Letter layout** trong cài đặt cho phép sắp xếp 26 chữ cái trên ba hàng, lưu trên máy và khôi phục QWERTY. Các phím chức năng giữ nguyên. Giả lập đã kiểm tra từ chối chữ trùng, gõ bằng phím đổi vị trí, giữ bố cục sau khi mở lại và khôi phục mặc định.
- [x] M16 — Voice: Mic dùng dịch vụ trên thiết bị từ Android 12 cho `vi-VN`/`en-US`. Từ Android 13, yêu cầu tải gói trong cài đặt KivBoard rồi xác nhận **Download** nếu Android hỏi. Giả lập Android 15 đã thử cấp/từ chối quyền mic, không chèn chữ trễ khi hủy hoặc chuyển sang ô mật khẩu, và vẫn gõ được khi thiếu gói. Khi tắt mạng, bản `bb6623b` chèn đúng một lần từng mẫu qua mic ảo: EN `The weather is nice today` và hai bản ghi giọng người từ Lingua Libre, [anh hùng ca](https://commons.wikimedia.org/wiki/File:LL-Q9199_(vie)-Jessica_Nguyen_(Pamputt)-anh_h%C3%B9ng_ca.wav) và [anh em](https://commons.wikimedia.org/wiki/File:LL-Q9199_(vie)-Jessica_Nguyen_(Pamputt)-anh_em.wav). Các mẫu tiếng Việt tổng hợp trước đó trả kết quả rỗng; phép thử này chưa đo độ chính xác trên nhiều giọng hoặc trên máy thật.
- [x] M17 — Clipboard: Paste chỉ đọc khi chạm, tối đa 32.768 đơn vị UTF-16, không lưu lịch sử. Trên Android 9, gõ `vow` rồi dán `Việt 🐱` cho kết quả `vơViệt 🐱`; clipboard có cờ nhạy cảm hoặc chỉ chứa URI không làm thay đổi văn bản. Android 15 dán lại nguyên văn tiếng Việt và emoji ghép, đồng thời vô hiệu hóa Paste trong ô mật khẩu.
- [x] M18 — Emoji & Media: bảng chọn offline có 24 emoji, danh mục, tìm theo từ khóa Việt/Anh và lịch sử trên máy có thể xóa. Nhấn ☺ rồi gõ từ khóa không dấu hoặc chạm tên nhóm để chuyển danh mục. Unit test kiểm tra tìm kiếm cả hai ngôn ngữ. Android 15 chèn `😀` và `👩🏽‍💻` mà vẫn giữ `vơ` đang soạn, tìm `cat` ra `🐱`, lưu emoji vào Recent sau khi bật lưu và vô hiệu hóa bảng chọn trong ô mật khẩu. GIF/sticker ngoài phạm vi mốc này.
- [x] M19 — Themes: Android 15 hiển thị đúng Dark mặc định và Light; System theo chế độ sáng/tối của Android khi mở lại bàn phím. Phím `q` sáng lên khi nhấn trong Dark, tối đi trong Light, rồi về màu ban đầu khi thả. Phím bên cạnh không đổi màu.
- [x] M20 — Settings: Giữ VI hoặc EN đều mở cài đặt. Android 15 giữ ngôn ngữ, theme và layout sau khi khởi động lại app. Hủy reset giữ dữ liệu; xác nhận reset trả về VI, QWERTY và Dark, xóa lịch sử emoji và giữ quyền mic. Lịch sử emoji mặc định tắt; tắt sau khi đã lưu xóa dữ liệu, và bật lại không khôi phục emoji cũ.
- [ ] M21 — Neural LM
- [ ] M22 — Additional Features: giữ phím Space rồi kéo ngang để di chuyển con trỏ trái/phải mà không chèn dấu cách. Kiểm tra trên giả lập rằng chạm Space vẫn chèn một dấu cách, thả tay sau khi kéo không chèn thêm ký tự, và di chuyển qua chữ tiếng Việt hoặc emoji ghép không dừng giữa cụm ký tự. Không đọc nội dung trường mật khẩu để tính bước di chuyển.
- [ ] M23 — Accessibility
- [ ] M24 — Security
- [ ] M25 — Performance
- [ ] M26 — Typing Quality
- [ ] M27 — Android Alpha
- [ ] M28 — Android Beta
- [ ] M29 — Android Release

Kiểm tra khả năng truy cập từ renderer, quyền/luồng dữ liệu trước Voice và Clipboard, ngân sách bộ nhớ/độ trễ trước Neural LM. Alpha yêu cầu luồng nhập chính trên thiết bị thật. Beta kiểm tra trên nhiều thiết bị, rà lỗi và chất lượng gõ. Release yêu cầu các cổng M23–M26 đạt tiêu chí đã chốt và gói phát hành được kiểm tra. Các tính năng bổ sung khác ở M22 chỉ triển khai sau khi có phạm vi và tiêu chí riêng.

Kiểm tra nội bộ trên thiết bị thật thuộc giai đoạn phát hành. Chỉ mời người dùng cài thử khi bản cài đã chạy ổn định.

## iOS và bảo trì

Hoãn toàn bộ thử nghiệm và phát triển iOS đến sau M29 (Android Release). Khi bắt đầu M30, kiểm chứng khả năng tái dùng Rust core và giới hạn của keyboard extension. Phát hành iOS có cổng chất lượng và quyền riêng tư riêng.

- [ ] M30 — iOS Foundation
- [ ] M31 — iOS Renderer
- [ ] M32 — iOS Intelligence
- [ ] M33 — iOS Features
- [ ] M34 — iOS Release
- [ ] M35 — Maintenance
