# Benchmark vùng chạm phím chữ

So với thuật toán một độ lệch ngang ở `bd10e20`, số lần chọn sai phím giảm **18,27%** trên 10 tình huống chính, từ 38.711 xuống 31.638 trong 1.992.050 lượt chạm đủ điều kiện. Lượt kiểm tra với hạt giống khác giảm **17,63%**, từ 37.782 xuống 31.120 trong 1.992.411 lượt. Đây là mô phỏng hình học. Chưa có số đo tốc độ gõ hoặc tỷ lệ lỗi của người dùng thực tế.

So với bản ngay trước lần sửa này (`0cc9bb0`), số lỗi giảm từ 31.945 xuống 31.638 (0,96%) và từ 31.517 xuống 31.120 (1,26%). Trong lượt đầu, tình huống hai ngón lệch vào trong và xuống dưới giảm 102 lỗi, còn tình huống gõ quanh tâm trên cùng hàng tăng 28 lỗi. Thuật toán dùng độ lệch của từng bên khi có đủ mẫu, tính một ranh giới chung cho hai hàng kề nhau và xét khoảng cách đến tâm phím ở các góc so le.

## Cách chạy từ thư mục gốc

```sh
cargo run --locked --release -p kivboard-core --example hitbox_bench
cargo run --locked --release -p kivboard-core --example hitbox_bench -- 7659234
```

[Mã benchmark](../core/examples/hitbox_bench.rs) chạy cả ba phương án trên cùng điểm chạm. Mỗi tình huống có 2.000 phiên. Chọn đều 26 chữ trên ba hàng QWERTY so le, phím 100 × 140. Độ lệch chuẩn của nhiễu Gaussian là 14–24% chiều ngang và 16% chiều dọc. Khi có lệch hệ thống, mức lệch là 5–17% theo trục tương ứng. Chỉ tính lần chạm rơi vào phím chữ. Từng tình huống tái sử dụng dãy ngẫu nhiên để so sánh cùng mẫu dưới các hướng lệch khác nhau.

- Năm dòng đầu lặp lại benchmark ban đầu, chỉ xét lượt rơi đúng hàng. Hạt giống mặc định là 13200481. Hai ngón lệch vào trong hoặc ra ngoài được mô phỏng theo nửa màn hình chứa phím đích. Khi đổi hướng, độ lệch phải đổi thành trái ở giữa phiên.
- Năm dòng từ `2D/center` đến `2D/rows` tính cả trường hợp lệch sang hàng khác, dùng hạt giống 85531903. Trường hợp hỗn hợp kết hợp lệch vào giữa và lệch xuống. Trường hợp theo hàng cho hàng trên và hàng dưới lệch về phía hàng giữa.
- Tổng chính cộng số lỗi và lượt đủ điều kiện của 10 dòng trên, mỗi phiên 100 lần chạm. Nhóm cùng hàng giảm 15,80% và nhóm hai chiều giảm 20,75%. Tỷ lệ các tình huống trong sử dụng thực tế chưa biết.
- Năm dòng còn lại kiểm tra riêng phiên ngắn (12), phiên dài (400), tải lại cấu hình sau mỗi 20 lần chạm và giả định người gõ xóa ngay mọi phím sai. Hai dòng cuối dùng cùng dữ liệu với `2D/mixed`. Chênh lệch so với dòng đó giúp tách tác động của việc lưu hoặc bỏ mẫu. Hành vi xóa thực tế sẽ khác giả định này.

## Tỷ lệ chọn sai phím

Ba cột đầu sau số lượt là tỷ lệ sai theo %. Hai cột thay đổi là phần trăm tương đối so với thuật toán cũ ở lượt mặc định và lượt kiểm tra thứ hai. Số âm nghĩa là ít lỗi hơn. Hai cột cuối đếm số lần bản mới sửa đúng hoặc đổi nhầm so với vùng tĩnh ở lượt mặc định.

| Tình huống | Lượt | Tĩnh | Cũ | Mới | Thay đổi | Lượt 2 | Sửa đúng | Đổi nhầm |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| center | 199350 | 1.151 | 1.245 | 1.243 | -0.16% | +1.53% | 185 | 368 |
| right | 199028 | 2.316 | 1.726 | 1.562 | -9.49% | -8.82% | 1901 | 400 |
| inward | 199563 | 2.484 | 2.666 | 1.979 | -25.77% | -24.29% | 1612 | 605 |
| outward | 198515 | 2.002 | 2.151 | 1.510 | -29.81% | -31.00% | 1411 | 434 |
| switch | 199044 | 2.336 | 1.948 | 1.904 | -2.29% | -1.40% | 1454 | 593 |
| short/right | 23881 | 2.328 | 2.014 | 2.064 | +2.49% | -0.42% | 89 | 26 |
| short/center | 23925 | 1.099 | 1.191 | 1.191 | +0.00% | +1.95% | 16 | 38 |
| long/inward | 798181 | 2.383 | 2.584 | 1.743 | -32.57% | -32.56% | 7338 | 2227 |
| 2D/center | 199567 | 1.161 | 1.288 | 1.250 | -2.96% | -1.20% | 220 | 398 |
| 2D/down | 199065 | 1.600 | 1.719 | 1.351 | -21.37% | -21.76% | 882 | 386 |
| 2D/up | 198983 | 1.603 | 1.732 | 1.359 | -21.53% | -21.63% | 881 | 397 |
| 2D/mixed | 199292 | 2.969 | 3.187 | 2.145 | -32.71% | -31.25% | 2248 | 606 |
| 2D/rows | 199643 | 1.647 | 1.771 | 1.579 | -10.83% | -9.67% | 592 | 456 |
| 2D/return | 199292 | 2.969 | 3.129 | 2.222 | -28.99% | -28.44% | 2123 | 635 |
| 2D/undo | 199292 | 2.969 | 3.187 | 2.130 | -33.19% | -31.73% | 2278 | 606 |

## Đánh đổi và giới hạn

- Trong phiên ngắn lệch phải, lượt mặc định tăng từ 481 lên 493 lỗi. Lượt thứ hai giảm nhẹ. Khi gõ giữa phím, vùng tĩnh vẫn tốt hơn. Thuật toán chờ năm mẫu trước khi điều chỉnh và tăng dần mức ảnh hưởng đến mười mẫu.
- Mô hình lưu trọng số và độ lệch trung bình sau ít nhất sáu mẫu cho mỗi nhóm, làm tròn đến 0,001 kích thước phím. Nhấn xóa trong 1,5 giây ngay sau lần chạm chữ sẽ khôi phục thống kê trước lần chạm đó.
- Phép thử Rust bỏ qua chuyển động ngón tay, gõ vuốt, trình soạn thảo Android, từ điển và Telex/VNI. Hạt giống thứ hai kiểm tra biến động ngẫu nhiên trong cùng mô hình mô phỏng. Cần dữ liệu gõ thực để đánh giá mức cải thiện trong sử dụng hằng ngày.
