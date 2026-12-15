# benefitalert-data

안드로이드 앱 **혜택알리미**(`com.delight.benefitalert`)가 받아 가는 지원사업 목록을 만드는 저장소입니다.

- 원본: 행정안전부 「대한민국 공공서비스(혜택) 정보」, 공공데이터포털 <https://www.data.go.kr/data/15113968/openapi.do> (이용허락범위 제한 없음)
- 하루 한 번(05:00 KST) GitHub Actions 가 원본 전체를 받아, 개인·가구 대상 사업만 앱이 쓰는 형식으로 바꿔 `gh-pages` 브랜치에 올립니다.
- 게시 주소: <https://delightfilm.github.io/benefitalert-data/v1/meta.json>
- 사용자 정보는 다루지 않습니다. 앱은 이 파일들을 받기만 하고, 사용자가 입력한 조건은 기기 밖으로 보내지 않습니다.
- 혜택알리미는 민간 앱이며 정부나 공공기관을 대표하지 않습니다.

## 구성

| 폴더 | 내용 |
|---|---|
| `core/` | 앱과 함께 쓰는 순수 Kotlin 코드: 지원사업 모델, 저장 형식(`ProgramBinary`, `ProgramJson`), 중계 파일 형식(`RelayFormat`) |
| `relay/` | 원본을 받아 변환하고(`Gov24Client`, `Gov24Mapper`), 어제 목록과 비교해 파일을 쓰는 프로그램(`Publisher`) |
| `.github/workflows/relay.yml` | 매일 실행되는 작업 |

## 게시 파일 (`v1/`)

| 파일 | 내용 |
|---|---|
| `meta.json` | 버전, 건수, 전체 파일과 변경분 목록(크기·SHA-256) |
| `full-<버전>.bin.gz` | 전체 목록 |
| `delta-<이전>-<버전>.json.gz` | 하루 동안 바뀐 사업과 없어진 사업. 최근 14개까지 둡니다 |

형식이 바뀌면 `v2/` 처럼 새 폴더를 씁니다.

## 직접 실행

```
GOV24_SERVICE_KEY=<인증키> ./gradlew :relay:run --args="--prev <게시된 폴더> --out <빈 폴더>"
```

인증키는 저장소 Actions 비밀값 `GOV24_SERVICE_KEY` 에 있습니다. 코드나 로그에 적지 않습니다.

문의: report@mypassmate.com
