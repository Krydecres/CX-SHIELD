import 'dart:typed_data';

/// SCRUM-549: lưu ảnh voucher chỉ khả dụng trên Flutter Web; nền tảng khác báo không hỗ trợ.
Future<bool> saveVoucherImagePng(Uint8List bytes, String filename) async => false;
