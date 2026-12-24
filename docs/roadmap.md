# Lộ trình KivBoard

[English](roadmap.en.md)

KivBoard ưu tiên nhập tiếng Việt và tập trung phát hành Android trước. Rust core xử lý logic nhập liệu; Android quản lý tích hợp hệ điều hành, vòng đời bàn phím và hiển thị. Các lựa chọn có chi phí thay đổi lớn vẫn cần được kiểm chứng ở M00.

**Kiểm tra M15–M20 tại `541877a` (15/12/2026).** Build APK debug, Android Lint, 5 unit test Android và bộ test Rust đều qua. Đã thử trong ứng dụng soạn thảo riêng trên giả lập Android 15 x86_64 (440 × 900, KVM và SwiftShader), không gặp lại lỗi SurfaceControl khi mở bảng emoji từng thấy trên Android 9 tại `ae8051e2`. Android 9 không có nhận dạng giọng nói trên thiết bị.

**Việc tiếp theo: ký AAB ứng viên M29 bằng upload key để đưa lên Google Play Internal testing.** Người dùng xác nhận APK Beta `2febe35` đạt lượt kiểm tra chung trên PKU110: gõ và sửa Việt/Anh trong hai ứng dụng, thêm và xóa bàn phím, chèn emoji liên tiếp, chỉnh chiều cao và khe phím khi xoay ngang. APK thử có sẵn Telex; gói phát hành vẫn tải Telex qua Google Play.

ID giữ nguyên để tham chiếu. M01 có thể làm song song với M00 vì chỉ dựng các điểm vào build; các milestone trong từng giai đoạn không nhất thiết chạy theo số thứ tự. Ghi rõ phần đã kiểm chứng và các ngoại lệ nghiệm thu.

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
- [x] M11 — Adaptive Hitbox: học độ lệch ngang trong phiên, chỉ dịch biên chung giữa phím chữ tối đa 12%. Giả lập xác nhận vùng sát biên đổi sau khi hiệu chỉnh; trường mật khẩu giữ vùng gốc. Với tiếng Anh và tiếng Việt, vùng sát mép xét thêm chữ thường đi tiếp theo.
- [x] M12 — Autocorrection: mặc định tắt. Giả lập đối chiếu `hlelo` khi bật và tắt. Từ M26, Space hoặc Enter chỉ sửa lỗi đảo hai chữ liền nhau hoặc thừa/thiếu một chữ lặp khi có ứng viên đứng đầu duy nhất trong từ điển đang dùng.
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
- [x] M21 — Neural LM: thử mô hình dự đoán từ tiếp theo với embedding 8 chiều, 30 vòng huấn luyện, 3 lần khởi tạo và cùng dữ liệu mẫu của dự án với mô hình đếm từ/cặp từ. Trên 32 câu M26 không dùng để huấn luyện, top-1/top-3 tiếng Anh là 17/20 trên 96 lượt với mô hình đếm, so với 13–14/13–16 với mô hình neural. Tiếng Việt là 0/0 trên 95 lượt với mô hình đếm và 0–1/0–1 với mô hình neural. Từ điển chỉ bao phủ 28/96 đích tiếng Anh và 22/95 đích tiếng Việt. Giữ mô hình đếm vì ứng viên không cải thiện chất lượng ổn định; không tích hợp, không đổi xử lý ô riêng tư và không đo hiệu năng Android cho ứng viên đã loại.
- [x] M22 — Additional Features: vuốt ngang trên Space di chuyển con trỏ; chạm vẫn chèn đúng một dấu cách. Trình soạn thảo Android 15 đi qua `ắ` và `👩‍💻` theo cụm; thả tay không chèn ký tự, kể cả ở cuối văn bản. Tắt thao tác vuốt trong ô riêng tư và khi tìm emoji; bàn phím không đọc văn bản để di chuyển. Tính năng bổ sung khác cần phạm vi riêng.
- [x] M23 — Accessibility: trên giả lập Android 15, rộng 320 dp, chọn di chuyển sang trái từ menu Actions của TalkBack 15 từng giữ con trỏ ở vị trí 2 vì trình soạn thảo chỉ nhận sự kiện nhả phím. Sau khi trì hoãn gửi phím để menu kịp đóng, cử chỉ TalkBack đưa con trỏ trong `XY` đi 2 → 1 → 2. Cử chỉ vuốt duyệt qua `q` đến `p` đúng thứ tự và đi hai chiều qua dấu phẩy, Space và dấu chấm; kích hoạt Space chèn đúng một dấu cách. API trợ năng mở cài đặt bằng thao tác nhấn giữ phím đổi ngôn ngữ và ô mật khẩu không cung cấp thao tác di chuyển. Hàng 10 chữ vẫn có vùng chạm ngang khoảng 31–32 dp.
- [x] M24 — Security: APK chỉ yêu cầu quyền mic, không có quyền Internet; dịch vụ IME yêu cầu `BIND_INPUT_METHOD`. Quy tắc đóng gói loại SharedPreferences khỏi sao lưu và chuyển thiết bị. Bản `acdb7be` dán nguyên văn `Việt 👩‍💻`, bỏ qua clipboard nhạy cảm và URI, đồng thời vô hiệu hóa Paste/Mic trong ô mật khẩu. Bản ứng viên đã qua kiểm tra quyền mic trên giả lập. Kiểm tra chuyển dữ liệu giữa hai máy thật không còn là tiêu chí nghiệm thu; hành vi này chưa được xác minh.
  - Từ 24/12/2026, APK có quyền Internet cho GIF và dịch. Cả hai mặc định tắt. Kết quả M24 ở trên thuộc về bản cũ.
