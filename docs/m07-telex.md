# M07: Gõ tiếng Việt bằng Telex

[English](m07-telex.en.md) · [Lộ trình](roadmap.md)

KivBoard dùng Telex mặc định trong trường văn bản thường. Thử `tieengs`, dấu cách, `vieetj` để gõ `tiếng việt`. Bấm **Backspace** để xóa ký tự cuối đang soạn; bấm **Space** hoặc **Enter** để chốt từ. Trường mật khẩu và các trường không cho phép soạn nhận phím nguyên văn.

| Phím | Kết quả |
| --- | --- |
| `s`, `f`, `r`, `x`, `j` | Sắc, huyền, hỏi, ngã, nặng. |
| `aa`, `aw`, `ee`, `oo`, `ow`, `uw`, `uow`, `dd` | `â`, `ă`, `ê`, `ô`, `ơ`, `ư`, `ươ`, `đ`. |
| `z` khi từ có dấu | Bỏ dấu, ví dụ `ddaaufz` → `dau`. |
| Lặp lại phím dấu | Gỡ dấu đó và nhập phím nguyên văn, ví dụ `mass` → `mas`. |

Rust xử lý đoạn đang soạn dưới dạng Unicode NFC. Test với `cargo test --workspace --locked` kiểm tra dấu thanh, dấu chữ, vị trí dấu khi gõ sớm hoặc muộn, và văn bản Unicode dạng tổ hợp. Trên giả lập Android 15, đã kiểm tra gõ `tiếng việt`, xóa rồi nhập lại `t`, chốt bằng dấu cách và nhập `as` nguyên văn ở trường mật khẩu thử.

M07 hỗ trợ chữ thường trên bố cục hiện tại. Từ M08, nút **VI/EN** chuyển giữa Telex và nhập tiếng Anh nguyên văn. Bàn phím chốt từ đang soạn trước khi đổi chế độ và nhớ lựa chọn trên thiết bị.
