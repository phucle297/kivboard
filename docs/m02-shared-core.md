# M02: Hợp đồng nhập liệu

[English](m02-shared-core.en.md) · [Lộ trình](roadmap.md)

Kotlin sở hữu phiên nhập, phân loại trường và gọi `InputConnection`. Rust không giữ trạng thái. Mỗi lần gọi chỉ nhận sự kiện phím và đoạn đang soạn do bàn phím sở hữu. Rust không đọc nội dung xung quanh con trỏ, không chuẩn hóa Unicode và không trả offset.

| Sự kiện | Hành động Rust trả về |
| --- | --- |
| `InsertText(text)` với chuỗi khác rỗng | `SetComposition` với toàn bộ đoạn đang soạn sau khi nối `text`. |
| `Commit` khi có đoạn đang soạn | `CommitComposition` với nguyên đoạn đó. |
| Chèn chuỗi rỗng hoặc commit khi chưa soạn | Không có hành động. |

Kotlin chỉ cập nhật bản sao của đoạn đang soạn khi trình soạn chấp nhận hành động và bỏ bản sao khi đổi phiên nhập. Bridge JNI này chỉ dùng để thử nghiệm. Cách xử lý Backspace, phím hệ thống và phiên nhập của bàn phím thật thuộc các mốc sau.

## Kiểm tra trên Android 15

Chạy `cargo test --workspace --locked`, sau đó [build và cài probe](m00-android-ime.md#build-và-cài) lên emulator x86_64. Bắt đầu với **Ordinary text** trống; sau mỗi bước bấm **Inspect ordinary text**:

| Bước | Kết quả mong đợi |
| --- | --- |
| **Compose** | `Tiếng`, phạm vi UTF-16 `0..7`. |
| **Replace** | `Tiếng Việt 🚀`, phạm vi `0..15`. Rust nối phần mới vào đoạn nhận từ Kotlin; Android thay toàn bộ đoạn đang soạn. |
| **Commit** | Chuỗi giữ nguyên, phạm vi `-1..-1`, không nhân đôi. |
| **Compose** rồi chuyển sang **Password (dummy only)** | Trường mật khẩu vẫn trống và cả ba nút bị khóa. Quay lại trường thường, **Commit** vẫn bị khóa cho tới lần **Compose** tiếp theo. |

Cả bốn bước đều đạt trên emulator API 35 x86_64. Phép thử đối chiếu chính xác chuỗi Unicode và phạm vi UTF-16, đồng thời xác nhận nút **Commit** không chèn lại đoạn soạn sau khi đổi trường. Không cần dùng điện thoại thật cho mốc này.