- [x] M25 — Performance: Android 15/API 35 x86_64, debug `5793109` có đo tạm, từ nhả `q` trong Telex tới ngay trước `setComposingText`: p50/p95 25/43 ms với 60 lần gõ giãn nhịp (bỏ lần đầu), PSS khoảng 49 MiB; 31/66 ms ở 6 lần gõ đầu trên 6 tiến trình mới, trong 10 lần thử. Không dùng lượt bơm nhanh vì chỉ nhận 84/101 lần. Phép đo cũ đến lúc trình soạn thảo nhận thay đổi là 29/45 ms (100 mẫu, nền `2738eed`). Chốt mốc theo kết quả giả lập, gồm lượt gõ nhanh trên bản ứng viên bên dưới. Lần thử Samsung RTL dừng trước khi bật được KivBoard; chưa có số đo hay ngân sách hiệu năng ARM64.
- [x] M26 — Typing Quality: Android 15 gõ `tieengs vieetj` thành `tiếng việt`; Rust Telex khớp 8/8 câu Việt. Autocorrect hẹp hơn giữ nguyên 13 mẫu từng bị đổi sai và vẫn sửa `hlelo`, `helo`, `helllo`. Lượt 32 câu mới tìm ra `gói` → `gió`; sau khi chặn đảo cặp nguyên âm có dấu, không còn đổi nhầm trên 111 âm tiết Việt và 112 từ Anh trong tập này. Lỗi đảo chữ tổng hợp sửa được 134/160 mẫu Việt và 334/334 mẫu Anh; xóa chữ bất kỳ chỉ sửa được 0/134 và 19/326, có một lần sửa nhầm tiếng Anh. Người dùng xác nhận Telex và autocorrect đều chạy trên PKU110 với APK thử `afb6de8`. Autocorrect vẫn mặc định tắt; M28 tiếp tục đánh giá trên nhiều máy và dữ liệu gõ thực tế hơn.
- [x] M27 — Android Alpha: người dùng xác nhận gõ và sửa tiếng Việt và tiếng Anh trong hai ứng dụng trên PKU110. Lượt kiểm tra ô mật khẩu trước đó xác nhận xóa từng ký tự và quay lại gõ Telex bình thường. Đã xác nhận cài và bật IME trên máy thật qua Samsung Remote Test Lab.
  - [x] Giữ Space để di chuyển con trỏ: bàn phím ẩn nhãn phím khi vào chế độ bàn rê; hỗ trợ kéo ngang, kéo dọc và giữ sát mép để đi xa. Giả lập Android 15 đã kiểm tra kéo bốn hướng, đi về đầu dòng và chạm Space vẫn chèn một dấu cách. Người dùng xác nhận thao tác kéo con trỏ đã ổn trên PKU110 với APK thử `e79aa47`.
  - [x] Giữ phím xóa ⌫: giả lập Android 15 xác nhận xóa lặp và chuyển sang xóa theo từ trong ô thường. Trên PKU110, người dùng đã thử giữ ⌫ trong ô thường và xác nhận ô mật khẩu chỉ xóa từng ký tự, sau đó quay lại ô thường gõ Telex bình thường.
- [x] M28 — Android Beta: chủ dự án chấp nhận kết quả trên PKU110 cùng lượt kiểm tra một phần trên Samsung để chốt mốc. Lượt kiểm tra đầy đủ trên phiên bản Android thứ hai và đánh giá bổ sung từ điển bằng dữ liệu gõ thực tế không còn chặn M28; hai phần này chưa được xác minh đầy đủ.
  - Samsung Remote Test Lab (16/12/2026): APK Beta `2febe35` cài thành công trên Galaxy Tab S12 Ultra 5G (`SM-X946B-VN2`, Android 17). Đã chọn KivBoard làm bàn phím mặc định, gõ được chữ trong Chrome và chuyển từ English sang Telex. Phiên kết thúc trước khi xác nhận chuỗi Telex gõ đúng, autocorrect hoặc luồng trong ứng dụng thứ hai.
  - [x] Ngôn ngữ: cài đặt cho phép thêm hoặc bỏ bàn phím khỏi vòng chuyển của phím 🌐 và giữ ít nhất một bàn phím. Ngoài Anh và Telex, có Español (QWERTY), Français (AZERTY) và Deutsch (QWERTZ) với trang ký tự có dấu. Autocorrect vẫn chỉ hỗ trợ Anh và Việt. Người dùng xác nhận thêm và xóa bàn phím trên PKU110.
  - [x] Emoji: APK Beta dùng dữ liệu offline Emojibase/Unicode CLDR với 3.963 mục, gồm 1.923 emoji gốc và 2.040 biến thể. Bảng chọn có chín nhóm, tìm kiếm Việt/Anh và nhấn giữ để chọn màu da. Dùng hình mặc định Android vì chưa xác minh quyền phân phối hình iPhone; chỉ hiện glyph máy hỗ trợ và chèn ký tự Unicode. Android 15 giả lập đã kiểm tra mở nhóm, tìm kiếm và chèn `👍🏽`; người dùng xác nhận chèn emoji liên tiếp trên PKU110.
