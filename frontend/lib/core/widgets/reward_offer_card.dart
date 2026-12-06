import 'package:flutter/material.dart';

import '../models/reward_offer_model.dart';

class RewardOfferCard extends StatelessWidget {
  const RewardOfferCard({super.key, required this.offer, this.onViewVoucher});

  final RewardOffer offer;
  final VoidCallback? onViewVoucher;

  @override
  Widget build(BuildContext context) {
    return Card(
      color: const Color(0xFFFFFBEB),
      child: Padding(
        padding: const EdgeInsets.all(18),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            const Row(
              children: [
                Icon(Icons.card_giftcard_rounded, color: Color(0xFFB45309)),
                SizedBox(width: 8),
                Expanded(
                  child: Text(
                    'Quà tri ân đã được cấp',
                    style: TextStyle(
                      fontWeight: FontWeight.w700,
                      color: Color(0xFF92400E),
                    ),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 10),
            Text(
              offer.description,
              style: const TextStyle(color: Color(0xFF374151)),
            ),
            const SizedBox(height: 12),
            SelectableText(
              'Mã quà: ${offer.voucherCode}',
              style: const TextStyle(
                fontSize: 17,
                fontWeight: FontWeight.bold,
                letterSpacing: 1.2,
              ),
            ),
            const SizedBox(height: 6),
            const Text(
              'Quà dành cho mọi khách hoàn thành khảo sát, không phụ thuộc số sao hay đánh giá Google.',
              style: TextStyle(fontSize: 12, color: Color(0xFF6B7280)),
            ),
            if (offer.conditions != null &&
                offer.conditions!.trim().isNotEmpty) ...[
              const SizedBox(height: 8),
              Text(
                'Điều kiện: ${offer.conditions}',
                style: const TextStyle(fontSize: 12),
              ),
            ],
            if (offer.expiresAt != null) ...[
              const SizedBox(height: 4),
              Text(
                'Hạn dùng: ${_formatDate(offer.expiresAt!)}',
                style: const TextStyle(fontSize: 12, color: Color(0xFF6B7280)),
              ),
            ],
            if (onViewVoucher != null) ...[
              const SizedBox(height: 12),
              SizedBox(
                width: double.infinity,
                child: OutlinedButton.icon(
                  onPressed: onViewVoucher,
                  icon: const Icon(Icons.qr_code_2_rounded),
                  label: const Text('Mở voucher (M2-02)'),
                ),
              ),
            ],
          ],
        ),
      ),
    );
  }

  static String _formatDate(String value) {
    final date = DateTime.tryParse(value)?.toLocal();
    if (date == null) return value;
    return '${date.day.toString().padLeft(2, '0')}/${date.month.toString().padLeft(2, '0')}/${date.year}';
  }
}
