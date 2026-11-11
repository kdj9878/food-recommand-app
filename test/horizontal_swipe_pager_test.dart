import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/widgets/horizontal_swipe_pager.dart';
import 'package:recommend_food_app/widgets/food_hero_card.dart';
import 'package:recommend_food_app/data/mock_foods.dart';

void main() {
  var nextCalls = 0;
  var previousCalls = 0;
  var tapCalls = 0;

  Future<void> showPager(WidgetTester tester) async {
    nextCalls = previousCalls = tapCalls = 0;
    await tester.pumpWidget(
      MaterialApp(
        home: Center(
          child: SizedBox(
            width: 300,
            height: 400,
            child: HorizontalSwipePager(
              current: const ColoredBox(
                key: ValueKey('current'),
                color: Colors.red,
              ),
              previous: const ColoredBox(
                key: ValueKey('previous'),
                color: Colors.green,
              ),
              next: const ColoredBox(key: ValueKey('next'), color: Colors.blue),
              onNext: () => nextCalls++,
              onPrevious: () => previousCalls++,
              onTap: () => tapCalls++,
            ),
          ),
        ),
      ),
    );
  }

  testWidgets('정지 상태에서 양옆 미리보기 노출과 중앙 카드 강조', (tester) async {
    await showPager(tester);
    final viewport = tester.getRect(find.byType(HorizontalSwipePager));
    final current = tester.getRect(find.byKey(const ValueKey('current')));
    for (final name in ['previous', 'next']) {
      final side = tester.getRect(find.byKey(ValueKey(name)));
      expect(side.overlaps(viewport), isTrue);
      expect(side.height, lessThan(current.height));
      expect(side.width, lessThan(current.width));
    }
    expect(current.center, viewport.center);
    expect(current.width, closeTo(viewport.width * 0.88, 0.1));
  });

  for (final width in [270.0, 340.0, 380.0, 750.0]) {
    testWidgets('중앙 카드 확대 후 양옆 사진만 노출하고 텍스트는 화면 밖 유지 ($width)', (tester) async {
      await tester.pumpWidget(
        MaterialApp(
          home: Center(
            child: SizedBox(
              width: width,
              height: 550,
              child: HorizontalSwipePager(
                current: FoodHeroCard(food: mockFoods[1]),
                previous: FoodHeroCard(
                  key: const ValueKey('previousPreview'),
                  food: mockFoods[0],
                ),
                next: FoodHeroCard(
                  key: const ValueKey('nextPreview'),
                  food: mockFoods[2],
                ),
                onPrevious: () {},
                onNext: () {},
                onTap: () {},
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      final viewport = tester.getRect(find.byType(HorizontalSwipePager));
      for (final name in ['previousPreview', 'nextPreview']) {
        final side = find.byKey(ValueKey(name));
        final visible = tester.getRect(side).intersect(viewport);
        expect(visible.width, greaterThan(0));
        expect(visible.width, lessThanOrEqualTo(12.01));
        final labels = find.descendant(of: side, matching: find.byType(Text));
        expect(labels, findsWidgets);
        for (var index = 0; index < labels.evaluate().length; index++) {
          expect(
            tester.getRect(labels.at(index)).overlaps(viewport),
            isFalse,
          );
        }
      }
    });
  }

  for (final next in [false, true]) {
    testWidgets('양옆 미리보기를 누르면 중앙으로 이동하고 상세 탭 미실행 ($next)', (tester) async {
      await showPager(tester);
      final viewport = tester.getRect(find.byType(HorizontalSwipePager));
      await tester.tapAt(
        Offset(
          next ? viewport.right - 5 : viewport.left + 5,
          viewport.center.dy,
        ),
      );
      await tester.pumpAndSettle();
      expect(nextCalls, next ? 1 : 0);
      expect(previousCalls, next ? 0 : 1);
      expect(tapCalls, 0);
    });
  }

  for (final direction in [-1.0, 1.0]) {
    testWidgets('드래그 중 인접 페이지 노출 및 느린 전환 ($direction)', (tester) async {
      await showPager(tester);
      final origin = tester.getCenter(find.byKey(const ValueKey('current')));
      final neighbor = find.byKey(
        ValueKey(direction < 0 ? 'next' : 'previous'),
      );
      final oldNeighborSize = tester.getRect(neighbor).size;
      final pageDistance = (tester.getCenter(neighbor).dx - origin.dx).abs();
      final gesture = await tester.startGesture(
        tester.getCenter(find.byType(HorizontalSwipePager)),
      );
      await gesture.moveBy(Offset(direction * 25, 0));
      await tester.pump();
      await gesture.moveBy(Offset(direction * 100, 0));
      await tester.pump(const Duration(seconds: 2));

      final currentX = tester
          .getCenter(find.byKey(const ValueKey('current')))
          .dx;
      final neighborX = tester.getCenter(neighbor).dx;
      expect(currentX - origin.dx, closeTo(direction * 100, 0.1));
      expect((neighborX - currentX).abs(), closeTo(pageDistance, 0.1));
      expect(
        tester.getRect(neighbor).width,
        greaterThan(oldNeighborSize.width),
      );
      expect(nextCalls + previousCalls, 0);

      await gesture.up();
      await tester.pump();
      expect(nextCalls + previousCalls, 0);
      await tester.pumpAndSettle();
      expect(nextCalls, direction < 0 ? 1 : 0);
      expect(previousCalls, direction > 0 ? 1 : 0);
      expect(tapCalls, 0);
      expect(tester.getCenter(find.byKey(const ValueKey('current'))), origin);
      expect(neighbor, findsOneWidget);
    });
  }

  testWidgets('짧은 드래그는 복귀하고 탭은 별도 실행', (tester) async {
    await showPager(tester);
    final origin = tester.getTopLeft(find.byKey(const ValueKey('current')));
    final gesture = await tester.startGesture(
      tester.getCenter(find.byType(HorizontalSwipePager)),
    );
    await gesture.moveBy(const Offset(-25, 0));
    await gesture.moveBy(const Offset(-40, 0));
    await tester.pump(const Duration(seconds: 2));
    await gesture.up();
    await tester.pumpAndSettle();
    expect(nextCalls + previousCalls + tapCalls, 0);
    expect(tester.getTopLeft(find.byKey(const ValueKey('current'))), origin);
    await tester.tap(find.byType(HorizontalSwipePager));
    expect(tapCalls, 1);
  });

  testWidgets('충분히 드래그해도 포인터 취소 시 복귀', (tester) async {
    await showPager(tester);
    final gesture = await tester.startGesture(
      tester.getCenter(find.byType(HorizontalSwipePager)),
    );
    await gesture.moveBy(const Offset(25, 0));
    await gesture.moveBy(const Offset(120, 0));
    await tester.pump();
    await gesture.cancel();
    await tester.pumpAndSettle();
    expect(nextCalls + previousCalls + tapCalls, 0);
    expect(find.byKey(const ValueKey('previous')), findsOneWidget);
  });

  for (final direction in [-1.0, 1.0]) {
    testWidgets('짧고 빠른 스와이프 전환 및 애니메이션 중 입력 무시 ($direction)', (tester) async {
      await showPager(tester);
      await tester.fling(
        find.byType(HorizontalSwipePager),
        Offset(direction * 60, 0),
        1200,
      );
      await tester.pump();
      await tester.tap(find.byType(HorizontalSwipePager));
      await tester.pumpAndSettle();
      expect(nextCalls, direction < 0 ? 1 : 0);
      expect(previousCalls, direction > 0 ? 1 : 0);
      expect(tapCalls, 0);
    });
  }

  testWidgets('손가락을 반대로 돌리면 현재 위치 기준으로 이전 페이지 선택', (tester) async {
    await showPager(tester);
    final gesture = await tester.startGesture(
      tester.getCenter(find.byType(HorizontalSwipePager)),
    );
    await gesture.moveBy(const Offset(-25, 0));
    await gesture.moveBy(const Offset(-100, 0));
    await tester.pump();
    expect(find.byKey(const ValueKey('next')), findsOneWidget);
    await gesture.moveBy(const Offset(220, 0));
    await tester.pump(const Duration(seconds: 2));
    expect(find.byKey(const ValueKey('next')), findsOneWidget);
    expect(find.byKey(const ValueKey('previous')), findsOneWidget);
    await gesture.up();
    await tester.pumpAndSettle();
    expect(previousCalls, 1);
    expect(nextCalls, 0);
  });

  testWidgets('전환 도중 화면 제거 시 콜백 실행 방지', (tester) async {
    await showPager(tester);
    await tester.fling(
      find.byType(HorizontalSwipePager),
      const Offset(-100, 0),
      1200,
    );
    await tester.pumpWidget(const SizedBox.shrink());
    await tester.pumpAndSettle();
    expect(nextCalls + previousCalls, 0);
    expect(tester.takeException(), isNull);
  });
}
