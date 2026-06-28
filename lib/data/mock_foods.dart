import '../models/food_item.dart';
import '../models/mukbang_video.dart';

/// 백엔드 연동 전까지 화면 검증에 사용하는 목 음식 데이터입니다.
const mockFoods = [
  FoodItem(
    id: '1',
    name: '김치찌개',
    category: '얼큰한 한식',
    shortDescription: '잘 익은 김치와 돼지고기가 깊게 우러난 든든한 한 끼',
    description:
        '김치찌개는 신맛이 올라온 김치에 돼지고기, 두부, 대파를 넣고 끓여내는 대표적인 집밥 메뉴입니다. 밥과 함께 먹기 좋고, 국물의 매콤함과 김치의 산미가 입맛을 또렷하게 살려줍니다.',
    imageUrl:
        'https://encrypted-tbn0.gstatic.com/images?q=tbn:ANd9GcTqdIcpu1ZuXnSsSDO7-jc5m1RtjIT4fYq3VFXE1wlyEtKbYovaHxtOi5rwGQPrPaqyIU8K8OwQBK4i8xfIGdE5Hp7_7X8GCPVGE8kmR98tFQ&s=10',
    tags: ['매콤함', '국물', '집밥', '밥도둑'],
    videos: [
      MukbangVideo(
        title: '돼지고기 듬뿍 김치찌개 먹방',
        creator: '한입만TV',
        uploadedAgo: '2일 전',
        likes: '1.8만',
        views: '42만',
        thumbnailUrl: 'https://img.youtube.com/vi/eIo2BaE6LxI/hqdefault.jpg',
        videoUrl: 'https://www.youtube.com/watch?v=eIo2BaE6LxI',
      ),
      MukbangVideo(
        title: '라면사리 넣은 김치찌개 리얼사운드',
        creator: '맛있는소리',
        uploadedAgo: '1주 전',
        likes: '9천',
        views: '21만',
        thumbnailUrl: 'https://img.youtube.com/vi/kV7jH4G7T3w/hqdefault.jpg',
        videoUrl: 'https://www.youtube.com/watch?v=kV7jH4G7T3w',
      ),
      MukbangVideo(
        title: '두부 한 모 김치찌개와 계란말이 먹방',
        creator: '오늘의식탁',
        uploadedAgo: '3주 전',
        likes: '2.3만',
        views: '58만',
        thumbnailUrl: 'https://img.youtube.com/vi/t9D6K1Q2Y7A/hqdefault.jpg',
        videoUrl: 'https://www.youtube.com/watch?v=t9D6K1Q2Y7A',
      ),
      MukbangVideo(
        title: '김치찌개와 흰쌀밥 한상 먹방',
        creator: '밥심채널',
        uploadedAgo: '1개월 전',
        likes: '1.2만',
        views: '31만',
        thumbnailUrl: 'https://img.youtube.com/vi/eIo2BaE6LxI/hqdefault.jpg',
        videoUrl: 'https://www.youtube.com/watch?v=eIo2BaE6LxI',
      ),
      MukbangVideo(
        title: '묵은지 김치찌개 대용량 먹방',
        creator: '든든먹방',
        uploadedAgo: '2개월 전',
        likes: '6천',
        views: '14만',
        thumbnailUrl: 'https://img.youtube.com/vi/kV7jH4G7T3w/hqdefault.jpg',
        videoUrl: 'https://www.youtube.com/watch?v=kV7jH4G7T3w',
      ),
    ],
    recipeSteps: [
      '냄비에 돼지고기와 김치, 고춧가루를 넣고 중불에서 충분히 볶아 향을 냅니다.',
      '김치 국물과 물 또는 육수를 붓고 12분 정도 끓여 국물 맛을 냅니다.',
      '두부, 양파, 다진 마늘을 넣고 한 번 더 끓인 뒤 간장이나 소금으로 간을 맞춥니다.',
      '마지막에 대파와 청양고추를 넣고 2분 정도 더 끓여 마무리합니다.',
    ],
  ),
  FoodItem(
    id: '2',
    name: '마라탕',
    category: '중독적인 매운맛',
    shortDescription: '취향대로 고른 재료를 얼얼한 국물에 끓여 먹는 메뉴',
    description:
        '마라탕은 화자오의 얼얼함과 고추기름의 매운 향이 특징인 국물 요리입니다. 채소, 고기, 면, 두부류를 원하는 대로 담을 수 있어 매번 다른 조합으로 즐기기 좋습니다.',
    imageUrl:
        'https://encrypted-tbn0.gstatic.com/images?q=tbn:ANd9GcRSEmErRVEwHdoR077xK8sI5-b5WIgoY5HqN9xCRB2XyQ&s=10',
    tags: ['얼얼함', '커스텀', '매운맛', '국물'],
    videos: [
      MukbangVideo(
        title: '분모자 추가 마라탕 매운맛 먹방',
        creator: '맵슐랭',
        uploadedAgo: '오늘',
        likes: '3.1만',
        views: '76만',
        thumbnailUrl: 'https://img.youtube.com/vi/7fVnP7iVQ1M/hqdefault.jpg',
        videoUrl: 'https://www.youtube.com/watch?v=7fVnP7iVQ1M',
      ),
      MukbangVideo(
        title: '꿔바로우와 마라탕 조합',
        creator: '야식연구소',
        uploadedAgo: '4일 전',
        likes: '1.1만',
        views: '33만',
        thumbnailUrl: 'https://img.youtube.com/vi/kj6XxO4F4SE/hqdefault.jpg',
        videoUrl: 'https://www.youtube.com/watch?v=kj6XxO4F4SE',
      ),
      MukbangVideo(
        title: '마라탕 초보 추천 재료로 먹어보기',
        creator: '먹는일상',
        uploadedAgo: '2주 전',
        likes: '7천',
        views: '18만',
        thumbnailUrl: 'https://img.youtube.com/vi/5XoU9RMPWqQ/hqdefault.jpg',
        videoUrl: 'https://www.youtube.com/watch?v=5XoU9RMPWqQ',
      ),
      MukbangVideo(
        title: '고기 추가 마라탕과 볶음밥 먹방',
        creator: '마라중독',
        uploadedAgo: '3주 전',
        likes: '1.6만',
        views: '39만',
        thumbnailUrl: 'https://img.youtube.com/vi/7fVnP7iVQ1M/hqdefault.jpg',
        videoUrl: 'https://www.youtube.com/watch?v=7fVnP7iVQ1M',
      ),
      MukbangVideo(
        title: '맵기 3단계 마라탕 도전 먹방',
        creator: '얼얼한입',
        uploadedAgo: '1개월 전',
        likes: '8천',
        views: '22만',
        thumbnailUrl: 'https://img.youtube.com/vi/kj6XxO4F4SE/hqdefault.jpg',
        videoUrl: 'https://www.youtube.com/watch?v=kj6XxO4F4SE',
      ),
    ],
    recipeSteps: [
      '사골 육수에 마라 소스와 고추기름을 풀어 기본 국물을 만듭니다.',
      '버섯, 숙주, 청경채처럼 익는 시간이 긴 재료부터 넣고 끓입니다.',
      '고기, 어묵, 두부피, 분모자 등을 넣고 재료가 익을 때까지 끓입니다.',
      '간을 본 뒤 땅콩소스나 다진 마늘을 약간 더해 고소함을 보완합니다.',
    ],
  ),
  FoodItem(
    id: '3',
    name: '연어덮밥',
    category: '깔끔한 일식',
    shortDescription: '부드러운 연어와 간장 소스가 밥 위에서 잘 어울리는 한 그릇',
    description:
        '연어덮밥은 따뜻한 밥 위에 신선한 연어, 양파, 와사비, 간장 베이스 소스를 얹어 먹는 메뉴입니다. 조리 시간이 짧고 맛이 산뜻해서 가볍지만 만족스러운 식사로 좋습니다.',
    imageUrl:
        'https://encrypted-tbn0.gstatic.com/images?q=tbn:ANd9GcSZBDn_z4JjkCZnpxt-riDdENjOVE02jPBgVu_RzJESHg&s=10',
    tags: ['신선함', '한 그릇', '부드러움', '간편식'],
    videos: [
      MukbangVideo(
        title: '두툼한 연어덮밥 한 그릇 먹방',
        creator: '초밥로그',
        uploadedAgo: '5일 전',
        likes: '1.5만',
        views: '29만',
        thumbnailUrl: 'https://img.youtube.com/vi/YbJOTdZBX1g/hqdefault.jpg',
        videoUrl: 'https://www.youtube.com/watch?v=YbJOTdZBX1g',
      ),
      MukbangVideo(
        title: '간장새우와 연어덮밥 같이 먹기',
        creator: '밥친구',
        uploadedAgo: '9일 전',
        likes: '8천',
        views: '16만',
        thumbnailUrl: 'https://img.youtube.com/vi/Vf7U9k9kHFU/hqdefault.jpg',
        videoUrl: 'https://www.youtube.com/watch?v=Vf7U9k9kHFU',
      ),
      MukbangVideo(
        title: '와사비 듬뿍 연어 사케동',
        creator: '혼밥채널',
        uploadedAgo: '1개월 전',
        likes: '2만',
        views: '51만',
        thumbnailUrl: 'https://img.youtube.com/vi/K4TOrB7at0Y/hqdefault.jpg',
        videoUrl: 'https://www.youtube.com/watch?v=K4TOrB7at0Y',
      ),
      MukbangVideo(
        title: '연어덮밥과 우동 세트 먹방',
        creator: '일식한상',
        uploadedAgo: '2개월 전',
        likes: '1.1만',
        views: '24만',
        thumbnailUrl: 'https://img.youtube.com/vi/YbJOTdZBX1g/hqdefault.jpg',
        videoUrl: 'https://www.youtube.com/watch?v=YbJOTdZBX1g',
      ),
      MukbangVideo(
        title: '대왕 연어덮밥 리얼사운드',
        creator: '연어사랑',
        uploadedAgo: '3개월 전',
        likes: '7천',
        views: '19만',
        thumbnailUrl: 'https://img.youtube.com/vi/Vf7U9k9kHFU/hqdefault.jpg',
        videoUrl: 'https://www.youtube.com/watch?v=Vf7U9k9kHFU',
      ),
    ],
    recipeSteps: [
      '밥에 식초, 설탕, 소금을 소량 섞어 초밥 밥처럼 가볍게 간합니다.',
      '연어는 먹기 좋은 두께로 썰고 양파는 얇게 채 썰어 찬물에 담갔다가 물기를 뺍니다.',
      '간장, 맛술, 설탕을 살짝 끓여 식힌 뒤 덮밥 소스로 준비합니다.',
      '밥 위에 양파와 연어를 올리고 소스, 와사비, 쪽파를 곁들입니다.',
    ],
  ),
  FoodItem(
    id: '4',
    name: '제육볶음',
    category: '매콤한 한식',
    shortDescription: '고추장 양념에 돼지고기를 볶아낸 든든한 밥반찬',
    description:
        '제육볶음은 얇게 썬 돼지고기를 고추장 양념에 재워 채소와 함께 볶아내는 한식 메뉴입니다. 매콤달콤한 양념이 밥과 잘 어울려 점심 메뉴로 고르기 좋습니다.',
    imageUrl:
        'https://encrypted-tbn0.gstatic.com/images?q=tbn:ANd9GcRNcxVQBAg7Szt-Au3ajrqvVQqe4f6U2krBXHCc3XHYcFM0dZTfVDB0gJ3Q_TTgFvprwp9mlZZrdJ1HA_cPqzEXfkbtvqb8pZS1Y_fBDdZ-6A&s=10',
    tags: ['매콤함', '한식', '밥반찬', '고기'],
    videos: [
      MukbangVideo(
        title: '불맛 가득 제육볶음 먹방',
        creator: '밥상채널',
        uploadedAgo: '3일 전',
        likes: '1.4만',
        views: '35만',
        thumbnailUrl: 'https://img.youtube.com/vi/eIo2BaE6LxI/hqdefault.jpg',
        videoUrl: 'https://www.youtube.com/watch?v=eIo2BaE6LxI',
      ),
    ],
    recipeSteps: [
      '돼지고기에 고추장, 고춧가루, 간장, 설탕, 다진 마늘을 넣고 재웁니다.',
      '팬에 양파와 고기를 넣고 센 불에서 볶아 수분을 날립니다.',
      '대파와 청양고추를 넣고 한 번 더 볶아 마무리합니다.',
    ],
  ),
  FoodItem(
    id: '5',
    name: '돈카츠',
    category: '바삭한 일식',
    shortDescription: '두툼한 돼지고기를 바삭하게 튀긴 인기 메뉴',
    description:
        '돈카츠는 돼지고기에 빵가루를 입혀 노릇하게 튀긴 요리입니다. 바삭한 식감과 고소한 육즙이 좋고, 양배추 샐러드와 소스를 곁들이면 균형 있는 한 끼가 됩니다.',
    imageUrl:
        'https://i.namu.wiki/i/aN7eMJzy4XAy1yqpL3kHb41MBsSdfPjt1ZqMfDXYk6J3-je6M8dNVOMldpbxhZ-IlO9IfHXMzpZc1tVvat5IjQ.webp',
    tags: ['바삭함', '일식', '튀김', '든든함'],
    videos: [
      MukbangVideo(
        title: '왕돈카츠 바삭한 첫입 먹방',
        creator: '튀김연구소',
        uploadedAgo: '1주 전',
        likes: '8천',
        views: '18만',
        thumbnailUrl: 'https://img.youtube.com/vi/YbJOTdZBX1g/hqdefault.jpg',
        videoUrl: 'https://www.youtube.com/watch?v=YbJOTdZBX1g',
      ),
    ],
    recipeSteps: [
      '돼지고기를 두드려 두께를 맞추고 소금, 후추로 밑간합니다.',
      '밀가루, 달걀물, 빵가루 순서로 튀김옷을 입힙니다.',
      '170도 기름에서 노릇하게 튀긴 뒤 소스와 함께 냅니다.',
    ],
  ),
  FoodItem(
    id: '6',
    name: '쌀국수',
    category: '따뜻한 동남아식',
    shortDescription: '진한 육수와 향채가 어울리는 가벼운 면 요리',
    description:
        '쌀국수는 맑은 육수에 쌀면과 고기, 숙주, 허브를 곁들이는 베트남식 면 요리입니다. 부담이 적고 국물이 따뜻해 아침이나 가벼운 점심으로 잘 맞습니다.',
    imageUrl:
        'https://i.namu.wiki/i/6OnClqASwpJipVMPuhtJG-QKt1iOgQWpc6CoVOGtmNWNUnuclcrJPJKeGVog00DqhPH26ovGUlrvd7tAmkHwQw.webp',
    tags: ['국물', '면', '동남아식', '가벼움'],
    videos: [
      MukbangVideo(
        title: '고수 듬뿍 쌀국수 먹방',
        creator: '면치기일상',
        uploadedAgo: '2주 전',
        likes: '6천',
        views: '15만',
        thumbnailUrl: 'https://img.youtube.com/vi/Vf7U9k9kHFU/hqdefault.jpg',
        videoUrl: 'https://www.youtube.com/watch?v=Vf7U9k9kHFU',
      ),
    ],
    recipeSteps: [
      '양파와 생강을 구워 육수에 넣고 향을 냅니다.',
      '쌀면은 따뜻한 물에 불린 뒤 살짝 데칩니다.',
      '그릇에 면과 고기를 담고 뜨거운 육수를 부어 숙주와 허브를 올립니다.',
    ],
  ),
  FoodItem(
    id: '7',
    name: '토마토 파스타',
    category: '산뜻한 양식',
    shortDescription: '토마토 소스의 산미가 살아 있는 기본 파스타',
    description:
        '토마토 파스타는 토마토 소스와 마늘, 올리브오일을 기본으로 만드는 양식 메뉴입니다. 재료가 단순해도 향이 좋고, 새우나 베이컨을 더하면 풍성하게 즐길 수 있습니다.',
    imageUrl:
        'https://recipe1.ezmember.co.kr/cache/recipe/2017/02/27/59ccdce3c03388a25dfd16e8f44e44491.jpg',
    tags: ['파스타', '양식', '토마토', '산뜻함'],
    videos: [
      MukbangVideo(
        title: '새우 토마토 파스타 먹방',
        creator: '파스타로그',
        uploadedAgo: '5일 전',
        likes: '1.1만',
        views: '27만',
        thumbnailUrl: 'https://img.youtube.com/vi/K4TOrB7at0Y/hqdefault.jpg',
        videoUrl: 'https://www.youtube.com/watch?v=K4TOrB7at0Y',
      ),
    ],
    recipeSteps: [
      '파스타 면을 소금물에 삶아 준비합니다.',
      '올리브오일에 마늘을 볶고 토마토 소스를 넣어 끓입니다.',
      '면과 면수를 넣어 농도를 맞추고 치즈를 올려 마무리합니다.',
    ],
  ),
  FoodItem(
    id: '8',
    name: '비빔밥',
    category: '균형 잡힌 한식',
    shortDescription: '여러 나물과 고추장을 비벼 먹는 한 그릇 메뉴',
    description:
        '비빔밥은 밥 위에 다양한 나물, 고기, 달걀을 올리고 고추장 양념과 함께 비벼 먹는 한식입니다. 재료 조합에 따라 가볍게도 든든하게도 즐길 수 있습니다.',
    imageUrl:
        'https://encrypted-tbn0.gstatic.com/images?q=tbn:ANd9GcTB32qrCC4gzonTMGeXpoX9jUO8QSj2dQsNQA&s',
    tags: ['한식', '밥', '나물', '한그릇'],
    videos: [
      MukbangVideo(
        title: '돌솥비빔밥 한 그릇 먹방',
        creator: '집밥탐구',
        uploadedAgo: '6일 전',
        likes: '9천',
        views: '22만',
        thumbnailUrl: 'https://img.youtube.com/vi/eIo2BaE6LxI/hqdefault.jpg',
        videoUrl: 'https://www.youtube.com/watch?v=eIo2BaE6LxI',
      ),
    ],
    recipeSteps: [
      '나물은 각각 데치거나 볶아 소금과 참기름으로 가볍게 간합니다.',
      '밥 위에 나물, 고기, 달걀프라이를 보기 좋게 올립니다.',
      '고추장 양념과 참기름을 넣고 비벼 먹습니다.',
    ],
  ),
  FoodItem(
    id: '9',
    name: '떡볶이',
    category: '분식 대표 메뉴',
    shortDescription: '쫄깃한 떡과 매콤달콤한 양념이 어울리는 간식',
    description:
        '떡볶이는 고추장 양념에 떡과 어묵을 넣고 졸여 먹는 대표 분식입니다. 매콤달콤한 맛이 강해 간식, 야식, 사이드 메뉴로 두루 잘 어울립니다.',
    imageUrl:
        'https://i.namu.wiki/i/A5AIHovo1xwuEjs7V8-aKpZCSWY2gN3mZEPR9fymaez_J7ufmI9B7YyDBu6kZy9TC9VWJatXVJZbDjcYLO2S8Q.webp',
    tags: ['분식', '매콤함', '떡', '야식'],
    videos: [
      MukbangVideo(
        title: '국물 떡볶이와 튀김 먹방',
        creator: '분식좋아',
        uploadedAgo: '오늘',
        likes: '2.2만',
        views: '49만',
        thumbnailUrl: 'https://img.youtube.com/vi/kV7jH4G7T3w/hqdefault.jpg',
        videoUrl: 'https://www.youtube.com/watch?v=kV7jH4G7T3w',
      ),
    ],
    recipeSteps: [
      '물에 고추장, 고춧가루, 설탕, 간장을 풀어 양념 국물을 만듭니다.',
      '떡과 어묵을 넣고 중불에서 졸입니다.',
      '대파를 넣고 국물이 걸쭉해질 때까지 끓입니다.',
    ],
  ),
  FoodItem(
    id: '10',
    name: '초밥',
    category: '신선한 일식',
    shortDescription: '초밥 밥과 생선이 깔끔하게 어울리는 메뉴',
    description:
        '초밥은 식초로 간한 밥 위에 생선이나 해산물을 올려 먹는 일식입니다. 깔끔한 맛과 다양한 재료를 한 번에 즐길 수 있어 특별한 식사로 좋습니다.',
    imageUrl:
        'https://upload.wikimedia.org/wikipedia/commons/thumb/6/60/Sushi_platter.jpg/1280px-Sushi_platter.jpg',
    tags: ['일식', '해산물', '신선함', '깔끔함'],
    videos: [
      MukbangVideo(
        title: '모둠초밥 30피스 먹방',
        creator: '초밥로그',
        uploadedAgo: '4일 전',
        likes: '1.9만',
        views: '44만',
        thumbnailUrl: 'https://img.youtube.com/vi/YbJOTdZBX1g/hqdefault.jpg',
        videoUrl: 'https://www.youtube.com/watch?v=YbJOTdZBX1g',
      ),
    ],
    recipeSteps: [
      '밥에 식초, 설탕, 소금을 섞어 초밥 밥을 만듭니다.',
      '생선은 먹기 좋은 크기로 썰어 준비합니다.',
      '밥을 작게 쥐고 와사비와 생선을 올립니다.',
    ],
  ),
];
