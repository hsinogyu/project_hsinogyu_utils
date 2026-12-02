# image_renamer

폴더 안의 이미지 파일을 수정한 날짜 순(오래된 순)으로 정렬해, 원하는 이름에 번호를 붙여 한 번에 바꾸는 Windows용 데스크톱 프로그램입니다.
확장자가 잘못되어 있어도 파일 헤더(매직 바이트)로 실제 형식을 판별해 올바른 확장자로 바꿉니다.

예: `IMG_8231.dat`, `photo(1).png`, `download` → `여행001.jpg`, `여행002.png`, `여행003.gif`

## 주의

파일 이름이 실제로 바뀌며, 바뀐 이름은 되돌릴 수 없습니다. 중요한 사진은 반드시 백업한 뒤 사용하세요.

## 주요 기능

- 매직 바이트로 실제 형식을 판별해 확장자를 바로잡음
- 수정한 날짜 기준 오름차순 정렬 (날짜가 같으면 원래 파일 이름순)
- 사용자 지정 이름 + 번호 (기본 3자리, 파일이 1000개 이상이면 자릿수 자동 확장)
- 임시 이름을 거치는 2단계 변경으로 기존 파일 이름과의 충돌 방지
- 다른 파일이 이미 쓰고 있는 이름은 건너뛰고 다음 번호 사용
- 임시 이름 단계에서 한 장이라도 실패하면 전부 원래 이름으로 되돌리고 중단
- 실행 전 확인 창, 작업 후 성공·실패·건너뛴 파일 수와 실패 이유 안내

## 지원 형식

JPG, PNG, GIF, BMP, WebP, HEIC, AVIF

- 이미지가 아닌 파일, 숨김 파일, 하위 폴더는 건드리지 않습니다.
- 선택한 폴더 바로 아래에 있는 파일만 처리합니다.

## 사용 방법

1. `ImageRenamer.exe` 실행 (만드는 방법은 [빌드 방법](#빌드-방법) 참고)
2. 사용할 파일 이름 입력 (예: `여행`)
3. 이미지가 들어 있는 폴더 선택
4. 확인 창에서 폴더와 이름 형식을 확인하고 `확인`
5. 결과 창에서 성공·실패 개수 확인

파일 이름에는 `\ / : * ? " < > |`와 탭 같은 제어 문자를 쓸 수 없습니다.

다른 프로그램이 사진을 열고 있어서 옮기지 못하면, 이미 옮긴 파일까지 원래 이름으로 되돌리고 작업을 취소합니다. 그 프로그램을 닫고 다시 실행하세요.

## 빌드 방법

요구 사항: JDK 21

프로젝트 폴더에서 PowerShell로 실행합니다. Gradle이 PC에 설치된 JDK 21을 찾아서 사용합니다.

```powershell
.\gradlew run              # 바로 실행 (창을 닫을 때까지 터미널이 기다림)
.\gradlew jar              # build/libs/ImageRenamer.jar 생성
.\gradlew clean jpackage   # 실행 파일 폴더 build/dist/ImageRenamer 생성
```

jar는 Java 21이 설치된 환경에서 바로 실행할 수 있습니다.

```powershell
java -jar build\libs\ImageRenamer.jar
```

`jpackage`로 만든 `ImageRenamer.exe`는 같은 폴더의 `app`, `runtime` 폴더와 함께 있어야 실행됩니다. 다른 PC로 옮길 때는 폴더째 압축하세요.

```powershell
Compress-Archive -Path build\dist\ImageRenamer -DestinationPath build\ImageRenamer-windows.zip
```

빌드 결과물(`build/`)은 저장소에 올리지 않습니다. 실행 파일이 필요하면 위 명령으로 직접 만듭니다.

참고

- 직접 만든 exe는 코드 서명이 없어서, Smart App Control이 켜진 PC에서는 실행이 차단될 수 있습니다. 이때는 `.\gradlew run`이나 `java -jar`로 실행하세요.
- Gradle이 JDK 21을 찾지 못하면 프로젝트 폴더에 `gradle.properties`를 만들고 JDK 경로를 적습니다. 경로에는 `\` 대신 `/`를 씁니다.

  ```properties
  org.gradle.java.installations.paths=C:/Program Files/Eclipse Adoptium/jdk-21.x.x-hotspot
  ```

## 프로젝트 구조

```
build.gradle                  빌드 설정 (실행용 jar, jpackage 태스크)
src/main/java/com/hsinogyu/
├─ Main.java                  UI (이름 입력, 폴더 선택, 확인, 진행·결과 안내)
├─ ImageRenamer.java          수집, 정렬, 2단계 이름 변경, 되돌리기
├─ ImageTypeDetector.java     매직 바이트로 이미지 형식 판별
└─ ImageInfo.java             이미지 파일 한 개의 정보
```

## 동작 방식

1. 입력한 이름으로 파일 경로를 만들 수 있는지 먼저 확인
2. 폴더 안 파일의 헤더를 읽어 이미지만 수집
3. 수정한 날짜 오름차순으로 정렬 (날짜가 같으면 원래 파일 이름순)
4. 모든 이미지를 임시 이름(UUID)으로 변경 (하나라도 실패하면 전부 되돌리고 중단)
5. 정렬 순서대로 `이름 + 번호 + 확장자`로 최종 변경 (다른 파일이 쓰는 이름이면 다음 번호, 변경에 실패한 파일은 원래 이름으로 복구)

이름 변경은 백그라운드 스레드(SwingWorker)에서 실행되고, 끝날 때까지 진행 창이 떠 있습니다.