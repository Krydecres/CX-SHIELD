// ignore_for_file: avoid_web_libraries_in_flutter, deprecated_member_use
import 'dart:html' as html;
import 'dart:typed_data';

Future<void> savePrintFile(List<int> bytes, String filename, String mimeType) async {
  final url = html.Url.createObjectUrlFromBlob(html.Blob([Uint8List.fromList(bytes)], mimeType));
  html.AnchorElement(href: url)
    ..download = filename
    ..click();
  html.Url.revokeObjectUrl(url);
}
