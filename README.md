# KivBoard

[English](README.en.md)

KivBoard là dự án bàn phím ưu tiên tiếng Việt, phát triển Android trước. Repo đang ở giai đoạn nền tảng: có thể build APK debug, nhưng APK chưa đăng ký bàn phím hệ thống và không có màn hình mở từ launcher.

- [`android/app/`](android/app/) chứa ứng dụng Android (Kotlin), nơi sẽ tích hợp IME và giao diện bàn phím.
- [`core/`](core/) là Rust crate cho logic nhập liệu dùng chung. Crate hiện build độc lập; chưa được nhúng vào Android hay iOS.
- [Lộ trình](docs/roadmap.md) theo dõi milestone và các cổng kiểm chứng.
- [Thử nghiệm M00](docs/m00-android-ime.md) có cách build một APK debug riêng để thử Rust và Android IME.

## Build và kiểm tra

Cần JDK 17, Android SDK Platform 36, Build-Tools 35.0.0 và Rust 1.93 trở lên. Đặt `JAVA_HOME` và `ANDROID_HOME` trỏ đến JDK và SDK. Dùng Gradle Wrapper ở gốc repo, không cần cài Gradle riêng.

```sh
./gradlew :android:app:assembleDebug :android:app:lintDebug :android:app:testDebugUnitTest
cargo test --workspace --locked
```

Trên Windows, dùng `gradlew.bat` thay cho `./gradlew`. APK debug nằm ở `android/app/build/outputs/apk/debug/app-debug.apk`. GitLab CI chạy hai nhóm lệnh trên; chưa có job phát hành.
