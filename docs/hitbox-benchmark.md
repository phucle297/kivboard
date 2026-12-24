# Benchmark vùng chạm phím chữ

So với thuật toán một độ lệch ngang ở `bd10e20`, số lần chọn sai phím giảm **18,21%** trên 10 tình huống chính, từ 38.711 xuống 31.660 trong 1.992.050 lượt chạm đủ điều kiện. Lượt kiểm tra với hạt giống khác giảm **17,65%**, từ 37.782 xuống 31.115 trong 1.992.411 lượt. Đây là mô phỏng hình học. Chưa có số đo tốc độ gõ hoặc tỷ lệ lỗi của người dùng thực tế.

So với `0cc9bb0`, số lỗi giảm từ 31.945 xuống 31.660 (0,89%) và từ 31.517 xuống 31.115 (1,28%). Trong lượt đầu, tình huống hai ngón lệch vào trong và xuống dưới giảm 104 lỗi, còn tình huống gõ quanh tâm trên cùng hàng tăng 30 lỗi. Thuật toán dùng độ lệch của từng bên khi có đủ mẫu, tính một ranh giới chung cho hai hàng kề nhau và xét khoảng cách đến tâm phím ở các góc so le.

## Cách chạy từ thư mục gốc

```sh
cargo run --locked --release -p kivboard-core --example hitbox_bench
cargo run --locked --release -p kivboard-core --example hitbox_bench -- 7659234
```

[Mã benchmark](../core/examples/hitbox_bench.rs) chạy cả ba phương án trên cùng điểm chạm. Mỗi tình huống có 2.000 phiên. Chọn đều 26 chữ trên ba hàng QWERTY so le, phím 100 × 140. Độ lệch chuẩn của nhiễu Gaussian là 14–24% chiều ngang và 16% chiều dọc. Khi có lệch hệ thống, mức lệch là 5–17% theo trục tương ứng. Chỉ tính lần chạm rơi vào phím chữ. Từng tình huống tái sử dụng dãy ngẫu nhiên để so sánh cùng mẫu dưới các hướng lệch khác nhau.

- Năm dòng đầu lặp lại benchmark ban đầu, chỉ xét lượt rơi đúng hàng. Hạt giống mặc định là 13200481. Hai ngón lệch vào trong hoặc ra ngoài được mô phỏng theo nửa màn hình chứa phím đích. Khi đổi hướng, độ lệch phải đổi thành trái ở giữa phiên.
- Năm dòng từ `2D/center` đến `2D/rows` tính cả trường hợp lệch sang hàng khác, dùng hạt giống 85531903. Trường hợp hỗn hợp kết hợp lệch vào giữa và lệch xuống. Trường hợp theo hàng cho hàng trên và hàng dưới lệch về phía hàng giữa.
- Tổng chính cộng số lỗi và lượt đủ điều kiện của 10 dòng trên, mỗi phiên 100 lần chạm. Nhóm cùng hàng giảm 15,66% và nhóm hai chiều giảm 20,78%. Tỷ lệ các tình huống trong sử dụng thực tế chưa biết.
- Năm dòng còn lại kiểm tra riêng phiên ngắn (12), phiên dài (400), tải lại cấu hình sau mỗi 20 lần chạm và giả định người gõ xóa ngay mọi phím sai. Hai dòng cuối dùng cùng dữ liệu với `2D/mixed`. Chênh lệch so với dòng đó giúp tách tác động của việc lưu hoặc bỏ mẫu. Hành vi xóa thực tế sẽ khác giả định này.

## Tỷ lệ chọn sai phím

Ba cột đầu sau số lượt là tỷ lệ sai theo %. Hai cột thay đổi là phần trăm tương đối so với thuật toán cũ ở lượt mặc định và lượt kiểm tra thứ hai. Số âm nghĩa là ít lỗi hơn. Hai cột cuối đếm số lần bản mới sửa đúng hoặc đổi nhầm so với vùng tĩnh ở lượt mặc định.

