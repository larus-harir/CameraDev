# 무제 1.4 · 참고한 장면과 구현 기준

[검수 보고서](untitled-1.4.md)에서 안드로이드 실행 결과와 사진 비교표를 확인할 수 있습니다.

## 촬영 조작의 근거

- [Galaxy S25 사용자 설명서, Android 15판 62–65쪽](https://www.samsung.com/uk/support/model/SM-S938BZTDEUB/)은 피사체를 탭하면 그 자리에서 밝기를 조절하고 배율 아이콘 선택·드래그·핀치를 병행합니다. [iPhone 초점과 노출](https://support.apple.com/ko-kr/guide/iphone/iph3dc593597/ios)은 초점 옆에서 위아래로, [줌](https://support.apple.com/ko-kr/guide/iphone/iph263472f78/ios)은 프레임 하단에서 좌우로 조절합니다. 두 동작의 시작 영역과 축을 나누고 두 손가락은 줌에 우선 배정합니다.
- [Pixel 4/4a의 촬영 예시](https://research.google/blog/live-hdr-and-dual-exposure-controls-on-pixel-4-and-4a/)는 밝기 보정과 그림자 톤 매핑을 구분합니다. 태양 표시는 실제 [CameraX 노출 보정](https://developer.android.com/reference/androidx/camera/core/ExposureState)에만 연결합니다. [Pixel 7 Pro의 2배 크롭과 5배 망원](https://blog.google/products/pixel/pixel-7-camera/)처럼 배율마다 처리 방식이 다르므로 배율을 광학 렌즈 수로 해석하지 않습니다.
- [CameraX 제어](https://developer.android.com/reference/androidx/camera/core/CameraControl)는 수치 갱신과 카메라 적용 완료 시점이 다릅니다. 줌·EV 표시만으로 반응을 판정할 수 없습니다. [Camera2 다중 카메라](https://developer.android.com/media/camera/camera2/multi-camera)의 광학 전환과 영상 합성은 제조사 구현에 달려 있어 논리 카메라의 범위를 우선합니다. 별도 센서의 환산값은 센서 크기·초점거리·크롭에 좌우되는 추정치입니다.
- [CameraInfo의 최신 문서](https://developer.android.com/reference/androidx/camera/core/CameraInfo#getPhysicalCameraInfos())와 달리 [앱의 CameraX 1.6.2](https://dl.google.com/dl/android/maven2/androidx/camera/camera-camera2/1.6.2/camera-camera2-1.6.2-sources.jar)에서 물리 센서의 `getIntrinsicZoomRatio()`는 예외를 냅니다. 이 버전에서 물리 센서 화각은 정적 메타데이터만 참고하고 동작 가능 범위는 실제 연결한 카메라에 묻습니다.

## 조작부를 고정한 이유

1.3의 400×840 검수 화면은 상단 도구와 사진 사이가 53dp 비어 있고 스타일 창을 열면 사진 하단 74dp를 덮습니다. 기종별로 외형을 바꾸는 안은 손의 위치가 달라지고, 미리보기를 늘 펼치는 안은 구도를 가립니다. 셔터와 배율 위치를 유지하고 현재 스타일을 한 줄로 표시한 뒤 필요할 때만 펼치는 안을 채택했습니다.

- [Dazz Cam](https://apps.apple.com/us/app/dazz-cam-vintage-camera/id1422471180)과 [NOMO CAM](https://apps.apple.com/us/app/nomo-cam-point-and-shoot/id1362548649)은 촬영 전에 카메라를 고르면 후처리 부담이 줄어듭니다. 선택 후 그대로 셔터를 누르게 하고 NOMO의 무작위 효과는 제외합니다.
- [OldRoll](https://apps.apple.com/us/app/oldroll-vintage-film-camera/id1570093460)의 기종별 외형은 식별에 유리합니다. 무제는 조작 위치를 고정하고 글자·표시 방식으로 계열을 구분합니다. [Leica LUX](https://leica-camera.com/en-US/photography/leica-apps/leica-lux)는 렌즈 표현과 색상 룩을 독립적으로 설명합니다. 같은 구도에서 색을 고를 수 있도록 줌과 스타일을 분리합니다.
- [GR III](https://www.ricoh-imaging.co.jp/english/products/gr-3/feature/02.html)의 한 손 조작과 터치 AF, [PENTAX 17](https://www.ricoh-imaging.co.jp/english/products/pentax17/feature/)의 별도 노출 보정 다이얼에서 바로 조절하는 방식을 가져옵니다. 화면에서는 초점 옆 수직 노출 조절과 배율 위 수평 드래그로 구분합니다.

앱은 각 개발자의 공개 설명과 홍보 이미지, 카메라는 제조사 설명을 비교했습니다. 경쟁 제품을 직접 조작한 결과는 아닙니다.

## 1.4 색감의 기준

제조사 이름은 참고한 기종과 필름을 가리킵니다. 무제가 JPEG에서 다시 해석한 색이며 공식 제휴, 카메라 내장 엔진이나 필름의 측색 일치를 뜻하지 않습니다.

| 선택 | 조사한 기준과 적용 |
|---|---|
| Sony Style | [α7 IV Creative Look FL](https://helpguide.sony.net/ilc/2110/v1/en/contents/TP1000640837.html)은 차분한 발색과 뚜렷한 대비를 결합합니다. [FL 갤러리](https://www.sony.jp/ichigan/a-universe/special/creativelook/#fl)의 개별 조정값도 확인했습니다. 전반적인 채도는 아끼고 암부를 내리면서 녹음과 청록은 살렸습니다. |
| Canon Style | [EOS R6 Mark II Portrait](https://cam.start.canon/en/C012/manual/html/UG-04_Shooting-1_0230.html)와 [피부색 조절 예시](https://global.canon/en/imaging/picturestyle/style/portrait.html)에서 부드러운 윤곽과 붉은색에서 노란색 사이의 표현을 참고해 주황 계열 중간톤만 밝고 장밋빛으로 옮겼습니다. 얼굴 인식은 쓰지 않습니다. |
| Nikon Style | [Z 8 Landscape](https://onlinemanual.nikonimglib.com/z8/en/picture_controls_37.html)의 풍경·도시 표현을 기준으로 녹색과 파란색의 분리, 국부 대비를 높였습니다. [기종 예시](https://nij.nikon.com/products/lineup/mirrorless/z8/sample.html)는 Picture Control 자동 설정이라 장면 참고에만 썼습니다. |
| Gold 200 / UltraMax 400 | [Gold](https://www.kodak.com/en/still-film/product/consumer/gold-200-film/)와 [UltraMax](https://www.kodak.com/en/still-film/product/consumer/ultramax-400-film/) 모두 선명한 발색을 표방합니다. 현상소의 [Gold 스캔](https://thedarkroom.com/film/gold-200/)과 [UltraMax 스캔](https://thedarkroom.com/film/ultramax-400/)을 비교해 전자는 햇볕의 노란 명부와 밝은 그림자, 후자는 깊은 원색과 더 굵은 입자로 구분했습니다. |
| Portra 400 | [Kodak E-4050](https://imaging.kodakalaris.com/sites/default/files/files/products/e4050_portra_400.pdf)과 [스캔 예시](https://thedarkroom.com/film/portra-400/)를 참고했습니다. 피부 주변의 색 차이를 남기고 밝은 부분의 대비와 입자를 줄였습니다. |
| 500T | [VISION3 5219/7219](https://www.kodak.com/en/motion/product/camera-films/500t-5219-7219/)의 어두운 장면과 명부 표현을 참고했습니다. [주광 사진](https://www.35mmc.com/30/12/2024/5-frames-tombraiding-with-the-minolta-500mm-f8-af-reflex/)과 [EI 1600 증감 현상](https://www.35mmc.com/27/09/2023/5-frames-of-kodak-vision3-500t-pushed-to-1600-at-home/)은 조명과 스캔에 따라 달랐습니다. 무제는 혼합 조명을 기준으로 푸른 그림자와 따뜻한 광원을 분리합니다. 붉은 후광이나 추가 자동 화이트밸런스를 강제하지 않습니다. |
| Superia 400 / HP5 Plus | [Superia X-TRA 400](https://thedarkroom.com/film/superia-x-tra-400/)의 녹색·자홍색 분리와 [Ilford HP5 Plus 400](https://www.ilfordphoto.com/hp5-plus-35mm)의 중간 대비가 기준입니다. [흑백 샘플](https://thedarkroom.com/film/hp5-plus-400/)을 비교해 무제는 중간 회색의 질감을 보존하고 입자의 크기와 강도를 높였습니다. |

사진과 Android 13 이상 지원 기기의 프리뷰는 채널 혼합, 밝기별 곡선, 주황·녹색·파랑·청록 보정, 사방의 미세 대비와 비네트를 공유합니다. 입자의 패턴과 화면 해상도에 따른 선명도는 달라집니다. 구형 기기와 셰이더 실패 시, 동영상은 색상 행렬을 사용합니다. 원본과 강도 0에서 각인·테두리가 꺼져 있으면 사진을 재인코딩하지 않습니다.

## 사진 비교 방법

아래 Unsplash 사진을 장면마다 폭 492px로 한 번 줄이고 같은 비트맵에 앱의 사진 처리 코드인 `Recipe.apply`를 적용했습니다. 강도는 100%, 날짜와 테두리는 껐습니다. 테스트에서 원본을 제외한 아홉 프로파일을 같은 순서로 출력합니다. 이 자료로 센서 해상도나 저조도 성능을 평가할 수는 없습니다.

- [인물](https://images.unsplash.com/photo-1524504388940-b1c1722653e1?w=960&q=86&fit=max) · `7.jpg`
- [풍경](https://images.unsplash.com/photo-1470770841072-f978cf4d019e?w=960&q=86&fit=max) · `1.jpg`
- [도시](https://images.unsplash.com/photo-1511818966892-d7d671e672a2?w=960&q=86&fit=max) · `11.jpg`
- [실내](https://images.unsplash.com/photo-1495474472287-4d71bcdd2085?w=960&q=86&fit=max) · `6.jpg`
- [야간](https://images.unsplash.com/photo-1519501025264-65ba15a82390?w=960&q=86&fit=max) · `2.jpg`
- [역광](https://images.unsplash.com/photo-1470252649378-9c29740c9fa8?w=960&q=86&fit=max) · `4.jpg`

갤러리 예시에는 [0.jpg](https://images.unsplash.com/photo-1534528741775-53994a69daeb?w=960&q=86&fit=max) · [3.jpg](https://images.unsplash.com/photo-1442512595331-e89e73853f31?w=960&q=86&fit=max) · [5.jpg](https://images.unsplash.com/photo-1519608487953-e999c86e7455?w=960&q=86&fit=max) · [8.jpg](https://images.unsplash.com/photo-1493238792000-8113da705763?w=960&q=86&fit=max) · [9.jpg](https://images.unsplash.com/photo-1518837695005-2083093ee35b?w=960&q=86&fit=max) · [10.jpg](https://images.unsplash.com/photo-1500530855697-b586d89ba3ee?w=960&q=86&fit=max)도 사용했습니다.

비교할 여섯 파일을 위 이름으로 준비하고 그 디렉터리를 환경 변수 `STUDIO`로 설정한 뒤 `android-native`에서 `gradle testDebugUnitTest --rerun-tasks`를 실행하면 `build/reports/proof`에 비교표와 화면 자료를 생성합니다.

인물의 피부와 머리카락, 실내의 커피와 손, 야간 건물의 그림자와 간판을 기준으로 다시 비교했습니다. 원본과 가까웠던 Sony Style은 색을 덜어내고 어두운 부분의 청록을 강조했습니다. 어두운 장면에서 Nikon Style과 가까웠던 UltraMax 400은 그림자의 붉은 성분을 남기고 파랑의 강도를 줄였습니다. 야간의 강한 파랑은 두 스타일에서 여전히 가깝습니다. 인물과 중간 밝기의 입자에서 차이가 더 잘 드러납니다.
