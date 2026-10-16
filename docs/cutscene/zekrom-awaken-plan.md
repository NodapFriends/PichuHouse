# 제크로무 각성 컷씬 (Pokémon White "Zekrom Awakens") 구현 계획

## Context
레퍼런스 영상(46초, Pokémon White – 제크로무 각성)을 Cobblemon 환경(NeoForge 1.21.1 / Cobblemon 1.8.1 / LDLib2 2.2.42, PichuhouseClient + PichuhouseServer 멀티모듈)에서 인게임 실시간 컷씬으로 재현한다.
모델 애니메이션은 **GeckoLib**, VFX는 **Photon2(Photon Editor, LDLib2 기반 — 이미 의존성에 LDLib2가 있어 궁합이 좋음)**, 카메라는 아래 권장안을 사용한다. 목표는 "서버가 트리거 → 모든 관전 플레이어에게 동기화된 영화적 컷씬 → 실제 Cobblemon 제크로무 전투/포획으로 자연스럽게 이어짐".

---

## 1. 레퍼런스 분석 (샷 리스트 / 스토리보드)
프레임 샘플링으로 확인한 구성. 이 표가 Blockbench 타임라인·Photon 이펙트·사운드 큐의 기준 문서가 된다.

| # | 시간 | 샷 | 카메라 | 연출 요소 (FX/모델) |
|---|---|---|---|---|
| S1 | 0.0–2.5s | 페이드 인, 성(N의 성) 천장을 올려다봄 | 로우앵글 고정 → 미세 푸시인 | 블랙 페이드, 천장에 떠 있는 **다크스톤(검은 구체)** + 보라색 림 글로우 |
| S2 | 2.5–8s | 구체가 커지며 에너지 링 회전 | 구체로 천천히 돌리 인 | 보라색 에너지 링(트레일) 다수가 궤도 회전, 블룸 증가, 화면 전체가 보라빛으로 물듦 |
| S3 | 8–12s | 구체 내부로 진입 | 급격한 줌인(FOV 축소) | 화이트 스트릭(광선 리본), 구체가 화면을 가득 채움 |
| S4 | 13–17s | 껍질이 펼쳐지며 제크로무 출현 | 익스트림 클로즈업 컷 연속 | 날개/팔이 펼쳐짐, **붉은 눈이 뜨이는 클로즈업(17s)** — 쉐이크 소량 |
| S5 | 17–21s | 팔·날개를 크게 펼침 | 로우앵글, 약간의 롤 | 보라 배경 + 흰 광선 스트릭 지속 |
| S6 | 22–27s | 착지, 웅크린 자세 | 하이앵글 → 꼬리 발전기 클로즈업 | 착지 먼지/충격파, **꼬리 터빈(파란색) 점등·회전 시작** |
| S7 | 27.5s | 컷 | — | 순간 블랙 프레임(하드컷 전환) |
| S8 | 28–33s | 역광 실루엣 방전 | 로우앵글 정면 | 거대한 백색 플래시 + 방사형 번개 다수, 화면 노출 오버 |
| S9 | 33–36s | 머리 클로즈업 | 극단적 로우앵글 | 하늘/번개 배경, 잔여 스파크 |
| S10 | 36–39s | 와이드 – 성 내부 단상 위 제크로무 | 하이 와이드, 정지 | 공간 설정 샷(파란 카펫, 기둥) |
| S11 | 39–46s | 포효하며 카메라로 다가옴 | 아이레벨 → 푸시인, 쉐이크 | 포효 + 화면 흔들림 → 전투 전환 |

> 핵심 연출 문법: ① 빛(보라→백색)의 단계적 상승, ② 클로즈업 컷의 빠른 리듬, ③ 로우앵글로 위압감, ④ 하드컷/플래시로 클라이맥스 전환.

---

## 2. 필요한 항목(에셋)·기술 스택

