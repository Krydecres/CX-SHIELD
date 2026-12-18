import 'dart:typed_data';

import 'excel_downloader_stub.dart'
    if (dart.library.html) 'excel_downloader_web.dart' as impl;

Future<bool> saveExcelFile(Uint8List bytes, String filename) =>
    impl.saveExcelFile(bytes, filename);
