import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'dart:ui' as ui;

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/services/food_image_preloader.dart';
import 'package:recommend_food_app/widgets/network_image_view.dart';

const _imageUrl =
    'https://example123.cloudfront.net/assets/images/foods/kimchi-jeon.png';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  tearDown(() {
    debugNetworkImageHttpClientProvider = null;
    PaintingBinding.instance.imageCache.clear();
    PaintingBinding.instance.imageCache.clearLiveImages();
  });

  testWidgets(
    '표시용 WebP URL의 실제 본문을 디코딩',
    (tester) => _withClient(() async {
      const url =
          'https://example123.cloudfront.net/assets/images/foods/webp-v1/kimchi-jeon.webp';
      final bytes = base64Decode(
        'UklGRjwAAABXRUJQVlA4IDAAAADQAQCdASoCAAIAAUAiJaACdLoB+AADsAD+899n/n5nduL+q3/7DP+vMvrzL/sFgAA=',
      );
      final client = _ImageClient(Future.value(_ImageResponse(bytes)));
      debugNetworkImageHttpClientProvider = () => client;
      await tester.pumpWidget(
        const MaterialApp(
          home: NetworkImageView(url: url, semanticLabel: '김치전'),
        ),
      );
      await _waitForImage(tester, url: url);
      expect(tester.widget<RawImage>(find.byType(RawImage)).image!.width, 2);
      expect(client.requests, [Uri.parse(url)]);
      expect(find.byIcon(Icons.restaurant_rounded), findsNothing);
    }),
  );

  testWidgets(
    '다음 음식 사전 로딩 캐시를 실제 이미지 위젯에서 재사용',
    (tester) => _withClient(() async {
      final bytes = await tester.runAsync(
        () => _pngBytes(const Color(0xFFFF0000)),
      );
      final client = _ImageClient(Future.value(_ImageResponse(bytes!)));
      debugNetworkImageHttpClientProvider = () => client;
      await _showImage(tester);
      const next =
          'https://example123.cloudfront.net/assets/images/foods/next.png';
      const third =
          'https://example123.cloudfront.net/assets/images/foods/third.png';
      final completed = Completer<void>();
      final context = tester.element(find.byType(NetworkImageView));
      final queue = FoodImagePreloader(
        loadImage: (url) async {
          await precacheImage(NetworkImage(url), context);
          if (url == third) completed.complete();
        },
      );
      queue.update(urls: [_imageUrl, next, third], currentIndex: 0);
      for (var frame = 0; !completed.isCompleted && frame < 100; frame++) {
        await tester.pump();
        await tester.runAsync(
          () => Future<void>.delayed(const Duration(milliseconds: 10)),
        );
      }
      expect(completed.isCompleted, isTrue);
      await tester.pump();
      expect(client.requests, [
        Uri.parse(_imageUrl),
        Uri.parse(next),
        Uri.parse(third),
      ]);

      await tester.pumpWidget(
        const MaterialApp(
          home: NetworkImageView(url: next, semanticLabel: '다음 음식'),
        ),
      );
      await _waitForImage(tester, url: next);
      expect(client.requests, hasLength(3));
      expect(tester.widget<RawImage>(find.byType(RawImage)).image, isNotNull);
      expect(find.byIcon(Icons.restaurant_rounded), findsNothing);
      queue.dispose();
    }),
  );

  testWidgets(
    'CloudFront 절대 URL 이미지와 접근성 라벨을 표시',
    (tester) => _withClient(() async {
      final bytes = await tester.runAsync(
        () => _pngBytes(const Color(0xFFFF0000)),
      );
      final client = _ImageClient(Future.value(_ImageResponse(bytes!)));
      debugNetworkImageHttpClientProvider = () => client;

      await _showImage(tester);

      expect(client.requests, [Uri.parse(_imageUrl)]);
      final image = tester.widget<RawImage>(find.byType(RawImage));
      expect(image.image, isNotNull);
      expect(image.fit, BoxFit.cover);
      expect(find.bySemanticsLabel('김치전'), findsOneWidget);
      expect(find.byIcon(Icons.restaurant_rounded), findsNothing);
      expect(tester.takeException(), isNull);
    }),
  );

  testWidgets(
    '404 또는 잘못된 이미지 본문이면 오류 플레이스홀더를 표시',
    (tester) => _withClient(() async {
      for (final response in [
        _ImageResponse(const [], statusCode: HttpStatus.notFound),
        _ImageResponse(const [1, 2, 3]),
      ]) {
        await tester.pumpWidget(const SizedBox.shrink());
        PaintingBinding.instance.imageCache.clear();
        debugNetworkImageHttpClientProvider = () =>
            _ImageClient(Future.value(response));

        await _showImage(tester);

        expect(find.byIcon(Icons.restaurant_rounded), findsOneWidget);
        expect(tester.takeException(), isNull);
      }
    }),
  );

  testWidgets(
    '수신 중에는 로딩 표시 후 완료된 이미지를 표시',
    (tester) => _withClient(() async {
      final bytes = await tester.runAsync(
        () => _pngBytes(const Color(0xFFFF0000)),
      );
      final chunks = StreamController<List<int>>();
      final response = _ImageResponse(bytes!, stream: chunks.stream);
      debugNetworkImageHttpClientProvider = () =>
          _ImageClient(Future.value(response));
      await tester.pumpWidget(_view());
      await tester.pump();

      chunks.add(bytes.sublist(0, 8));
      await tester.pump();
      await tester.pump();
      expect(find.byType(CircularProgressIndicator), findsOneWidget);

      chunks.add(bytes.sublist(8));
      unawaited(chunks.close());
      await _waitForImage(tester);

      expect(find.byType(CircularProgressIndicator), findsNothing);
      expect(tester.widget<RawImage>(find.byType(RawImage)).image, isNotNull);
    }),
  );

  testWidgets(
    '같은 URL은 메모리 캐시를 재사용하며 캐시 제거 후 교체 이미지를 조회',
    (tester) => _withClient(() async {
      final red = await tester.runAsync(
        () => _pngBytes(const Color(0xFFFF0000)),
      );
      final blue = await tester.runAsync(
        () => _pngBytes(const Color(0xFF0000FF)),
      );
      final client = _ImageClient(Future.value(_ImageResponse(red!)));
      debugNetworkImageHttpClientProvider = () => client;
      await _showImage(tester);

      await tester.pumpWidget(const SizedBox.shrink());
      client.response = Future.value(_ImageResponse(blue!));
      await _showImage(tester);

      expect(client.requests, hasLength(1));
      final cached = tester.widget<RawImage>(find.byType(RawImage)).image!;
      final cachedPixels = await tester.runAsync(
        () => cached.toByteData(format: ui.ImageByteFormat.rawRgba),
      );
      expect(cachedPixels!.getUint8(0), 255);
      expect(cachedPixels.getUint8(2), 0);

      await tester.pumpWidget(const SizedBox.shrink());
      await const NetworkImage(_imageUrl).evict();
      await _showImage(tester);

      expect(client.requests, hasLength(2));
      final updated = tester.widget<RawImage>(find.byType(RawImage)).image!;
      final pixels = await tester.runAsync(
        () => updated.toByteData(format: ui.ImageByteFormat.rawRgba),
      );
      expect(pixels!.getUint8(0), 0);
      expect(pixels.getUint8(2), 255);
    }),
  );
}

