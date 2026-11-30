# LDLibUIAnimation

LDLib2용 플러그인 모드입니다. Unity의 Animator와 Animation 창처럼 UI 애니메이션을 다룰 수 있게 해줍니다.

- **`ui-animator` 요소**: 계층의 add 메뉴에서 animation 그룹 아래에 있습니다. 부모 요소와 그 하위 요소를 애니메이션합니다. 클립은 `.ui.nbt` 안에 함께 저장됩니다.
- **Animation 창**: 도프시트 형태의 타임라인입니다. 애니메이터를 선택한 뒤 인스펙터에서 **애니메이션 창 열기**를 누르면 열립니다.

## 에디터 사용법
1. UI 에디터에서 애니메이션할 요소의 **부모** 아래에 `ui-animator`를 추가합니다.
2. 인스펙터에서 **애니메이션 창 열기**를 누르고 툴바의 `+`로 클립을 만듭니다.
3. 계층에서 요소를 선택합니다. 아래 툴바에서 `property`를 고르고 `+ track`을 누릅니다. 재생 헤드 위치에 현재 값으로 첫 키가 생깁니다.
4. 키 편집:
   - 타임라인 더블클릭: 키 추가
   - 드래그: 이동 (프레임 단위로 스냅)
   - 우클릭: 삭제하거나 ease 지정
   - 클릭 후 오른쪽 인스펙터: time, ease, 값 수정 (값은 해당 속성의 기본 편집기로 수정)
5. 시간 조작:
   - 눈금자 클릭이나 드래그: 스크럽
   - 휠: 확대/축소
   - Shift+휠: 좌우 이동
   - `>`: 미리보기 재생
6. `+ event` 또는 Events 줄 더블클릭: 애니메이션 이벤트를 추가합니다.
7. 모든 편집은 Ctrl+Z로 되돌릴 수 있습니다. 저장은 UI 에디터 탭의 Save 버튼으로 합니다.

## 코드에서 사용
```kotlin
val animator = UIAnimator.find(ui.rootElement)!!
animator.play("open") { /* 끝났을 때 (ONCE 클립만) */ }
animator.onEvent { name, clip -> if (name == "sfx") playSound() }
animator.pause(); animator.resume(); animator.stop(); animator.stopAndReset()
animator.setTime(0.5f)
```
- `Play On Start`가 켜져 있으면 UI가 열릴 때 `Default Clip`이 자동으로 재생됩니다. 에디터 미리보기에서는 자동 재생되지 않습니다.
- Wrap 모드는 `once`, `loop`, `ping_pong` 중에서 고릅니다. 클립 speed를 음수로 두면 역재생됩니다.

## 테스트
`./gradlew :LDLibUIAnimation:runUiTest`를 실행하면 LDLib2 UI 시나리오(`AnimationWindowScenario`)가 숨겨진 클라이언트에서 실행됩니다. 이 시나리오는 실제 UI 에디터에서 클립 생성, 트랙 추가, 키 더블클릭, 스크럽, 드래그, Ctrl+Z/Y, 저장, 런타임 자동 재생과 이벤트 발생까지 22개 항목을 검사합니다. 실행이 끝나면 클라이언트가 스스로 종료됩니다. 리포트와 스크린샷은 `LDLibUIAnimation/run/ldlib2-uitest`에 저장됩니다.

## 바인딩 경로
트랙은 애니메이터 부모를 기준으로 한 경로로 요소를 찾습니다. 형제 사이에서 고유한 id가 있으면 그 id를 쓰고, 없으면 `#index`를 씁니다. 그래서 id를 지정해두면 요소 순서가 바뀌어도 바인딩이 유지됩니다.
