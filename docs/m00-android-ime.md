# M00: Cầu nối Rust và Android IME

[English](m00-android-ime.en.md) · [Lộ trình](roadmap.md)

Các bước kiểm tra và kết quả M00 dưới đây áp dụng cho revision `0a15885`. Probe trên nhánh hiện tại dùng [hợp đồng M02](m02-shared-core.md); lệnh build và cài vẫn giữ nguyên.

Thử nghiệm kiểm tra đường đi `Rust → JNI → Kotlin → InputConnection → EditText`. Rust chỉ nhận số thứ tự và trả chuỗi mẫu; không nhận nội dung hay metadata của trường nhập. IME gọi `setComposingText` và `commitText` từ Kotlin. APK thử có ID `com.kivboard.android.m00`, chỉ bật với cấu hình debug riêng và không có trong APK mặc định hay bản release.

## Build và cài

Trên Linux x86_64, dùng bộ công cụ trong [README](../README.md), thêm `rustup`, Android Platform-Tools và NDK (`sdkmanager 'ndk;28.2.13676358'`). Dùng `ABI=x86_64` cho emulator hoặc `ABI=arm64-v8a` cho thiết bị ARM64. Chạy từ gốc repo với đúng một thiết bị thử kết nối ADB.

```sh
ABI=x86_64
case "$ABI" in
  x86_64) TARGET=x86_64-linux-android ;;
  arm64-v8a) TARGET=aarch64-linux-android ;;
esac
NDK_BIN="$ANDROID_HOME/ndk/28.2.13676358/toolchains/llvm/prebuilt/linux-x86_64/bin"
rustup target add "$TARGET"
CARGO_TARGET_DIR="$PWD/target/m00" cargo build --locked --release \
  --manifest-path experiments/android-ime/native/Cargo.toml --target "$TARGET" \
  --config "target.$TARGET.linker='$NDK_BIN/${TARGET}26-clang'"
install -D "target/m00/$TARGET/release/libkivboard_m00.so" \
  "target/m00/jniLibs/$ABI/libkivboard_m00.so"
./gradlew -Pm00JniLibs=target/m00/jniLibs :android:app:assembleDebug
adb install -r android/app/build/outputs/apk/debug/app-debug.apk
adb shell ime enable com.kivboard.android.m00/.ProbeIme
adb shell ime set com.kivboard.android.m00/.ProbeIme
adb shell am start -n com.kivboard.android.m00/.ProbeEditor
```

## Kiểm tra trên Android

Chỉ dùng văn bản giả. Trình soạn thử chạy ở tiến trình riêng với IME. Sau mỗi thao tác, bấm **Inspect ordinary text** để đọc phạm vi composing theo mã UTF-16:

| Thao tác | Kết quả mong đợi từ trường trống |
| --- | --- |
| Mở **Ordinary text** và bấm **Compose** | Hiện `Tiếng` với hai dấu tổ hợp, phạm vi `0..7`. |
| Bấm **Replace** | Chuỗi cũ được thay bằng `Tiếng Việt 🚀`, phạm vi `0..13`. Emoji chiếm hai đơn vị UTF-16. |
| Bấm **Commit** | Văn bản giữ nguyên, phạm vi `-1..-1`, không nhân đôi. |
| Bấm **Compose** lần nữa rồi chuyển sang **Password (dummy only)** | Ba nút bị khóa, trường mật khẩu vẫn trống. Khi quay lại trường thường, chỉ **Compose** hoạt động; đoạn soạn cũ không còn span. |

Sau khi thử, gỡ bằng `adb uninstall com.kivboard.android.m00` và chọn lại bàn phím thường dùng nếu cần. Có thể thử thêm một ứng dụng độc lập trên emulator để thấy những khác biệt so với `EditText` mẫu. Theo [lộ trình](roadmap.md), M00 không cần cài lên thiết bị thật. Khi kiểm tra thiết bị thật ở giai đoạn phát hành, ghi revision, model, phiên bản Android, ABI và kết quả từng bước.

## Kết quả Android 15

Emulator API 35 (x86_64) nhận đúng hai chuỗi Unicode và các phạm vi `0..7`, `0..13`, `-1..-1`. Khi chuyển từ đoạn đang soạn sang trường mật khẩu, trường đó vẫn trống sau khi thử bấm cả ba nút. Quay lại trường thường và bấm vị trí nút Commit không chèn lại văn bản cũ. Thư viện ARM64 đã build và đóng gói, chưa chạy trên thiết bị thật.

## Giới hạn và hướng tiếp theo

Đây là cầu nối một chiều cho dữ liệu mẫu, chưa phải hợp đồng nhập liệu. Xem [kết quả nghiên cứu M00](m00-android-research.md) để biết ranh giới Kotlin–Rust, điều kiện phân phối dữ liệu và kịch bản đo. Chưa đo độ trễ trên thiết bị thật.
