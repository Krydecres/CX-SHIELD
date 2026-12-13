// ignore_for_file: deprecated_member_use, avoid_web_libraries_in_flutter
import 'dart:html' as html;
import 'dart:ui_web' as ui_web;

import 'package:flutter/material.dart';

/// Trình phát `<audio controls>` nhúng trên Flutter Web (HtmlElementView).
class VoiceAudioPlayer extends StatelessWidget {
  const VoiceAudioPlayer({super.key, required this.url});

  final String url;

  static final Set<String> _registeredViewTypes = <String>{};

  String get _viewType =>
      'cxshield-voice-audio-${url.hashCode.abs().toString()}';

  void _registerViewFactory() {
    if (_registeredViewTypes.contains(_viewType)) return;
    _registeredViewTypes.add(_viewType);
    ui_web.platformViewRegistry.registerViewFactory(_viewType, (viewId) {
      final audio = html.AudioElement()
        ..src = url
        ..controls = true;
      audio.style.width = '100%';
      audio.style.height = '100%';
      return audio;
    });
  }

  @override
  Widget build(BuildContext context) {
    _registerViewFactory();
    return SizedBox(
      height: 54,
      width: double.infinity,
      child: HtmlElementView(viewType: _viewType),
    );
  }
}
