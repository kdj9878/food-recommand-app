import 'dart:async';

import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/services/food_image_preloader.dart';

void main() {
  test('현재 이미지 완료 후 다음 두 개만 순서대로 준비', () async {
    final requests = <String>[];
    final responses = <Completer<void>>[];
    final queue = FoodImagePreloader(
      loadImage: (url) {
        requests.add(url);
        final response = Completer<void>();
        responses.add(response);
        return response.future;
      },
    );

    queue.update(urls: ['a', 'b', 'c', 'd'], currentIndex: 0);
    expect(requests, ['a']);
    responses[0].complete();
    await _flush();
    expect(requests, ['a', 'b']);
    responses[1].complete();
    await _flush();
    expect(requests, ['a', 'b', 'c']);
    responses[2].complete();
    await _flush();
    expect(requests, ['a', 'b', 'c']);
    queue.dispose();
  });

  test('빠른 이동 중 대기 요청은 최신 현재 음식 우선으로 교체', () async {
    final requests = <String>[];
    final first = Completer<void>();
    final queue = FoodImagePreloader(
      loadImage: (url) async {
        requests.add(url);
        if (url == 'a') await first.future;
      },
    );
    final urls = ['a', 'b', 'c', 'd', 'e', 'f'];
    queue.update(urls: urls, currentIndex: 0);
    queue.update(urls: urls, currentIndex: 1);
    queue.update(urls: urls, currentIndex: 3);
    first.complete();
    await _flush();
    expect(requests, ['a', 'd', 'e', 'f']);
    queue.dispose();
  });

  test('같은 목록과 겹치는 범위는 실행 중·완료 요청을 중복하지 않음', () async {
    final requests = <String>[];
    final first = Completer<void>();
    final queue = FoodImagePreloader(
      loadImage: (url) async {
        requests.add(url);
        if (url == 'a') await first.future;
      },
    );
    final urls = ['a', 'b', 'c', 'd'];
    queue.update(urls: urls, currentIndex: 0);
    queue.update(urls: urls, currentIndex: 0);
    first.complete();
    await _flush();
    queue.update(urls: urls, currentIndex: 0);
    queue.update(urls: urls, currentIndex: 1);
    await _flush();
    expect(requests, ['a', 'b', 'c', 'd']);
    queue.dispose();
  });

  test('목록을 다시 받으면 이전 대기 이미지는 요청하지 않음', () async {
    final requests = <String>[];
    final first = Completer<void>();
    final queue = FoodImagePreloader(
      loadImage: (url) async {
        requests.add(url);
        if (url == 'old') await first.future;
      },
    );
    queue.update(urls: ['old', 'unused'], currentIndex: 0);
    queue.update(urls: [], currentIndex: 0);
    queue.update(urls: ['new'], currentIndex: 0);
    first.complete();
    await _flush();
    expect(requests, ['old', 'new']);
    queue.dispose();
  });

  test('실패 후 다음 이미지 진행·같은 범위 중복 실패 방지·재진입 재시도', () async {
    final requests = <String>[];
    final queue = FoodImagePreloader(
      loadImage: (url) {
        requests.add(url);
        if (url == 'bad') throw StateError('network unavailable');
        return Future.value();
      },
    );
    queue.update(urls: ['bad', 'ok'], currentIndex: 0);
    await _flush();
    queue.update(urls: ['bad', 'ok'], currentIndex: 0);
    await _flush();
    expect(requests, ['bad', 'ok']);
    queue.update(urls: ['other'], currentIndex: 0);
    await _flush();
    queue.update(urls: ['bad', 'ok'], currentIndex: 0);
    await _flush();
    expect(requests, ['bad', 'ok', 'other', 'bad', 'ok']);
    queue.dispose();
  });

  test('비동기 실패도 전파 없이 다음 이미지 진행', () async {
    final requests = <String>[];
    final queue = FoodImagePreloader(
      loadImage: (url) async {
        requests.add(url);
        if (url == 'bad') throw StateError('404');
      },
    );
    queue.update(urls: ['bad', 'ok'], currentIndex: 0);
    await _flush();
    expect(requests, ['bad', 'ok']);
    queue.dispose();
  });

  test('빈 URL·중복 URL 제외 및 목록 끝 범위 제한', () async {
    final requests = <String>[];
    final queue = FoodImagePreloader(
      loadImage: (url) async {
        requests.add(url);
      },
    );
    queue.update(urls: ['', 'a', 'a', 'b'], currentIndex: 0);
    await _flush();
    expect(requests, ['a']);
    queue.update(urls: ['', 'a', 'a', 'b'], currentIndex: 3);
    await _flush();
    expect(requests, ['a', 'b']);
    queue.dispose();
  });

  for (final index in [-1, 0, 2]) {
    test('빈 목록 또는 범위 밖 위치 $index 에서는 요청 없음', () async {
      final requests = <String>[];
      final queue = FoodImagePreloader(
        loadImage: (url) async {
          requests.add(url);
        },
      );
      queue.update(urls: index == 0 ? [] : ['a'], currentIndex: index);
      await _flush();
      expect(requests, isEmpty);
      queue.dispose();
    });
  }

  test('로딩 상태로 바뀌면 진행 중 요청 이후 추가 요청 없음', () async {
    final requests = <String>[];
    final first = Completer<void>();
    final queue = FoodImagePreloader(
      loadImage: (url) {
        requests.add(url);
        return first.future;
      },
    );
    queue.update(urls: ['a', 'b'], currentIndex: 0);
    queue.update(urls: [], currentIndex: 0);
    first.complete();
    await _flush();
    expect(requests, ['a']);
    queue.dispose();
  });

  test('화면 종료 후 진행 중 요청이 끝나도 후속 요청·update 무시', () async {
    final requests = <String>[];
    final first = Completer<void>();
    final queue = FoodImagePreloader(
      loadImage: (url) {
        requests.add(url);
        return first.future;
      },
    );
    queue.update(urls: ['a', 'b'], currentIndex: 0);
    queue.dispose();
    queue.update(urls: ['new'], currentIndex: 0);
    first.complete();
    await _flush();
    expect(requests, ['a']);
  });
}

Future<void> _flush() => Future<void>.delayed(Duration.zero);
