# KG 이니시스 간편인증 Mock Server

Keycloak 연동 테스트를 위한 KG 이니시스 통합인증 시뮬레이터입니다.
이니시스 통합인증 가이드(카드본인확인, 출금동의)의 공통 흐름을 따릅니다. 간편인증 전용 가이드는 확인하지 못해 파라미터 이름, 서명 순서, 암호화 방식은 가정값입니다.

## 기능

- **실제와 같은 3단계 흐름**: 요청 form POST, 브라우저 리다이렉트로 결과 코드 전달, 서버 간 결과 조회
- **요청 검증**: `authHash`, 등록 도메인, 거래번호 중복, URL 128바이트 제한
- **결과 조회 1회 제한**: 재조회 시 9301
- **결과 암호화**: 이름, 생년월일, 휴대폰번호, CI 를 SEED 로 암호화하고 `mac` 을 붙임
- **실패 시나리오 선택**: 사용자 취소, 조회 만료(9300), `mac` 불일치
- **테스트 사용자 제공**: 5명의 미리 정의된 테스트 사용자와 직접 입력
- **같은 사람은 같은 CI**: 이름과 생년월일로 CI 를 만든다

## 실행 방법

```bash
# Maven 으로 직접 실행
mvn spring-boot:run

# 또는 JAR
mvn clean package
java -jar target/inicis-mock-server-1.0.0.jar
```

```bash
# Docker
docker build -t inicis-mock-server .
docker run -p 9091:9091 inicis-mock-server
```

브라우저에서 `http://localhost:9091` 로 접속하면 안내 페이지가 열립니다.

## 설정

### application.yml

```yaml
server:
  port: ${SERVER_PORT:9091}

inicis:
  mock:
    # 가맹점 목록. 요청의 authHash 검증에 apiKey 를 쓴다
    merchants:
      - mid: CIC12345678
        api-key: mock-api-key
    # successUrl/failUrl 호스트가 이 목록에 있어야 한다
    registered-domains:
      - localhost
    # 결과 필드 SEED 암호화 키/IV (각 16바이트). Keycloak IdP 설정의 seedKey, seedIv 와 같아야 한다
    seed-key: mockseedkey00001
    seed-iv: mockseediv000001
    # 인증 완료 후 결과를 조회할 수 있는 시간(초)
    result-ttl-seconds: 300
    # 결과 조회 URL(authReqUrl)의 기준 주소. Keycloak 서버(컨테이너)가 접근할 수 있는 주소
    lookup-base-url: ${MOCK_LOOKUP_BASE_URL:http://host.docker.internal:9091}
    # 자동 성공 모드 (false면 인증 화면에서 성공/실패 선택)
    auto-success: false
    # 인증 지연 시간 (밀리초)
    auth-delay-ms: 2000
```

Keycloak 이 Docker 컨테이너이고 이 서버가 호스트에서 실행되는 경우 `lookup-base-url` 의 `host.docker.internal` 이 컨테이너에서 해석되어야 합니다. keycloak-extension-spi 의 `docker/compose.yaml` 이 `extra_hosts` 로 연결합니다.

## Keycloak 연동 설정

Identity Providers 에서 `KG INICIS` provider 를 추가하고 아래 값을 입력합니다.

| 항목 | 값 |
|-----|-----|
| Alias | `kg-inicis` |
| Environment | `MOCK` |
| Merchant ID (MID) | `CIC12345678` |
| API Key | `mock-api-key` |
| SEED Key | `mockseedkey00001` |
| SEED IV | `mockseediv000001` |
| Authentication Request URL | `http://localhost:9091/ui/request` |
| Allowed Lookup Hosts | `host.docker.internal:9091` |
| Allow Phone Fallback | CI 가 아직 없는 기존 회원을 첫 연동할 때만 `true` |

## API 엔드포인트

### POST /ui/request

브라우저가 Keycloak 이 돌려준 자동 제출 form 으로 호출하는 인증 요청 엔드포인트입니다. 검증을 통과하면 인증 화면을 보여줍니다.

| 파라미터 | 설명 |
|---------|------|
| `MID` | 상점 ID |
| `mTxid` | 가맹점 거래번호 (20바이트 이하, 요청마다 유일) |
| `timestamp` | `yyyyMMddHHmmss` |
| `successUrl`, `failUrl` | 결과를 받을 URL (각 128바이트 이하, 호스트는 등록 도메인) |
| `flgFixedUser` | `N` |
| `authHash` | `SHA-256(MID + mTxid + timestamp + apiKey)` 소문자 hex |

오류 코드: 9002 필수 값 누락 또는 길이 초과, 9001 알 수 없는 상점, 9302 `authHash` 불일치, 9005 등록되지 않은 도메인, 9011 거래번호 중복.

### POST /ui/process

인증 화면에서 성공 또는 실패를 선택하면 호출됩니다. 브라우저를 `successUrl`/`failUrl` 로 리다이렉트하며 사용자 정보는 전달하지 않습니다.

```
successUrl&resultCode=0000&resultMsg=OK&authReqUrl={lookup-base-url}/api/result&txid={이니시스 거래 ID}
failUrl&resultCode=9100&resultMsg=사용자 인증 취소
```

### POST /api/result

가맹점 서버가 `authReqUrl` 로 호출하는 결과 조회 API 입니다. JSON 으로 요청합니다.

```json
{ "MID": "CIC12345678", "txid": "TX..." }
```

성공 응답:

