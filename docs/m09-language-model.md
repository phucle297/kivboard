# M09: Từ điển và mô hình ngôn ngữ

[English](m09-language-model.en.md) · [Lộ trình](roadmap.md)

KivBoard có mô hình đếm từ và cặp từ chạy offline, tách tiếng Anh và tiếng Việt. Mỗi bộ được tạo từ câu mẫu viết cho dự án trong `core/data/`, phiên bản theo Git. Bộ tiếng Việt đếm theo tiếng cách nhau bằng dấu cách. Rust chuẩn hóa chữ thường và NFC; khi chưa thấy cặp từ, điểm quay về tần suất của từ đơn.

Đây là dữ liệu khởi đầu để kiểm tra hành vi. Dự án chưa phân phối dữ liệu ESDB hoặc Wiktionary và chưa có số đo độ phủ cho phát hành. Khi bổ sung nguồn bên ngoài, áp dụng [điều kiện M00](m00-android-research.md#nguồn-từ-điển-cho-m09).