| Tình huống | Lượt | Tĩnh | Cũ | Mới | Thay đổi | Lượt 2 | Sửa đúng | Đổi nhầm |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| center | 199350 | 1.151 | 1.245 | 1.244 | -0.08% | +1.75% | 185 | 370 |
| right | 199028 | 2.316 | 1.726 | 1.566 | -9.29% | -8.70% | 1900 | 406 |
| inward | 199563 | 2.484 | 2.666 | 1.982 | -25.67% | -24.21% | 1611 | 609 |
| outward | 198515 | 2.002 | 2.151 | 1.512 | -29.72% | -30.90% | 1410 | 437 |
| switch | 199044 | 2.336 | 1.948 | 1.908 | -2.06% | -1.16% | 1453 | 601 |
| short/right | 23881 | 2.328 | 2.014 | 2.064 | +2.49% | -0.21% | 89 | 26 |
| short/center | 23925 | 1.099 | 1.191 | 1.191 | +0.00% | +2.34% | 16 | 38 |
| long/inward | 798181 | 2.383 | 2.584 | 1.744 | -32.50% | -32.42% | 7337 | 2240 |
| 2D/center | 199567 | 1.161 | 1.288 | 1.255 | -2.57% | -1.04% | 221 | 409 |
| 2D/down | 199065 | 1.600 | 1.719 | 1.349 | -21.48% | -22.12% | 886 | 386 |
| 2D/up | 198983 | 1.603 | 1.732 | 1.359 | -21.55% | -21.78% | 886 | 401 |
| 2D/mixed | 199292 | 2.969 | 3.187 | 2.144 | -32.75% | -31.27% | 2256 | 612 |
| 2D/rows | 199643 | 1.647 | 1.771 | 1.575 | -11.06% | -10.15% | 606 | 462 |
| 2D/return | 199292 | 2.969 | 3.129 | 2.219 | -29.07% | -28.36% | 2133 | 640 |
| 2D/undo | 199292 | 2.969 | 3.187 | 2.128 | -33.25% | -31.71% | 2287 | 611 |

## Đánh đổi và giới hạn

- Trong phiên ngắn lệch phải, lượt mặc định tăng từ 481 lên 493 lỗi. Lượt thứ hai giảm nhẹ. Khi gõ giữa phím, vùng tĩnh vẫn tốt hơn. Thuật toán chờ năm mẫu trước khi điều chỉnh và tăng dần mức ảnh hưởng đến mười mẫu.
- Mô hình lưu trọng số và độ lệch trung bình sau ít nhất sáu mẫu cho mỗi nhóm, làm tròn đến 0,001 kích thước phím. Nhấn xóa trong 1,5 giây ngay sau lần chạm chữ sẽ khôi phục thống kê trước lần chạm đó.
- Phép thử trong bảng trên bỏ qua chuyển động ngón tay, gõ vuốt, trình soạn thảo Android, từ điển và Telex/VNI. Hạt giống thứ hai kiểm tra biến động ngẫu nhiên trong cùng mô hình mô phỏng. Cần dữ liệu gõ thực để đánh giá mức cải thiện trong sử dụng hằng ngày.

## Thêm xác suất chữ kế tiếp

Khi từ đang gõ đã có ít nhất một chữ và từ điển Anh hoặc Việt đã tải, vùng chạm xét thêm chữ nào hay đi sau hai phím vừa gõ. Xác suất này chỉ có tác dụng ở 12% sát mép. Phần giữa phím luôn cho đúng chữ in trên phím. Mô hình đếm bộ ba phím từ `en.counts` và `vi.counts`, không dùng từ người dùng đã học và không lưu gì thêm. Phím gõ ngay sau khi xóa chỉ xét vị trí chạm.

```sh
cargo run --locked --release -p kivboard-core --example next_letter_bench
cargo run --locked --release -p kivboard-core --example next_letter_bench -- 7659234
```

[Mã benchmark](../core/examples/next_letter_bench.rs) bỏ một phần năm số từ khỏi mô hình và chỉ gõ thử các từ đó, chọn theo tần suất. Cột "Vị trí" là thuật toán ở trên, cột "Có chữ" thêm xác suất chữ. Khi có lệch, hai ngón lệch vào giữa và xuống dưới. Hai cột cuối so với vùng tĩnh.

| Văn bản | Lệch | Lượt | Tĩnh | Vị trí | Có chữ | Thay đổi | Lượt 2 | Sửa đúng | Đổi nhầm |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|
| Tiếng Anh | không | 203711 | 1.231 | 1.278 | 0.851 | -33.4% | -33.1% | 1049 | 275 |
| Tiếng Anh | có | 203540 | 3.124 | 2.230 | 1.613 | -27.6% | -29.1% | 3442 | 367 |
| Telex | không | 203574 | 1.212 | 1.253 | 0.767 | -38.8% | -42.0% | 1142 | 235 |
| Telex | có | 203372 | 3.092 | 2.223 | 1.519 | -31.7% | -32.8% | 3594 | 394 |
| Tiếng Việt không dấu | không | 202029 | 1.111 | 1.188 | 0.854 | -28.1% | -30.4% | 842 | 322 |
| Tiếng Việt không dấu | có | 201721 | 3.037 | 2.282 | 1.715 | -24.9% | -25.6% | 3187 | 520 |
| Chữ ngẫu nhiên | không | 203579 | 1.148 | 1.228 | 1.435 | +16.8% | +18.9% | 395 | 979 |
| Chữ ngẫu nhiên | có | 203296 | 2.994 | 2.248 | 2.491 | +10.8% | +11.7% | 2356 | 1334 |

- Dòng chữ ngẫu nhiên mô phỏng trường hợp xấu như mã hoặc tên lạ. Tỷ lệ sai tăng khoảng 0,2 điểm phần trăm.
- Phép thử giả định các chữ trước đó đã đúng và phím dấu Telex nằm cuối từ. Kết quả thực tế có thể thấp hơn.
