import 'package:recommend_food_app/models/mukbang_video.dart';

MukbangVideo createTestMukbangVideo(String title) {
  return MukbangVideo(
    title: title,
    creator: '테스트 채널',
    uploadedAgo: '방금 전',
    likes: '1',
    views: '1',
    thumbnailUrl: 'https://example.com/video.jpg',
    videoUrl: 'https://example.com/video',
  );
}