### 2.1 모드/라이브러리
| 영역 | 선택 | 비고 |
|---|---|---|
| 모델/애니메이션 | **GeckoLib 4.x (NeoForge 1.21.1)** | 컷씬 전용 "퍼펫" 엔티티 + 다크스톤 엔티티. 서버 트리거 애니메이션(triggerAnim) 사용 |
| VFX | **Photon2 (2.1.x~2.2.x, NeoForge 1.21.1)** | LDLib2 의존 — 현재 `ldlib2_version=2.2.42`와 호환 버전 확인 필수 |
| 카메라 | **자체 구현 (권장)**, 대안 Lumiera | §3 참고 |
| 포스트 프로세스 | LDLib2 셰이더 모듈 또는 바닐라 `PostChain` 커스텀 | 블룸·비네팅·플래시·색수차·레터박스 |
| 연동 | Cobblemon API | 컷씬 종료 후 실제 `PokemonEntity` 스폰/전투 시작 |

### 2.2 에셋 목록
- **제크로무 컷씬용 GeckoLib 모델**: Cobblemon 기본 제크로무 지오(Bedrock geo, 사용 허가 확인됨)를 기반으로 Blockbench에서 GeckoLib 포맷으로 리깅 보강(눈꺼풀/동공 본, 날개 손가락 본, 꼬리 터빈 회전 본, 턱 본).
  - 텍스처: 기본 + **이미시브(glowmask)** 레이어(눈 붉은 빛, 꼬리 파란 발광) → GeckoLib `AutoGlowingGeoLayer` 사용.
- **다크스톤 모델**: 구체 + 껍질 조각(파열용 분리 본) + 이미시브 텍스처.
- **애니메이션 클립**(하나의 `.animation.json`에 연속 타임라인 또는 샷별 분리):
  `awaken_float` / `shell_break` / `unfold` / `eye_open` / `spread_wings` / `land` / `tail_charge` / `discharge` / `roar_approach`
- **Photon 이펙트(.fx)**:
  1. `darkstone_aura` – 보라 림 글로우 + 미세 파티클
  2. `energy_rings` – 궤도 트레일 링(회전, 반경 확대)
  3. `light_streaks` – 백색 리본/스트릭
  4. `shell_burst` – 껍질 파편 + 충격파 링
  5. `landing_dust` – 착지 먼지·바닥 충격파
  6. `tail_turbine` – 꼬리 발전기 점등/스파크
  7. `discharge_lightning` – 방사형 번개 + 코어 플래시 (클라이맥스)
  8. `ambient_sparks` – 잔여 전기 스파크
- **사운드**: 커스텀 `SoundEvent`들(웅웅거림, 껍질 균열, 충격, 방전, 포효, 브금). 원작 음원은 저작권 문제 — 자체 제작/라이선스 음원 사용 권장.
- **맵/세트**: N의 성 왕좌실 풍 빌드(타일 천장, 기둥, 파란 카펫 단상) — 구조물 NBT로 저장.

### 2.3 필요 스킬
- Blockbench(GeckoLib 플러그인) 리깅·키프레임 애니메이션, 이징 커브 감각
- Photon Editor 파티클/트레일/셰이더 머티리얼 설계
- 카메라 연출(샷 구성, 180도 규칙, 컷 리듬) – 레퍼런스 샷리스트 기반
- NeoForge 클라이언트 렌더 훅(이벤트/Mixin), 네트워크 페이로드
- Kotlin/Java 타임라인(틱 + partialTick 보간) 설계
- 사운드 디자인/타이밍(브금 비트에 컷 맞추기)

---

## 3. 카메라 무버 권장안

### 권장: "Blockbench 카메라 본" 방식 자체 구현
컷씬 모델(GeckoLib) 안에 **`camera` 본(로케이터)** 과 **`camera_target`(선택)** 을 함께 넣고, 제크로무 애니메이션과 **같은 Blockbench 타임라인에서 카메라를 키프레임**한다. 런타임에 GeckoLib 본의 월드 행렬을 읽어 마인크래프트 카메라에 적용.

