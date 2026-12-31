# 무제 1.4 · 촬영 조작 검수판

[APK 다운로드](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.4.0-test.6/Untitled.apk)  ·  [최종 APK 녹화](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.4.0-test.6/Final.mp4)  ·  [줌과 갤러리 녹화](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.4.0-test.6/Controls.mp4)  ·  [화면·촬영본·비교표 전체](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.4.0-test.6/Proof.zip)  ·  [조사 근거와 적용](https://github.com/larus-harir/CameraDev/blob/main/docs/untitled-1.4-sources.md)

**판정은 실기기 검수 대기입니다.** 가상 기기에서 촬영과 저장까지 진행했습니다. 줌 요청은 변경됐지만 테스트 무늬의 크기는 그대로였습니다. 실기기의 화각, 노출 반응과 손에 느껴지는 속도는 아직 판단할 수 없습니다.

CameraDev [1.3](https://github.com/larus-harir/CameraDev/blob/07345a0/docs/untitled-1.3.md)에서 이어 개발한 Android 7 이상 검수용 APK입니다. 버전 코드는 6입니다. 패키지와 디버그 서명을 유지했습니다. 기존 JPEG는 수정하지 않습니다.

## 바뀐 조작

| 사용 흐름 | 1.3에서 바꾼 점 |
|---|---|
| 피사체 탭 → 밝기 → 촬영 | 가로 조절 막대를 없앴습니다. 초점 옆 태양이나 초점 표시를 위아래로 밀어 기기의 EV 단계에 맞춰 조절합니다. 숫자는 드래그 중에만 보입니다. 새 지점을 찍으면 보정을 0으로 돌립니다. 같은 피사체를 다시 찍을 때는 보정을 유지합니다. |
| 배율 버튼 → 핀치 → 드래그 | 별도 렌즈 메뉴를 배율에 통합했습니다. 버튼을 누르거나 두 손가락을 벌리고, 배율 위에서 오른쪽으로 밀면 확대됩니다. 112dp 이동마다 약 두 배씩 바뀝니다. 손을 떼면 눈금이 사라집니다. |
| 카메라·필름 선택 | 사진·영상 전환은 상단 한 곳에, 비율·타이머와 스위치는 설정에 모았습니다. 셔터 위치는 고정하고 DIGITAL은 민트색과 디지털카메라 표식, FILM은 호박색과 필름 표식, 세리프체를 씁니다. 스타일을 펼쳐도 초점과 줌, 촬영을 계속 쓸 수 있습니다. |
| 사진 확인과 편집 | 열린 시점의 장면으로 스타일을 비교합니다. 편집 화면에서도 같은 현상 방식을 썸네일에 적용합니다. 적용한 사진은 사본으로 저장합니다. 원본 동시 저장, 저장 전 확인, 각인과 테두리 설정을 유지합니다. |

**렌즈 전환 기준**은 CameraX 1.6.2가 보고한 줌 범위입니다. 논리 카메라 안에서는 제조사의 전환에 맡깁니다. 별도 공개된 망원이나 범위 밖 센서는 배율을 탭하거나 손을 뗄 때 연결합니다. 센서 간 공백은 가장 가까운 지원 화각으로 이동합니다. 연결 실패 시 기본 카메라로 돌아갑니다. 영상 녹화 중에는 현재 카메라 범위로 제한합니다. 0.57×는 0.6×로 읽히지만 요청값은 유지합니다. 별도 센서 배율은 추정값이며 2×가 광학 망원을 보장하지 않습니다.

## 화면과 색감

[주요 화면 모음](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.4.0-test.6/Overview.jpg) · [1.3 실행 화면](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.4.0-test.6/Before-1.3.png) · [1.4 촬영](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.4.0-test.6/Live-Digital.png) · [스타일](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.4.0-test.6/Live-Styles.png) · [설정](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.4.0-test.6/Live-Settings.png) · [갤러리](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.4.0-test.6/Live-Gallery.png) · [편집](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.4.0-test.6/Live-Editor.png)

[사진을 넣은 DIGITAL](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.4.0-test.6/Render-SONY.jpg) · [FILM](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.4.0-test.6/Render-GOLD.jpg) · [스타일 목록](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.4.0-test.6/Render-FUJI.jpg) · [EV 조작 예시](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.4.0-test.6/Render-EV.jpg)

[인물](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.4.0-test.6/Portrait.jpg) · [풍경](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.4.0-test.6/Landscape.jpg) · [도시](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.4.0-test.6/City.jpg) · [실내](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.4.0-test.6/Interior.jpg) · [야간](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.4.0-test.6/Night.jpg) · [역광](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.4.0-test.6/Backlight.jpg)

- DIGITAL은 α7 IV의 FL, EOS R6 Mark II의 Portrait, Z 8의 Landscape를 각각 참고했습니다. Classic CCD와 Flash Snap은 Sony Style로 합치고 Soft CCD는 Canon Style, Chrome은 Nikon Style로 연결했습니다.
- FILM은 Amber 98 → Gold 200, Daylight → UltraMax 400, Rose 160 → Portra 400, Blue Hour → 500T, Quiet Green → Superia 400, Noir 400 → HP5 Plus로 이어집니다. 원본과 강도 설정도 유지합니다.
- 무제의 독자적인 색 표현이며 제조사와 제휴하지 않았습니다. 밝기 곡선과 특정 색의 보정, 국부 대비, 입자 크기와 비네트를 따로 조정합니다. Android 13 이상 지원 기기는 셰이더로 근사합니다. 구형 기기·셰이더 실패 시의 실시간 화면과 동영상은 색상 행렬만 적용하므로 저장 사진과 차이가 납니다.

## 확인한 범위와 남은 문제

- Android 9 가상 기기에서 1.3 위에 업데이트했습니다. 초점 표시, 2× 탭 → 4× 핀치 → 드래그, 스타일 변경, 설정 스위치, [Sony Style 1×](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.4.0-test.6/Capture-Sony-1x.jpg)와 [Gold 200 2×](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.4.0-test.6/Capture-Gold-2x.jpg) 두 장의 JPEG 저장을 확인했습니다. 두 파일은 640×480, EXIF 방향 6입니다. 갤러리에서 사진을 열고 Canon Style을 선택한 후 [복귀](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.4.0-test.6/Live-Return.png)했을 때 Gold 200과 2×가 유지됐습니다.
- 2×에서 Android가 보고한 크롭 영역은 1280×720 전체에서 중앙 640×360으로 바뀌었습니다. 프리뷰와 촬영본의 무늬가 그만큼 확대되지는 않았습니다. 가상 카메라의 EV 범위는 0–0이며 플래시는 없습니다. 긴 대기 후 [연결 오류](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.4.0-test.6/Live-Reconnect.png)가 한 차례 나타났고 재시도해 복구했습니다. 원인은 확정하지 못했습니다.
- Live와 Controls.mp4는 1.4 개발 중 가상 기기에서 얻었습니다. 녹화는 대기 구간을 덜어낸 두 실행 구간이며 시간 측정용이 아닙니다. 이후 중간 배율 탭 처리, 썸네일 백그라운드 처리와 상단 여백 등을 보완했습니다. [Final.mp4](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.4.0-test.6/Final.mp4)는 최종 APK에서 속도 변경 없이 녹화했습니다. Render는 최종 코드의 Android 뷰에 사진과 가상 제어값을 넣어 그린 화면입니다.
- 최종 APK에서 [원본 JPEG](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.4.0-test.6/Capture-Original.jpg)를 저장했습니다. 640×480, EXIF 방향 6이며 기존 두 파일도 업데이트 전과 바이트가 동일했습니다. 기존 격자, 필름 테두리, Gold 200과 최근 사진이 유지됐습니다. 카메라 서비스 로그에서 후면 → 전면 → 후면 연결을 확인했습니다. [전면 드래그](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.4.0-test.6/FinalRuler.png)는 2×에서 출발해 3×에서 멈췄습니다. 전환 중 프리뷰가 일시적으로 어두워져 무중단 전환을 보장할 수 없습니다.
- 최종 APK 업데이트 설치와 버전 1.4.0을 확인했습니다. Gradle 빌드와 테스트 22개가 통과했습니다. Lint 오류 0건, 경고 12건이 남아 있습니다. 터치 접근성, 플랫폼 스위치, 문자열 처리와 의존성 관련 권고 등입니다. 가상 CameraControl에 보낸 AF·AE, EV, 줌 요청 순서와 셔터 대기, 기존 설정 이전, 원본 JPEG 보존, EXIF 방향 8종, 저장 실패, 갤러리·보정, 설정 의존성과 권한 거부를 검사했습니다. 실제 하드웨어 측정은 포함하지 않습니다.
- **실기기 우선 검수** ① 같은 자리에서 초광각부터 망원까지 왕복하며 버튼·핀치·드래그 간 연속성과 저장 화각 대조 ② 근거리와 원거리 AF, EV 변경 직후 촬영, 저조도 플래시 OFF·AUTO·ON과 보조광 확인 ③ 전후면 전환, 역광·고해상도·연사·회전·권한 복귀, 원본 동시 저장, 편집 사본, 동영상·오디오, 발열과 장시간 복귀 확인.