```json
{
  "resultCode": "0000", "resultMsg": "OK",
  "txid": "TX...", "mTxid": "{가맹점 거래번호}", "signdate": "yyyyMMddHHmmss",
  "userNm": "{SEED}", "userBirthday": "{SEED}", "phoneNum": "{SEED}", "userCi": "{SEED}",
  "mac": "SHA-256(MID + signdate + userCi(암호문) + mTxid + txid)"
}
```

| 코드 | 의미 |
|------|------|
| 0000 | 정상 |
| 9002 | 필수 값 누락 |
| 9300 | 인증 기록 없음 또는 만료 |
| 9301 | 결과 조회는 1회만 가능 |
| 9302 | MID 불일치 |

SEED 는 CBC, PKCS7 패딩, Base64, 평문 EUC-KR 입니다.

## 인증 플로우

```
1. Keycloak 로그인 페이지에서 "간편인증" 클릭
2. Keycloak 이 거래번호를 만들고 자동 제출 form 을 반환
3. 브라우저가 POST /ui/request 로 인증 요청
4. 인증 화면에서 사용자 선택, 결과 조회 시나리오 선택 후 성공/실패
5. 브라우저가 Keycloak 의 result 엔드포인트로 이동 (결과 코드, authReqUrl, txid 만 전달)
6. Keycloak 서버가 authReqUrl 로 서버 간 결과 조회 (POST /api/result)
7. Keycloak 이 mac, 거래번호를 검증하고 복호화한 CI 로 회원 매칭 후 로그인
```

## 테스트 사용자 목록

| 이름 | 생년월일 | 휴대폰 번호 |
|-----|---------|-----------|
| 홍길동 | 19900101 | 01012345678 |
| 김철수 | 19850515 | 01087654321 |
| 이영희 | 19950303 | 01055556666 |
| 박민수 | 19881212 | 01099998888 |
| 정수진 | 19920707 | 01011112222 |

화면에서 이름, 생년월일, 휴대폰 번호를 직접 입력할 수도 있습니다. 이름과 생년월일이 같으면 CI 도 같습니다.

## 테스트 시나리오

| 시나리오 | 방법 | Keycloak 기대 결과 |
|---------|------|-------------------|
| 정상 인증 | 사용자 선택 후 인증 성공 | 로그인 또는 계정 연동 화면 |
| 인증 취소 | 인증 실패 선택 | 본인인증 실패 메시지 |
| 조회 만료 | 시나리오 "조회 만료" 선택 후 성공 | 결과 확인 실패 메시지 |
| mac 불일치 | 시나리오 "무결성 값(mac) 불일치" 선택 후 성공 | 결과 확인 실패 메시지 |
| 미가입 사용자 | 가입되지 않은 이름과 번호로 성공 | 등록되지 않은 사용자 메시지 |
| 결과 재사용 | 성공 후 같은 result URL 재호출 | 400 |

## 로그 확인

모든 요청을 콘솔에 로깅합니다. 사용자 이름, 생년월일, 전화번호, CI 는 로그에 남기지 않습니다.

```
Auth request received. mid=CIC12345678, tradeId=Roj17l2lLfjHZEXy9wI0
Auth succeeded. tradeId=Roj17l2lLfjHZEXy9wI0, scenario=NORMAL
Result looked up. tradeId=Roj17l2lLfjHZEXy9wI0, scenario=NORMAL
```

## 트러블슈팅

### Keycloak 에서 "결과를 확인하지 못했습니다"

Keycloak 로그의 `Inicis result verification failed. reason=...` 를 확인합니다.

- `Lookup request failed`: Keycloak 서버가 `lookup-base-url` 에 접근하지 못함. 컨테이너에서 `host.docker.internal` 이 해석되는지 확인
- `Inicis lookup URL is not allowed`: IdP 의 Allowed Lookup Hosts 에 `lookup-base-url` 의 호스트와 포트가 없음
- `Lookup integrity value does not match`: 시나리오 선택이 "mac 불일치"이거나 MID, API Key, SEED 설정이 Keycloak 과 다름

### 인증 요청에서 오류 화면

화면에 표시된 코드를 위 오류 코드 표와 대조합니다. 9302 는 IdP 의 API Key 가 `merchants` 의 `api-key` 와 다른 경우, 9005 는 Keycloak 호스트가 `registered-domains` 에 없는 경우입니다.

### 포트 사용 확인

```bash
lsof -iTCP:9091 -sTCP:LISTEN -n -P
```

## 프로젝트 구조

```
inicis-mock-server/
├── pom.xml
├── README.md
└── src/
    ├── main/
    │   ├── java/com/example/inicis/mock/
    │   │   ├── InicisMockServerApplication.java
    │   │   ├── config/        MockProperties, MockConfig
    │   │   ├── controller/    InicisMockController
    │   │   ├── model/         MockTransaction, MockResultCodes, LookupScenario
    │   │   └── service/       MockSigner, MockSeedCipher, MockTransactionStore, MockAuthService
    │   └── resources/
    │       ├── application.yml
    │       └── templates/     index.html, auth.html, error.html
    └── test/                  서명/암호화 벡터 테스트, 전체 흐름 테스트
```

## 개발 환경

- Java 17
- Spring Boot 3.2.0
- Thymeleaf
- Lombok
- BouncyCastle (SEED)
- Maven

## 주의사항

- **테스트 전용**: 이 서버는 개발/테스트 환경에서만 사용하세요
- **실제 인증 없음**: 실제 본인확인은 수행되지 않습니다
- **보안**: 실제 환경에서는 절대 사용하지 마세요

## 라이선스

MIT License
