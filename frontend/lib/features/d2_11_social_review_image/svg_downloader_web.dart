import 'dart:html' as html;
import 'dart:convert';

void downloadSvg(String svg, String filename) {
  final blob = html.Blob([utf8.encode(svg)], 'image/svg+xml;charset=utf-8');
  final url = html.Url.createObjectUrlFromBlob(blob);
  html.AnchorElement(href: url)..download = filename..click();
  html.Url.revokeObjectUrl(url);
}
