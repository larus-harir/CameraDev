# 무제 (미정)

### 프로젝트 소개

Flutter를 이용한 개인 카메라 앱 개발 프로젝트.

디지털카메라와 필름카메라의 느낌을 스마트폰에서도 사용해 보고 싶어서 시작했다.

사진과 동영상 촬영, 색감 필터, 프리셋 등의 기능을 구현했고, 추후 디자인이나 세부 기능들을 조금씩 개선해 나갈 예정이다.

### 개발 환경
- Flutter / Dart
- Android (추후 iOS)
- VS Code

### 비고

첫 번째 바이브 코딩 프로젝트.

AI의 도움을 받아 직접 구상하고 개발하면서, 이것저것 시도해 보는 중이다.

### Android 촬영 검수판

[무제 1.4 APK](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.4.0-test.6/Untitled.apk) · [조작 영상](https://raw.githubusercontent.com/larus-harir/CameraDev/gh-pages/downloads/v1.4.0-test.6/Final.mp4) · [검수 보고서 및 프로파일 비교](docs/untitled-1.4.md)

전면 재설계한 Android 앱은 [android-native](android-native)에서 빌드합니다. 기존 Flutter 프로젝트의 실행 경로는 유지됩니다. 두 앱의 테스트 설치 ID가 달라 비교할 수 있습니다.

JDK 17, Android SDK Platform 36과 Build Tools 35.0.0이 필요합니다. Android Studio에서 해당 폴더를 열거나 ANDROID_HOME을 지정하고 실행합니다.

```sh
cd android-native
./gradlew testDebugUnitTest lintDebug assembleDebug
./gradlew installDebug
```

Windows에서는 gradlew.bat을 사용합니다. 결과물은 `android-native/build/outputs/apk/debug/Untitled-debug.apk`입니다. 서명 키는 저장소에 포함하지 않습니다. [촬영 기획과 실기기 검수표](docs/camera-planner.md)를 참고하세요.
