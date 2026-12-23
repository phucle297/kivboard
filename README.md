# KivBoard

[English](README.en.md)

**[Tải APK Android mới nhất](https://github.com/phucle297/kivboard/releases/latest/download/KivBoard-release.apk)** · [Các bản phát hành](https://github.com/phucle297/kivboard/releases)

Mở `KivBoard-release.apk` trên Android 8.0 trở lên (arm64-v8a hoặc x86_64) để cài cả tiếng Việt và tiếng Anh. Nếu đang dùng bản debug có chữ ký khác, hãy sao lưu dữ liệu cần giữ trước khi gỡ bản cũ.

KivBoard là dự án bàn phím ưu tiên tiếng Việt, phát triển Android trước. APK debug đăng ký KivBoard làm bàn phím hệ thống và có màn hình cài đặt. Để cài trực tiếp cả tiếng Việt và tiếng Anh trong một APK, chạy `./gradlew -Pstandalone :android:app:assembleDebug`. Bản mặc định vẫn tách gói tiếng Việt để phân phối qua Play.

- [`android/app/`](android/app/) chứa IME và giao diện; [`android/native/`](android/native/) nối Android với Rust qua JNI.
- [`core/`](core/) chứa logic nhập liệu và tính vị trí phím dùng chung.
- [Lộ trình](docs/roadmap.md) theo dõi milestone và các cổng kiểm chứng.
- [Thử nghiệm M00](docs/m00-android-ime.md) có cách build một APK debug riêng để thử Rust và Android IME.

## Build và kiểm tra

Cần JDK 17, Android SDK Platform 36, Build-Tools 35.0.0, NDK 28.2.13676358 và Rust 1.93 trở lên qua `rustup`. Đặt `JAVA_HOME` và `ANDROID_HOME` trỏ đến JDK và SDK. Dùng Gradle Wrapper ở gốc repo, không cần cài Gradle riêng.

```sh
rustup target add x86_64-linux-android aarch64-linux-android
./gradlew :android:app:assembleDebug :android:app:lintDebug :android:app:testDebugUnitTest
cargo test --workspace --locked
```

Trên Windows, dùng `gradlew.bat` thay cho `./gradlew`. APK debug nằm ở `android/app/build/outputs/apk/debug/app-debug.apk`. GitLab CI chạy hai nhóm lệnh trên; chưa có job phát hành.

Mỗi lần push lên `main`, [Android release APK](https://github.com/phucle297/kivboard/actions/workflows/android-release.yml) build một APK release gộp tiếng Việt và tiếng Anh. Mở lần chạy thành công và tải `KivBoard-release-<SHA>` trong mục **Artifacts** trong vòng 30 ngày. Workflow chỉ tải APK lên sau khi xác minh chữ ký và đối chiếu chứng chỉ. Các secret bắt buộc gồm `ANDROID_KEYSTORE_BASE64` (PKCS12), `ANDROID_KEYSTORE_PASSWORD` (dùng chung cho khóa và keystore) và `ANDROID_KEY_ALIAS`.

Để thử trên giả lập, cài APK debug, bật KivBoard trong danh sách bàn phím Android, rồi chọn KivBoard từ bộ chọn phương thức nhập. Nhập vào một ứng dụng khác để kiểm tra; mã thử nghiệm M00 không có trong APK mặc định.

## Dùng thử M16–M20

Bật **Keyboard → Hiện hàng phím số** để thêm `1–0` phía trên hàng chữ. Tùy chọn này mặc định tắt.

Trong **Typing**, bật **Gõ VNI với hàng số** để dùng phím số khi bàn phím tiếng Việt đang hoạt động. Ví dụ, `tie61ng` → `tiếng`. Mặc định dùng Telex, với `w` → `ư`, `W` → `Ư`, `ww` → `w` và `duawf` → `dừa`.

Ở chế độ VI, bàn phím ưu tiên Telex khi bạn gõ dấu ngay sau nguyên âm, kể cả khi chuỗi phím trùng với một từ tiếng Anh. Ví dụ, `his` → `hí`, `His` → `Hí`, `thee` → `thê`, `how` → `hơ` và `howr` → `hở`. Gõ lặp phím vừa dùng để lấy lại chữ gốc, như `hiss` → `his`, `theee` → `thee` hoặc `howw` → `how`.

Khi bật cả tiếng Việt và tiếng Anh, **Giữ từ tiếng Anh khi gõ Telex** có thể khôi phục chữ gốc khi bạn gõ tiếp thành từ tiếng Anh như `history` hoặc khi kết quả khó là một âm tiết tiếng Việt. Ví dụ, khi gõ `wuwa`, bạn sẽ thấy lần lượt `ư` → `ưu` → `wuw` → `wuwa`.

Vào **Gõ tắt**, nhập mỗi dòng một mục như `dc=địa chỉ`, rồi gõ `dc` và nhấn cách trong ô văn bản thường. Nhấn xóa ngay sau dấu cách để hoàn tác việc mở rộng hoặc tự sửa. Để xóa nhanh một từ, bật **Vuốt phím xóa sang trái để xóa một từ**. Trong **Keyboard**, chọn bàn phím một tay ở màn hình dọc hoặc đổi thứ tự các nút trên thanh công cụ.

Chạm nhanh **Shift** hai lần để khóa chữ hoa. Khi có gạch dưới mũi tên, chạm Shift một lần để tắt khóa. Giữ **Space** đến khi chữ trên phím ẩn đi rồi rê ngón tay để di chuyển con trỏ. Nhấc tay để tiếp tục gõ. Chạm nhanh Space vẫn chèn một khoảng trắng.

Vào **Keyboard → Bố cục chữ**, chạm vào hình xem trước rồi nhấn **Áp dụng**. Có 8 lựa chọn gồm QWERTY, Dvorak, Colemak, Colemak-DH (ANSI), Canary (so le), Workman, AZERTY và QWERTZ. Chọn **Theo ngôn ngữ** để tự đổi bố cục khi chuyển ngôn ngữ, hoặc **Tùy chỉnh** để tự xếp chữ.

Trên Dvorak, hàng trên bắt đầu bằng `'`, `,`, `.` và hai phím Q, Z nằm hai bên Space. Colemak, Colemak-DH, Canary và Workman có thêm `;` ở cuối hàng trên. Nhấn **Shift** để gõ `"`, `<`, `>` hoặc `:` trên các phím này. Các trang ký hiệu **123** và **#+=** giữ nguyên.

Trên điện thoại ở chế độ dọc toàn chiều rộng, nhấn giữ phím dấu chấm để gõ dấu phẩy. Bạn cũng có thể chạm **123** rồi chọn dấu phẩy. Dấu bằng nằm ở trang **#+=**.

Chạm biểu tượng quả địa cầu để đổi VI/EN; giữ để mở cài đặt. Chạm **123** để nhập số và ký hiệu, hoặc **Shift** để viết hoa chữ tiếp theo. Trong ô văn bản thông thường, nhấn biểu tượng mic sau khi cấp quyền và cài gói giọng nói trên thiết bị (Android 12+). Nhấn × để hủy. Chạm mặt cười để mở bảng emoji. Chạm **ABC** ở dưới bên trái để quay lại bàn phím chữ hoặc mic ở dưới bên phải để đọc chính tả. Chọn nhóm ở hàng dưới hoặc nhấn **Tìm kiếm** và gõ `lap trinh`. Giữ emoji có hỗ trợ màu da để chọn biến thể. Muốn lưu tối đa 16 emoji gần đây, bật tùy chọn trong cài đặt. Mic và emoji bị vô hiệu hóa trong trường riêng tư.

Dark, Light và System áp dụng cho cả bàn phím và màn hình cài đặt. Trong **Màu nhấn**, chọn xanh nước biển (mặc định), tím, hồng, cam, vàng, xanh lá hoặc xám. Chọn **Thêm màu** để nhập mã HEX hoặc kéo các thanh RGB. Giữ một màu tùy chỉnh để sửa hoặc xóa. Bảng màu giữ 5 màu được lưu gần nhất. Chiều cao mặc định mới hiển thị 100%, tương đương 90% chiều cao hàng phím trước đây. Cỡ phím mặc định là 4/5. Chọn 5/5 để các phím sát nhau hơn. Trong ô địa chỉ email, bàn phím giữ chữ thường sau dấu chấm. Bạn vẫn có thể nhấn Shift để viết hoa.

Chạm biểu tượng **Bảng nhớ tạm** trên thanh công cụ rồi bật lịch sử để chọn nhanh văn bản đã sao chép. Nếu đang thấy gợi ý từ, chạm mũi tên bên trái để mở công cụ. Chạm một mục để dán, chạm thùng rác để xóa mục đó hoặc chọn **Xóa hết**. Tắt lịch sử cũng xóa các mục đã lưu trong KivBoard.

Lịch sử mặc định tắt. Khi bật, KivBoard lưu trên thiết bị tối đa 20 đoạn văn bản, mỗi đoạn tối đa 4.096 ký tự, kể cả khi bàn phím đang ẩn và dịch vụ vẫn chạy. Chạm biểu tượng ghim để giữ mục ở đầu danh sách. Mục không ghim quá một giờ sẽ bị loại khi dịch vụ chạy. Xóa hết hoặc tắt lịch sử cũng xóa các mục đã ghim. KivBoard bỏ qua nội dung được ứng dụng đánh dấu nhạy cảm khi lưu lịch sử. Trong ô mật khẩu, bạn vẫn có thể chọn mục đã lưu hoặc nhấn **Dán nội dung vừa sao chép** ngay cả khi lịch sử đang tắt. Các ứng dụng có thể không đánh dấu dữ liệu nhạy cảm.

Bàn phím tự điều chỉnh vùng chạm gần cạnh giữa các phím chữ, tối đa 12% theo mỗi chiều. Tâm phím luôn giữ nguyên. Khi bạn nhấn xóa ngay sau khi gõ, bàn phím bỏ mẫu chạm vừa học. Chế độ dọc, ngang, chia đôi, một tay trái và một tay phải có thống kê riêng. KivBoard chỉ lưu trên máy trọng số mẫu và độ lệch trung bình đã làm tròn của từng vùng, không lưu chuỗi phím hay tọa độ từng lần chạm cho tính năng này. Ô mật khẩu và ô yêu cầu không cá nhân hóa luôn dùng vùng chạm gốc.

Đặt lại cài đặt sẽ xóa bố cục tùy chỉnh, thống kê vùng chạm, từ đã học, lịch sử sao chép và emoji gần đây sau khi xác nhận. Quyền micro do Android quản lý riêng.
