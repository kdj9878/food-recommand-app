import 'dart:io';
import 'dart:ui' as ui;

import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/widgets/horizontal_swipe_pager.dart';

void main() {
  testWidgets('캐러셀 양옆 카드와 드래그 중 다음 카드의 실제 화면 노출', (tester) async {
    const boundaryKey = ValueKey('carouselPreview');
    Widget card(Color color, String name) => ClipRRect(
      borderRadius: BorderRadius.circular(28),
      child: ColoredBox(
        color: color,
        child: Center(
          child: Text(
            name,
            style: const TextStyle(color: Colors.white, fontSize: 24),
          ),
        ),
      ),
    );
    await tester.pumpWidget(
      MaterialApp(
        home: Center(
          child: RepaintBoundary(
            key: boundaryKey,
            child: SizedBox(
              width: 360,
              height: 500,
              child: HorizontalSwipePager(
                current: card(Colors.red, '현재 음식'),
                previous: card(Colors.green, '이전 음식'),
                next: card(Colors.blue, '다음 음식'),
                onPrevious: () {},
                onNext: () {},
                onTap: () {},
              ),
            ),
          ),
        ),
      ),
    );

    Future<void> checkFrame(String name, Map<int, Color> samples) async {
      final boundary = tester.renderObject<RenderRepaintBoundary>(
        find.byKey(boundaryKey),
      );
      await tester.runAsync(() async {
        final image = await boundary.toImage();
        try {
          final data = (await image.toByteData(
            format: ui.ImageByteFormat.rawRgba,
          ))!;
          for (final sample in samples.entries) {
            final i = (120 * 360 + sample.key) * 4;
            final color = Color.fromARGB(
              data.getUint8(i + 3),
              data.getUint8(i),
              data.getUint8(i + 1),
              data.getUint8(i + 2),
            );
            expect(color.toARGB32(), sample.value.toARGB32());
          }
          if (const bool.fromEnvironment('CAROUSEL_PREVIEW')) {
            final png = (await image.toByteData(
              format: ui.ImageByteFormat.png,
            ))!;
            await File('/private/tmp/food-carousel-$name.png').writeAsBytes(
              png.buffer.asUint8List(png.offsetInBytes, png.lengthInBytes),
            );
          }
        } finally {
          image.dispose();
        }
      });
    }

    await checkFrame('rest', {
      5: Colors.green,
      180: Colors.red,
      354: Colors.blue,
    });
    final gesture = await tester.startGesture(
      tester.getCenter(find.byType(HorizontalSwipePager)),
    );
    await gesture.moveBy(const Offset(-25, 0));
    await gesture.moveBy(const Offset(-140, 0));
    await tester.pump();
    await checkFrame('drag', {5: Colors.red, 354: Colors.blue});
    await gesture.cancel();
    await tester.pumpAndSettle();
    await checkFrame('returned', {
      5: Colors.green,
      180: Colors.red,
      354: Colors.blue,
    });
  });
}