**장점**
- 모델·카메라·이펙트 타이밍의 **단일 진실 원천(Single source of truth)** → 싱크가 절대 어긋나지 않음
- Blockbench 미리보기에서 카메라 시점까지 확인하며 연출 가능
- GeckoLib 이징/베지어 커브를 카메라에도 그대로 활용, 하드컷은 step 키프레임으로 표현
- 외부 모드 의존 없음, 멀티플레이 동기화가 단순(시작 틱만 공유)

**구현 포인트**
- 위치/회전: Mixin `Camera#setup` (TAIL)에서 `setPosition`/`setRotation` 덮어쓰기. 롤은 NeoForge `ViewportEvent.ComputeCameraAngles#setRoll`.
- FOV: `ViewportEvent.ComputeFov` — 본 스케일 X 채널 등을 FOV 채널로 재활용하거나 별도 JSON 커브.
- 본 월드 좌표: GeckoLib `GeoBone#setTrackingMatrices(true)` → `getWorldPosition()`/`getWorldSpaceMatrix()`.
- 쉐이크: 퍼린 노이즈 기반 트라우마 값(이벤트 키프레임 `shake:0.6`)을 카메라 최종 변환에 가산.
- 렌더 컬링: 카메라가 플레이어에서 멀어지므로 청크 로드/엔티티 컬링 확인, 플레이어 본인은 `renderHand`/1인칭 손 숨김.

### 대안
- **Lumiera** (NeoForge 1.21.1): JSON 키프레임 컷씬 + 카메라 모디파이어 API(Catmull-Rom/Bezier, FOV). 빠르게 프로토타이핑하기 좋지만 모델 애니메이션과 타이밍을 별도로 맞춰야 함.
- **Director's Camera**: 서버 주도, JSON/KubeJS 카메라 패스·쉐이크·스킵 지원. 코드 없이 쓰기엔 좋으나 세밀한 컷 연출 제어는 제한적.
- 결론: 프로토타입은 Lumiera로 샷 구도를 빠르게 잡고, 최종본은 카메라 본 방식으로 이식하는 것도 유효.

---

## 4. 아키텍처 설계

```
[Server] PichuhouseServer  (…server.cutscene)
  CutsceneCommand / 트리거(다크스톤 사용, 구역 진입)
    → CutsceneManager: 퍼펫 엔티티 스폰(ZekromCutsceneEntity, DarkStoneEntity)
    → S2C CutsceneStartPayload(id, anchorPos, startGameTime, viewers)
    → 종료 틱에 퍼펫 제거 → Cobblemon PokemonEntity 스폰 / 와일드 배틀 시작
[Client] PichuhouseClient  (…pichuhouse.cutscene)
  CutscenePlayer (타임라인: 틱 + partialTick)
    ├─ CameraController   (카메라 본 추적, 쉐이크, FOV, 롤)
    ├─ FxCueRunner        (이벤트 키프레임 → Photon 이펙트 스폰)
    ├─ SoundCueRunner     (사운드 키프레임 재생)
    ├─ ScreenFx           (레터박스, 페이드, 플래시, 비네팅, 블룸 강도)
    └─ InputLock/HUD      (입력 차단, HUD 숨김, 홀드-투-스킵)
```

- **타임라인 데이터**: `data/pichuhouse/cutscenes/zekrom_awaken.json` — 길이, 사용 애니메이션, 이벤트 큐(틱, 타입, 파라미터). GeckoLib `.animation.json`의 `sound_effects`/`particle_effects`/`timeline`(instruction) 키프레임을 읽어 **같은 파일 안에서** 이펙트 큐를 정의하는 방식 권장 (GeckoLib keyframe handler 콜백).
- **동기화**: 서버는 `startGameTime`만 전송, 클라이언트가 `level.gameTime + partialTick - start`로 위치 계산 → 지연 있어도 모든 클라가 동일 프레임.
- **엔티티**: 퍼펫은 서버 엔티티(다른 플레이어도 보임), AI 없음, 무적, 저장 안 함(`shouldBeSaved=false`).
- **Cobblemon 연동**: 종료 시 `PokemonProperties.parse("zekrom level=50")`로 엔티티 생성 → 퍼펫과 동일 위치/방향에 스폰 → 필요 시 배틀 빌더로 전투 시작. 퍼펫 최종 포즈와 Cobblemon 대기 포즈를 맞춰 전환 이질감 제거(전환 순간 플래시로 가림).
- **스킵/안전장치**: 홀드-투-스킵, 연결 끊김/차원 이동 시 즉시 종료 및 카메라 복구.