Future<void> _withClient(Future<void> Function() test) async {
  try {
    await test();
  } finally {
    debugNetworkImageHttpClientProvider = null;
  }
}

Widget _view() => const MaterialApp(
  home: Scaffold(
    body: SizedBox(
      width: 100,
      height: 100,
      child: NetworkImageView(url: _imageUrl, semanticLabel: '김치전'),
    ),
  ),
);

Future<void> _showImage(WidgetTester tester) async {
  await tester.pumpWidget(_view());
  await _waitForImage(tester);
}

Future<void> _waitForImage(
  WidgetTester tester, {
  String url = _imageUrl,
}) async {
  await tester.runAsync(() async {
    final completed = Completer<void>();
    final stream = NetworkImage(url).resolve(ImageConfiguration.empty);
    final listener = ImageStreamListener(
      (_, _) => completed.complete(),
      onError: (_, _) => completed.complete(),
    );
    stream.addListener(listener);
    try {
      await completed.future.timeout(const Duration(seconds: 3));
    } finally {
      stream.removeListener(listener);
    }
  });
  await tester.pump();
}

Future<List<int>> _pngBytes(Color color) async {
  final recorder = ui.PictureRecorder();
  final canvas = Canvas(recorder);
  canvas.drawColor(color, BlendMode.src);
  final picture = recorder.endRecording();
  final image = await picture.toImage(2, 2);
  final bytes = await image.toByteData(format: ui.ImageByteFormat.png);
  image.dispose();
  picture.dispose();
  return bytes!.buffer.asUint8List();
}

class _ImageClient implements HttpClient {
  _ImageClient(this.response);

  Future<HttpClientResponse> response;
  final requests = <Uri>[];

  @override
  Future<HttpClientRequest> getUrl(Uri url) async {
    requests.add(url);
    return _ImageRequest(response);
  }

  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}

class _ImageRequest implements HttpClientRequest {
  _ImageRequest(this.response);

  final Future<HttpClientResponse> response;

  @override
  Future<HttpClientResponse> close() => response;

  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}

class _ImageResponse extends Stream<List<int>> implements HttpClientResponse {
  _ImageResponse(this.bytes, {this.statusCode = HttpStatus.ok, this.stream});

  final List<int> bytes;
  final Stream<List<int>>? stream;

  @override
  final int statusCode;

  @override
  int get contentLength => bytes.length;

  @override
  HttpClientResponseCompressionState get compressionState =>
      HttpClientResponseCompressionState.notCompressed;

  @override
  StreamSubscription<List<int>> listen(
    void Function(List<int>)? onData, {
    Function? onError,
    void Function()? onDone,
    bool? cancelOnError,
  }) => (stream ?? Stream.value(bytes)).listen(
    onData,
    onError: onError,
    onDone: onDone,
    cancelOnError: cancelOnError,
  );

  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}
