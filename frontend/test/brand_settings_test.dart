import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:cx_shield/core/models/survey_init_model.dart';
import 'package:cx_shield/features/d3_06_brand_settings/brand_settings_models.dart';
import 'package:cx_shield/screens/m1_06_thank_you_screen.dart';

void main() {
  group('BrandSettingsModel', () {
    test('fromJson parses all fields and defaults primaryColor', () {
      final model = BrandSettingsModel.fromJson({
        'businessId': 'biz-1',
        'logoUrl': 'https://cdn.example.com/logo.png',
        'primaryColor': '#BE123C',
        'thankYouMessage': 'Cảm ơn quý khách!',
      });
      expect(model.businessId, 'biz-1');
      expect(model.logoUrl, 'https://cdn.example.com/logo.png');
      expect(model.primaryColor, '#BE123C');
      expect(model.thankYouMessage, 'Cảm ơn quý khách!');
    });
  });

  group('SurveyInitModel', () {
    test('fromJson parses thankYouMessage', () {
      final model = SurveyInitModel.fromJson({
        'sessionId': 's1',
        'qrCode': 'qr1',
        'businessName': 'Test Cafe',
        'branchName': 'Q1',
        'tableOrAreaCode': 'B1',
        'primaryColor': '#0F766E',
        'thankYouMessage': 'Hẹn gặp lại!',
      });
      expect(model.primaryColor, '#0F766E');
      expect(model.thankYouMessage, 'Hẹn gặp lại!');
    });
  });

  group('M106ThankYouScreen', () {
    testWidgets('displays custom thankYouMessage when configured', (tester) async {
      const surveyData = SurveyInitModel(
        sessionId: 's1',
        qrCode: 'qr1',
        businessName: 'Test Cafe',
        branchName: 'Q1',
        tableOrAreaCode: 'B1',
        primaryColor: '#0F766E',
        thankYouMessage: 'Cảm ơn bạn đã ghé Test Cafe!',
      );
      await tester.pumpWidget(const MaterialApp(home: M106ThankYouScreen(surveyData: surveyData)));
      expect(find.text('Cảm ơn bạn đã ghé Test Cafe!'), findsOneWidget);
    });

    testWidgets('displays default thank you message when thankYouMessage is null', (tester) async {
      const surveyData = SurveyInitModel(
        sessionId: 's1',
        qrCode: 'qr1',
        businessName: 'Test Cafe',
        branchName: 'Q1',
        tableOrAreaCode: 'B1',
        primaryColor: '#0F766E',
      );
      await tester.pumpWidget(const MaterialApp(home: M106ThankYouScreen(surveyData: surveyData)));
      expect(find.text('Cảm ơn bạn đã góp ý!'), findsOneWidget);
    });
  });
}