### 패키지 구조 — 모든 컷씬 코드는 `cutscene` 패키지에 집중
컷씬 관련 코드는 기존 `ui`/`commands` 등에 흩지 않고 모듈별 `cutscene` 패키지 하나에 몰아서 작성한다. 다른 패키지에서는 진입점(모드 초기화 시 `CutsceneRegistry.register(bus)` 한 줄, 커맨드 등록 한 줄)만 호출한다.

**Client** — `PichuhouseClient/src/main/kotlin/org/cupelt/pichuhouse/cutscene/`
```
cutscene/
├─ CutsceneClient.kt            # 클라 진입점: 이벤트/렌더러/페이로드 핸들러 등록
├─ CutscenePlayer.kt            # 타임라인 재생 (틱 + partialTick)
├─ camera/
│  ├─ CameraController.kt       # 카메라 본 추적, 롤, FOV
│  └─ CameraShake.kt            # 트라우마/퍼린 쉐이크
├─ fx/
│  ├─ FxCueRunner.kt            # 키프레임 이벤트 → Photon 이펙트 스폰
│  ├─ SoundCueRunner.kt
│  └─ ScreenFx.kt               # 레터박스, 페이드, 플래시, 비네팅, 블룸
├─ input/CutsceneInputLock.kt   # 입력 차단, HUD 숨김, 홀드-투-스킵
├─ render/
│  ├─ ZekromCutsceneRenderer.kt # GeckoLib GeoEntityRenderer + AutoGlowingGeoLayer
│  └─ DarkStoneRenderer.kt
└─ mixin/CameraMixin.java       # (Java 소스셋: src/main/java/org/cupelt/pichuhouse/cutscene/mixin/)
```
- Mixin은 전용 설정 `pichuhouse_client.cutscene.mixins.json`(package = `org.cupelt.pichuhouse.cutscene.mixin`)으로 분리해 `neoforge.mods.toml`에 등록.

**Server** — `PichuhouseServer/src/main/kotlin/org/cupelt/pichuhouse/server/cutscene/`
```
cutscene/
├─ CutsceneRegistry.kt          # 엔티티 타입·사운드 이벤트·페이로드 등록 (DeferredRegister)
├─ CutsceneManager.kt           # 재생 세션 관리, 퍼펫 스폰/제거, Cobblemon 전환
├─ CutsceneCommand.kt           # /pichuhouse cutscene play|stop  (CommandRegister에서 호출만)
├─ CutsceneDefinition.kt        # data/.../cutscenes/*.json 로더 (리로드 리스너)
├─ entity/
│  ├─ ZekromCutsceneEntity.kt   # GeoEntity, AI 없음, 무적, 미저장
│  └─ DarkStoneEntity.kt
└─ network/
   ├─ CutsceneStartPayload.kt   # 기존 CommonShopPayload.kt 패턴을 따름
   └─ CutsceneStopPayload.kt
```
- 엔티티/페이로드는 양쪽 모두 로드되어야 하므로 서버 모듈(공통)에 두고, 렌더링·카메라 등 클라 전용 코드만 클라 모듈 `cutscene`에 둔다.

