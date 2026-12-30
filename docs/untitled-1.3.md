# 무제 1.3 · 촬영 경험 검수안

[Android 검수 APK](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.3.0-test.5/Untitled.apk) · [화면과 사진 비교 자료](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.3.0-test.5/Proof.zip) · [1.2 복원판 기록](https://github.com/larus-harir/CameraDev/blob/8b0c25e/docs/untitled-restoration.md)

기준은 CameraDev의 8b0c25e입니다. 같은 패키지의 검수판으로 기존 사진과 설정을 유지합니다. 1.2에서 고른 스타일은 같은 계열의 새 표현으로 이어집니다. 이미 저장한 사진은 바뀌지 않습니다.

[DIGITAL](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.3.0-test.5/Render-CRISP.jpg) · [FILM](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.3.0-test.5/Render-AMBER.jpg) · [스타일 선택](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.3.0-test.5/Render-GREEN.jpg) · [설정](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.3.0-test.5/Render-Settings.jpg) · [갤러리](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.3.0-test.5/Render-Gallery.jpg) · [편집](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.3.0-test.5/Render-Editor.jpg)
위 화면은 앱에 검수 사진을 넣어 그린 렌더링입니다. [1.2 스타일 선택 화면](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.3.0-test.5/Before-1.2.png)과 비교할 수 있습니다.

## 첫 촬영에서 볼 변화

| 조작 | 1.2 | 1.3 |
|---|---|---|
| 카메라 선택 | 상단 DIGITAL과 FILM, 공통 검은 바탕 | 엄지 가까운 모드 스위치. DIGITAL은 은색과 파란 점, FILM은 짙은 갈색과 구리색 셔터. 위치는 고정 |
| 스타일 선택 | 공통 일러스트에 색을 적용. 배율 버튼을 가림 | 오른쪽 스타일 이름을 누르면 장면을 읽어 미리보기 띠를 만듭니다. 줌과 셔터를 계속 쓸 수 있습니다. 영상 효과가 이미 적용됐거나 장면을 읽지 못하면 색상표로 대체합니다. |
| 줌 | 정밀 수치와 고정 버튼이 중복. 수치만 드래그 | 배율을 누르면 바로 전환합니다. 아무 배율이나 길게 누르거나 좌우로 밀어 미세 조절합니다. 오른쪽으로 밀면 확대됩니다. 화면 핀치도 가능합니다. |
| 설정 | 한 항목을 바꾸면 닫히는 목록 | 한 화면에서 스위치 여러 개를 바꿀 수 있습니다. 타이머는 4개 중 하나를 선택합니다. 미리보기를 켜면 저장 전 확인이 필수가 되고 끄면 이전 선택으로 돌아갑니다. |
| 앨범과 보정 | 글자로 스타일 선택 | 사진별 썸네일을 비교하고 강도를 조절해 사본을 저장합니다. |

배율은 [CameraX](https://developer.android.com/reference/androidx/camera/core/CameraControl)가 알려 준 범위에서 고릅니다. 예를 들어 최솟값이 0.57이면 버튼은 0.6×로 표시하고 요청은 0.57로 보냅니다. 2×가 망원 센서를 뜻하지는 않습니다. 별도 공개 렌즈의 환산 배율에는 ≈를 붙입니다. 센서와 정밀 수치는 촬영 정보에서 확인합니다.

## 사진에서 고르는 기준

| 계열 | 기존 선택 → 새 이름 | 권하는 장면 |
|---|---|---|
| DIGITAL | S · Crisp → Classic CCD, C · Portrait → Soft CCD | 원색과 윤곽이 또렷한 낮 사진, 부드럽고 밝은 인물 |
| DIGITAL | N · Vivid → Chrome, 신규 Flash Snap | 하늘과 물의 강한 대비, 중앙이 밝고 주변이 어두운 스냅. Flash Snap은 플래시 설정을 바꾸지 않습니다. |
| FILM | My Lightroom 01 → Daylight, Amber 98 | 선명하고 따뜻한 여행 사진, 햇빛이 부드럽게 바랜 오후 |
| FILM | 신규 Quiet Green, Blue Hour | 차분한 녹색의 숲, 청색 그림자와 붉은 간판이 공존하는 밤거리 |
| FILM | 신규 Rose 160, Noir 400 | 장밋빛 중간톤 인물, 질감과 명암이 강한 흑백 |

[인물 비교](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.3.0-test.5/Portrait.jpg) · [풍경 비교](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.3.0-test.5/Landscape.jpg) · [야간 비교](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.3.0-test.5/Night.jpg) · [실내 비교](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.3.0-test.5/Interior.jpg) · [역광 비교](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.3.0-test.5/Backlight.jpg)

동일한 사진에 원본과 10종을 100%로 적용했습니다. 비교용 사진은 Unsplash의 [인물](https://images.unsplash.com/photo-1524504388940-b1c1722653e1?w=960&q=86&fit=max), [풍경](https://images.unsplash.com/photo-1470770841072-f978cf4d019e?w=960&q=86&fit=max), [야간](https://images.unsplash.com/photo-1519501025264-65ba15a82390?w=960&q=86&fit=max), [실내](https://images.unsplash.com/photo-1495474472287-4d71bcdd2085?w=960&q=86&fit=max), [역광](https://images.unsplash.com/photo-1470252649378-9c29740c9fa8?w=960&q=86&fit=max)입니다. 각 칸은 폭 492px로 축소한 뒤 앱의 사진 현상 코드를 거쳤습니다. 실기기 센서나 원본 해상도의 화질을 평가하는 자료로는 쓸 수 없습니다.

사진은 채널 혼합, 밝기별 곡선과 색조, 입자, 비네트, 국부 대비를 스타일마다 다르게 적용합니다. [Android 13 이상 AGSL](https://developer.android.com/develop/ui/views/graphics/agsl/using-agsl) 미리보기는 곡선과 질감까지 근사합니다. 미세 대비와 입자 위치는 저장본과 다릅니다. 구형 기기·셰이더 실패 시와 동영상·작은 썸네일은 색상 행렬 중심입니다. 원본에 각인과 테두리를 사용하지 않으면 별도 JPEG 재인코딩을 건너뜁니다.

## 디자인 참고

[Dazz](https://apps.apple.com/us/app/dazz-cam-vintage-camera/id1422471180)와 [OldRoll](https://apps.apple.com/us/app/oldroll-vintage-film-camera/id1570093460)의 기종별 구분, [NOMO](https://apps.apple.com/us/app/nomo-cam-point-and-shoot/id1362548649)의 간결한 촬영 동선, [Leica LUX](https://leica-camera.com/en-US/photography/leica-apps/leica-lux)의 사진 중심 배치를 비교했습니다. [GR III](https://www.ricoh-imaging.co.jp/english/products/gr-3/feature/03.html)의 이미지 컨트롤과 [PENTAX 17](https://www.ricoh-imaging.co.jp/english/products/pentax17/)의 다이얼을 참고해 조작 위치는 고정하고 재질·눈금·색 표현을 바꿨습니다.

## 검증과 남은 판단

- 검수 APK는 Android 7 이상, 버전 코드 5입니다. 1.2와 동일한 디버그 인증서를 확인했습니다. 테스트 20개 통과, Lint 오류 0건과 경고 14건입니다. 경고에는 플랫폼 스위치, 터치 접근성, 문자열 리소스 관련 권고가 포함됩니다.
- 원본 JPEG 바이트 보존, 4032×3024 시험 이미지의 출력 크기, EXIF 방향 8종, 저장 실패 시 원본 유지, 권한 거부와 복귀, 격자·각인·확인 스위치 관계, 앨범에서 사진 열기와 편집을 검사했습니다. 화면 크기 3종과 비율 3종에서 스타일 창을 열고 닫은 18개 배치를 검사했습니다.
- 자료에서 Before는 1.2의 에뮬레이터 화면입니다. Render는 Android 15용 Robolectric에서 실제 앱 뷰를 그린 화면입니다. 촬영 화면은 풍경 사진과 가상 줌 범위를 넣었고, 앨범은 테스트 이미지 캐시를 사용했습니다. 설정은 시트 영역만 캡처했습니다.
- 실기기 확인 전에는 일상용 출시를 보류합니다. 같은 위치에서 초광각부터 최대 배율까지 왕복하며 버튼·핀치·드래그와 저장 사진의 가장자리를 대조합니다. 어두운 곳의 플래시 OFF와 보조광, 근거리와 원거리 초점, EV, 전후면, 역광, 회전, 연사 중 저장, 영상 녹화·오디오, 발열 및 백그라운드 복귀도 실제 기기에서 확인해야 합니다.
- Android 9 에뮬레이터에서 업데이트 설치 성공과 버전 1.3.0, 이전 FILM 선택을 확인했습니다. [실제 실행 화면](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.3.0-test.5/Emulator-open-error.png)에서 카메라 열기에 실패했습니다. Android 시스템이 반복 재시작했고, 앱을 실행하지 않은 상태에서도 재현됐습니다. 로그에 시스템 위치 서비스 대기와 Watchdog 종료가 있었습니다. 앱 자체의 카메라 연결 문제도 배제하지 못했습니다. 이번 APK에서 정상 프리뷰, 배율 변경에 따른 실제 화각, 촬영·저장 성공은 미확인입니다.