- [ ] M29 — Google Play: dùng AAB ký bằng upload key và để [Play App Signing](https://support.google.com/googleplay/android-developer/answer/7384423) ký APK phân phối. Kiểm tra cài mới từ Internal testing và nâng cấp từ một bản Play có `versionCode` thấp hơn. Hoàn tất M24–M28, hồ sơ cửa hàng, chính sách quyền riêng tư và biểu mẫu Data safety trước Production. Nếu tài khoản cá nhân tạo sau 13/11/2023, [Closed testing](https://support.google.com/googleplay/android-developer/answer/14151465) cần ít nhất 12 người tham gia liên tục 14 ngày trước khi xin quyền Production.

Khi kiểm tra trên máy thật, ghi lại bản build, mẫu máy, phiên bản Android, ứng dụng soạn thảo, kết quả và lỗi còn lại. Không dùng kết quả giả lập thay cho cổng Alpha hoặc Beta.

**Kiểm tra bản ứng viên `dcc644f` (16/12/2026).** M24: Local Transport trên Android 15 từ chối sao lưu. Từ chối quyền mic qua hộp thoại Android vẫn gõ được. Sau khi cấp quyền, bộ nhận dạng offline `en-US` mở mic trong ô thường và đóng mic khi chuyển sang ô mật khẩu. Chạm mic trong ô mật khẩu không mở phiên mới. Giả lập thiếu gói `vi-VN`, nên lần này không xác minh kết quả nhận dạng tiếng Việt.

**Lần thử Smart Switch (ngoài phạm vi M24).** Trên Samsung Remote Test Lab, Galaxy S26 FE mở được màn hình chờ ghép qua Wi-Fi Direct, còn Galaxy Tab S12 Ultra không mở được Smart Switch sau khi đồng ý tải. Hai máy chưa ghép và không có lượt chuyển dữ liệu.

M25–M26: trên giả lập Android 15 x86_64, chuỗi nhanh `qp` lặp 50 lần nhận đúng 100/100 ký tự theo thứ tự trong 4,464 giây gửi thao tác. Đây không phải phép đo độ trễ từng phím. Trình soạn thảo nhận `việt wash hello ` với Telex, phím đổi ngôn ngữ và autocorrect. Chưa có số đo ARM64 hoặc dữ liệu gõ và phản hồi từ người dùng Beta.

M27–M29: đã cài APK release ký khóa thử và chọn KivBoard mặc định trên Galaxy Tab S12 Ultra (`SM-X940_KR4`, Android 17) qua Samsung Remote Test Lab. Chrome hiển thị KivBoard; chưa xác nhận kết quả gõ/sửa trên máy thật. APK/AAB `0.1.0` chưa ký đều chứa `arm64-v8a` và `x86_64`; APK và các phân đoạn ELF đạt căn chỉnh 16 KiB. Bản ký khóa thử cài mới được trên giả lập Android 15. Chưa thiết lập Play App Signing hoặc tải AAB lên Play Console.

**Kiểm tra trước khi tải lên M29 (`7feaf00`).** AAB `0.1.0` (`versionCode` 1) chưa ký qua `bundletool validate`. Hai ABI vẫn đạt căn chỉnh 16 KiB. Trên giả lập Android 15, cài sạch APK tách từ AAB bằng khóa thử; `Add New Keyboard` thêm được Telex qua chế độ local testing của bundletool. Lượt này mô phỏng giao gói theo yêu cầu, chưa xác minh tải gói từ Google Play, Play App Signing hay nâng cấp qua Internal testing.

## iOS và bảo trì

Hoãn toàn bộ thử nghiệm và phát triển iOS đến sau M29 (Android Release). Khi bắt đầu M30, kiểm chứng khả năng tái dùng Rust core và giới hạn của keyboard extension. Phát hành iOS có cổng chất lượng và quyền riêng tư riêng.

- [ ] M30 — iOS Foundation
- [ ] M31 — iOS Renderer
- [ ] M32 — iOS Intelligence
- [ ] M33 — iOS Features
- [ ] M34 — iOS Release
- [ ] M35 — Maintenance
