# Fox Model Loader: Revival

<img src="common/src/main/resources/foxmodelloader.png" alt="Fox Model Loader: Revival" width="160">

Fox Model Loader: Revival는 Sparkle Morpher **1.2.9**의 계보를 이어가는 프로젝트입니다. 모드 ID와 리소스 네임스페이스는 `foxmodelloader`입니다. 기존 Minecraft 서버 동기화 아키텍처를 유지하므로 멀티플레이 모델 공유에는 서버와 클라이언트 모두 모드를 설치해야 합니다. 개별 모델 ID와 `.ysm` 형식은 유지됩니다.

중국어 공식 명칭: **绯绯狐的模型加载器：复兴**.
현재 릴리스 **2.2.0** — Fabric과 NeoForge를 하나의 소스 트리와 하나의 Gradle 빌드로 통합한 멀티 로더 릴리스입니다.

> [English](README.md) | [中文](README_zh.md) | [日本語](README_ja.md) | **한국어**

**QQ:** 1104823534 | **Discord:** [Discord 가입](https://discord.gg/3KqK7USF39) | **Patreon:** [cw/Soid211](https://www.patreon.com/cw/Soid211) | **Afdian:** [Micaftic](https://afdian.com/a/Micaftic)

Minecraft 종합 커스텀 모델 로더. 플레이어에게 커스텀 모델, 애니메이션, 사운드 이펙트를 장착——그 블록 캐릭터에게 작별을 고하세요.

> 이것은**종합 모델 로더**입니다. 현재 `.ysm` 형식(OpenYSM 기반, MIT 라이선스)과 `.bbmodel` 형식(Blockbench)을 지원하며, 향후 다른 주류 모델 형식에 대한 지원을 추가할 예정입니다.

---

## 릴리스 정책 (Release Policy)

프로젝트는 **분기별 LTS 스타일 업데이트**를 따르며, 매 분기 한 번의 기능 릴리스를 계획합니다. 필요한 경우 분기 릴리스 사이에도 심각한 버그, 호환성 문제 또는 보안 문제를 수정하는 유지보수 릴리스를 제공합니다.

이 릴리스 주기는 의도적으로 선택한 것입니다. 잦은 기능 업데이트보다 안정성, 호환성, 서버 배포의 예측 가능성을 우선합니다.

버전 이력, 릴리스 노트와 변경 로그는 주로 [Releases](https://github.com/sdf123098/Fox-Model-Loader/releases)에 기록합니다.

## 프로젝트 역사 (Project History)

Fox Model Loader는 원래 Sparkle Morpher로 발전했습니다. Sparkle Morpher **1.2.9** 이후 개발 방향이 갈라졌으며, Fox Model Loader는 **2.0**부터 **Revival**이라는 이름으로 유지보수를 재개했습니다. 기존 Minecraft 서버 동기화 아키텍처를 이어갑니다.

## 기능

### 커스텀 플레이어 모델 & 스킨

기본 플레이어 모델을 완전히 커스텀된 3D 모델로 교체합니다. 모든 커스텀 모델은 멀티플레이어에서**다른 플레이어에게도 보입니다**.

### 모델 형식 지원

- **`.ysm`** — OpenYSM/YSMParser 기반 네이티브 형식. 완전한 스켈레탈 모델과 가중치 애니메이션을 지원합니다.
- **`.bbmodel`** — Blockbench 프로젝트 파일을 직접 임포트. 메쉬 삼각화(N각형 팬 삼각화), UV 정규화, 면 회전, 인플레이트 확장, 내장 Base64 텍스처 추출, PNG IHDR 헤더 파싱을 지원합니다.
- **Figura 아바타 아카이브** — Figura `.zip` 패키지를 직접 임포트. 내장 `ZipModelSniffer`가 YSM 폴더, Figura 아바타, 일반 BBModel ZIP을 자동 감지 및 분기합니다.

### 애니메이션 시스템

- **애니메이션 캐러셀**（기본 키: Z）— 라디얼 메뉴로 현재 모델의 애니메이션을 빠르게 전환.
- **애니메이션 컨트롤러** — 스테이트 머신 기반 애니메이션 컨트롤러를 완전 지원. `loop`（루프）、`once`（원샷）、`hold`（홀드） 재생 모드 지원.
- **Molang 표현식** — 데이터 포인트가 원시 수치와 Molang 표현식 문자열 모두를 지원하여 동적 애니메이션 블렌딩을 구현.

### 사운드 이펙트

모델 내장 보이스라인과 사운드 이펙트를 스킬이나 액션으로 트리거 재생. **Opus** 오디오는 내장 Java Concentus 디코더로 재생합니다.

### 멀티 모델 관리

- 로컬 파일, 디렉토리 또는 URL에서 모델 임포트. 가속 다운로드 지원.
- 그룹화와 즐겨찾기로 모델 정리.
- 자동 디렉토리 스캔으로 `.ysm`、`.zip`、`.bbmodel` 파일 인식.

### 서버 사이드 기능

- 서버 운영자가 모델 매니페스트를 정의하고 클라이언트에 배포 가능.
- 설정 가능한 블랙리스트(`config/foxmodelloader/blacklist.txt`)로 특정 모델 제한.
- Cardinal Components 엔티티 데이터를 통한 클라이언트-서버 간 모델 상태 동기화.

### 모드 호환성

호환성은 Minecraft 버전, 로더와 상대 모드 버전에 따라 달라집니다. 현재 어댑터 상태:

| 모드 | 현재 상태 |
| --- | --- |
| Carpet / 가짜 플레이어 모드 | 런타임 클래스로 식별하고 서버 권한에 따라 모델을 선택합니다. 각 이식판은 해당 버전에서 검증해야 합니다. |
| Sodium | Minecraft 렌더링 경로를 사용하며 Sodium 전용 Mixin은 없습니다. 모든 렌더링 조합의 실제 게임 검증을 의미하지는 않습니다. |
| Iris | 셰이더 팩과 그림자 패스를 선택적으로 감지합니다. Fabric 26.x는 리플렉션을 사용하며 Iris API 클래스를 포함하지 않습니다. |
| ParCool | NeoForge에는 호환 `Parkourability` API의 동작 어댑터가 있습니다. Fabric은 비활성 자리표시자 구현입니다. |
| Better Combat, Create, Curios 등 | 일부 기존 어댑터는 자리표시자입니다. 클래스 이름만으로 완전한 통합을 보장하지 않습니다. |

로더 차이, Mod ID 이전과 검증 범위는 [호환성 설명](MOD_ID_COMPATIBILITY.md)을 참조하세요. 함께 설치할 수 있는 것과 전용 애니메이션·장비 슬롯을 지원하는 것은 서로 다른 호환성입니다.

### 현재 릴리스 대상

현재 릴리스 대상은 Minecraft 1.21.1, 26.1.2, 26.2의 Fabric 및 NeoForge입니다. 지원 버전과 다운로드는 [Releases](https://github.com/sdf123098/Fox-Model-Loader/releases)를 확인하세요.

| 변형 | 로더 | Minecraft |
| --- | --- | --- |
| Fox-Model-Loader-Fa1.21.1 | Fabric | 1.21.1 |
| Fox-Model-Loader-Fa26.1.2 | Fabric | 26.1.2 |
| Fox-Model-Loader-Fa26.2 | Fabric | 26.2 |
| Fox-Model-Loader-Neo1.21.1 | NeoForge | 1.21.1 |
| Fox-Model-Loader-Neo26.1.2 | NeoForge | 26.1.2 |
| Fox-Model-Loader-Neo26.2 | NeoForge | 26.2 |

---

## 작동 원리

### 모델 임포트 파이프라인

모델 파일을 임포트하면 Fox Model Loader: Revival가 지능형 처리 파이프라인을 실행합니다:

1. **ZIP 스니핑** — 아카이브를 콘텐츠로 분류: YSM 폴더、Figura 아바타(`avatar.json` + `.bbmodel` 포함)、일반 BBModel ZIP 또는 미지정.
2. **파싱** — `.ysm` 파일은 YSMParser로 처리. `.bbmodel` 파일은 내장 `BBModelParser`로 아웃라인 트리、큐브/메쉬 요소、텍스처、애니메이션、컨트롤러 상태를 처리.
3. **변환** — 파싱된 데이터를 엔진 내부 `RawGeometry` 형식으로 변환. N 정점 메쉬 면은 팬 삼각화로 처리、UV 좌표는 텍스처 해상도로 정규화、ZIP 내부의 외부 PNG 텍스처는 내장 Base64 소스보다 우선.
4. **렌더링** — 변환된 모델이 활성화되면 바닐라 플레이어 렌더러를 대체하고、기본 플레이어 모델을 자동 숨김.

### BBModel 호환성

Blockbench 형식을 완전 지원:

- 아웃라인 트리의 중첩된 본 계층과 부모-자식 관계
- 큐브 및 메쉬 요소의 올바른 면 UV 매핑
- 내장 텍스처(Base64)의 PNG 헤더 크기 감지
- 애니메이션 재생과 루프 모드 매핑
- Blockbench 5 "free" 형식 호환（슬림 아웃라인 노드 + `groups[]` 폴백）
- 고아 요소 처리（참조되지 않는 요소를 기본 본에 자동 할당）

---

## 아키텍처

Fox Model Loader: Revival는**공통 코어 + 플랫폼 어댑터**계층 아키텍처를 채택:

- **`common`** — 모든 변형이 공유하는 코어 로직: 모델 파싱、메쉬 처리、ZIP 스니핑、애니메이션 컨트롤러、오디오 디코딩、Molang 평가.
- **`fabric`** / **`neoforge`** — 초기화、네트워킹、컴포넌트 등록、렌더링 훅을 처리하는 플랫폼별 어댑터.
- **네이티브 렌더러** — 이 저장소에서 다시 빌드한 SIMD 가속. [소스 및 빌드 정보](NATIVE_SOURCES.md).

---

## 의존성

빌드 변형에 따라 다릅니다——자세한 내용은 `mods.toml`(NeoForge) 또는 `fabric.mod.json`(Fabric)을 참조하세요. Fabric 변형은 Fabric API를 별도로 설치해야 합니다. 다른 의존성은 Jar-in-Jar으로 번들링됩니다.

---

## 크레딧 & 라이선스

- [OpenYSM](https://github.com/OpenYSM)(MIT 라이선스)을 기반으로 개발.
- `.ysm` 모델 파싱에 [OpenYSMDev/YSMParser](https://github.com/OpenYSMDev/YSMParser)(MIT) 사용.
- 기본 모델 라이브러리: [sdf123098/YSM-Model](https://github.com/sdf123098/YSM-Model).
- Blockbench 형식은 [JannisX11/Blockbench](https://github.com/JannisX11/blockbench)에 의해 개발.

**라이선스:** MIT

## 빌드

1.21.1은 Java 21, 26.x는 Java 25를 사용합니다. 표준 배포판은 `./gradlew build`, Java 대체 배포판은 `./gradlew build -Pdist=curseforge`로 빌드합니다. 표준 배포판에는 다시 빌드한 SIMD 렌더러를 포함하며, CurseForge 배포판에는 이 프로젝트의 네이티브 라이브러리를 포함하지 않습니다. 네이티브 대상 6개의 재빌드: `python scripts/rebuild-natives.py --zig <zig.exe> --ndk <Android NDK root>`. [네이티브 소스 및 빌드 정보](NATIVE_SOURCES.md)를 참조하세요.
