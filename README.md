# KivBoard

[English](README.en.md)

KivBoard là dự án bàn phím ưu tiên tiếng Việt, phát triển Android trước. APK debug đăng ký KivBoard làm bàn phím hệ thống; không có màn hình mở từ launcher. Bản hiện tại dành cho kiểm tra trên giả lập.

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

Để thử trên giả lập, cài APK debug, bật KivBoard trong danh sách bàn phím Android, rồi chọn KivBoard từ bộ chọn phương thức nhập. Nhập vào một ứng dụng khác để kiểm tra; mã thử nghiệm M00 không có trong APK mặc định.