**에셋** — 역시 `cutscene` 하위로 정리
- `assets/pichuhouse_client/{geo,animations,textures/entity}/cutscene/zekrom_awaken*.json|png`, `.../cutscene/dark_stone*`
- `assets/pichuhouse_client/fx/cutscene/*.fx`, `assets/pichuhouse_client/sounds/cutscene/*.ogg` + `sounds.json`
- `data/pichuhouse_server/cutscenes/zekrom_awaken.json`

**의존성**: 루트 `build.gradle`(GeckoLib, Photon2 maven 추가), `gradle.properties`(버전), 양쪽 `neoforge.mods.toml` dependency 항목

---

## 5. 작업 단계 (마일스톤)

1. **기반 셋업** – GeckoLib·Photon2 의존성 추가, LDLib2 버전 호환 확인, 런클라이언트에서 Photon 에디터 실행 확인.
2. **카메라 시스템 프로토타입** – Mixin + 하드코딩 스플라인으로 카메라 이동/롤/FOV/쉐이크 동작 확인, 입력 잠금·HUD 숨김·레터박스.
3. **네트워크/타임라인** – 서버 명령 `/pichuhouse cutscene play zekrom_awaken` → 페이로드 → 클라 타임라인 재생, 스킵/중단 처리.
4. **블록아웃(애니매틱)** – 큐브 대체 모델 + 카메라 본으로 S1~S11 전 샷의 구도/타이밍을 먼저 완성 (가장 중요: 여기서 연출을 확정).
5. **제크로무 모델·리깅·애니메이션** – 최종 모델 교체, 샷별 애니메이션 폴리싱, 이미시브 레이어.
6. **Photon 이펙트 제작** – §2.2의 8종 이펙트, 이벤트 키프레임에 연결.
7. **포스트 프로세스/화면 연출** – 보라 틴트→백색 노출, 블룸, 플래시, 블랙 컷, 비네팅.
8. **사운드 & 리듬 조정** – 컷을 사운드 비트에 맞춰 재타이밍.
9. **Cobblemon 연동** – 컷씬 종료 → 실제 제크로무 스폰/배틀 전환.
10. **최적화·QA** – 멀티플레이 2인 동시 관람, 저사양(파티클 수/셰이더 팩 Iris/Oculus 호환) 확인.

---

## 6. 리스크 & 체크 포인트
- **Photon2 ↔ LDLib2 버전 고정**: Photon2가 요구하는 LDLib2 버전과 현재 2.2.42가 다르면 함께 올려야 함(기존 LDLib UI 코드 회귀 확인).
- **셰이더팩(Iris/Oculus) 호환**: 커스텀 PostChain·Photon 블룸이 셰이더팩과 충돌 가능 → 셰이더팩 감지 시 대체 경로.
- **카메라 Mixin 충돌**: Camera Overhaul 등 카메라 모드와 충돌 가능 → 컷씬 중에만 개입.
- **원작 BGM/음향 저작권**.

---

## 7. 검증 방법
- `./gradlew :PichuhouseClient:runClient` (및 서버 런) 후 `/pichuhouse cutscene play zekrom_awaken` 실행 → 46초 전체 재생, 스킵, 종료 후 카메라/입력 정상 복구 확인.
- 레퍼런스 영상과 나란히 녹화(OBS)해 샷별 타이밍 비교표(S1~S11) 체크.
- 2클라이언트 접속 시 동시 재생 프레임 일치 및 퍼펫 엔티티 가시성 확인.
- F3 프레임 타임으로 클라이맥스(S8) 구간 FPS 저하 측정.

## 출처
- Lumiera: https://modrinth.com/mod/lumiera
- Director's Camera: https://www.curseforge.com/minecraft/mc-mods/directors-camera
- Photon Editor (1.21.1 NeoForge): https://modrinth.com/mod/photon-editor/version/mc1.21.1-2.0.4-neoforge
- GeckoLib 4 changes: https://github.com/bernie-g/geckolib/wiki/Geckolib-4-Changes
- Cobblemon Addon Creation: https://wiki.cobblemon.com/index.php/Template:Addon_Creation
