import 'package:flutter/material.dart';

/// Placeholder ngoài Flutter Web (test VM / mobile): hiển thị URL bản ghi âm.
/// Trên Flutter Web, widget cùng tên trong voice_audio_player_web.dart dùng
/// HtmlElementView với thẻ `<audio controls>` thật.
class VoiceAudioPlayer extends StatelessWidget {
  const VoiceAudioPlayer({super.key, required this.url});

  final String url;

  @override
  Widget build(BuildContext context) => Container(
        height: 52,
        padding: const EdgeInsets.symmetric(horizontal: 12),
        decoration: BoxDecoration(
          color: const Color(0xFFF3F4F6),
          borderRadius: BorderRadius.circular(10),
          border: Border.all(color: const Color(0xFFE5E7EB)),
        ),
        child: Row(
          children: [
            const Icon(Icons.audiotrack_rounded, size: 20, color: Color(0xFF2563EB)),
            const SizedBox(width: 8),
            Expanded(
              child: Text(
                url.isEmpty ? 'Bản ghi âm (preview)' : url,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: const TextStyle(fontSize: 12),
              ),
            ),
          ],
        ),
      );
}
