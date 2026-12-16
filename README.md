# 글·댓글 API로 배우는 인증과 인가 (Spring Boot)

Spring Boot로 만든 **글·댓글 REST API**에 **"누가 썼는지"를 붙이고, 그 사람이 진짜 본인인지 확인(인증)하고, 그 일을 할 권한이 있는지 확인(인가)하는 과정**을 단계별로 쌓아 올린 연습 프로젝트입니다.

이 문서는 코드를 처음 보는 사람이 **커밋을 하나씩 따라가며** 인증·인가를 이해할 수 있도록 쓴 튜토리얼입니다.

- 1단계: **글을 쓸 때 `apiKey`로 작성자를 인증한다.**
- 2단계: **회원가입·로그인으로 apiKey를 받고, `Authorization: Bearer` 헤더에 담아 보낸다.**
- 3단계: 글·댓글의 **수정·삭제 권한 체크(인가)**, 인증 코드를 `Rq` 한 곳으로 모으기, 내 정보 API
- 4단계: **HttpOnly 쿠키**로 apiKey를 주고받기, 로그아웃
- 5단계: **JWT 액세스 토큰**을 발급하고, DB 조회 없이 검증할 수 있는 토큰으로 인증
- 6단계: 토큰만으로 회원 객체 만들기(DB 조회 0번), 무효한 토큰 **자동 재발급**, **관리자 전용 API**
- 7단계: **Spring Security** 도입, 비밀번호 **BCrypt 암호화**, 인증을 **필터**에서 처리
- 8단계: 인증 결과를 **Spring Security에 등록**(`SecurityUser`, `ROLE_ADMIN`), 주소별 접근 규칙을 **`SecurityConfig` 한곳**에서 관리, `Rq`는 필터가 넣어 준 회원을 꺼내 쓰기만
- 9단계: 회원 정보를 **`SecurityContext` 한 곳**에만 두기, 에러 응답을 `ObjectMapper`로, **쿠키 보안 강화**(`Secure`, `SameSite`), **CORS**를 보안 단계로, 테스트는 `@WithUserDetails`
- 커밋 하나가 학습 단계 하나입니다. 커밋마다 `001` ~ `092` 태그가 붙어 있어서, 원하는 단계로 코드를 되돌려 가며 공부할 수 있습니다.

---

## 목차

1. [빠르게 실행해 보기](#1-빠르게-실행해-보기)
2. [기술 스택](#2-기술-스택)
3. [폴더 구조](#3-폴더-구조)
4. [데이터 모델과 샘플 데이터](#4-데이터-모델과-샘플-데이터)
5. [API 목록](#5-api-목록)
6. [응답 규칙: RsData와 resultCode](#6-응답-규칙-rsdata와-resultcode)
7. [인증이 발전해 온 과정 (핵심)](#7-인증이-발전해-온-과정-핵심)
8. [인가: 권한 체크](#8-인가-권한-체크)
9. [Rq: 요청마다 "지금 누구인가"를 알려 주는 도우미](#9-rq-요청마다-지금-누구인가를-알려-주는-도우미)
10. [쿠키와 XSS, HttpOnly](#10-쿠키와-xss-httponly)
11. [JWT 액세스 토큰](#11-jwt-액세스-토큰)
12. [관리자 API: 역할로 막기](#12-관리자-api-역할로-막기)
13. [비밀번호 암호화 (BCrypt)](#13-비밀번호-암호화-bcrypt)
14. [Spring Security와 인증 필터](#14-spring-security와-인증-필터)
15. [Postman과 Swagger로 테스트하기](#15-postman과-swagger로-테스트하기)
16. [커밋별 학습 가이드](#16-커밋별-학습-가이드)
17. [테스트](#17-테스트)
18. [알려진 문제와 남은 한계](#18-알려진-문제와-남은-한계)
19. [자주 겪는 문제](#19-자주-겪는-문제)

---

## 1. 빠르게 실행해 보기

**필요한 것:** JDK 25 (Gradle은 동봉된 `gradlew`가 알아서 받습니다)

```bash
git clone https://github.com/Minse5k/p-14181-2-practice.git
cd p-14181-2-practice
./gradlew bootRun
```

| 주소 | 내용 |
|---|---|
| http://localhost:8080 | 홈 화면 (API 문서 링크) |
| http://localhost:8080/swagger-ui/index.html | Swagger API 문서. 오른쪽 위 **Authorize** 버튼으로 로그인 정보를 넣고 바로 요청을 보낼 수 있습니다 |
| http://localhost:8080/h2-console | DB 내용을 직접 보는 화면 (JDBC URL: `jdbc:h2:./db_dev`, 사용자 `sa`, 비밀번호 없음) |

### 가장 쉬운 방법: 샘플 회원의 apiKey = username

개발·테스트 환경에서는 샘플 회원(admin, user1~3, system)의 apiKey가 **username과 같습니다.** 로그인하지 않고 바로 쓸 수 있습니다.

```bash
curl -X POST http://localhost:8080/api/v1/posts \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer user1" \
  -d '{"title": "제목입니다", "content": "내용입니다"}'
```

> 예전 단계에서 만든 `db_dev.mv.db`가 남아 있으면 샘플 회원의 apiKey가 무작위 값이거나 비밀번호가 평문이라 `Bearer user1`과 로그인이 통하지 않습니다. 앱을 끄고 DB 파일을 지운 뒤 다시 실행하세요([19번 항목](#19-자주-겪는-문제)).

### 로그인해서 쓰기

1. 로그인합니다. 응답 본문으로 `apiKey`와 `accessToken`을 받고, 같은 값이 **쿠키**로도 내려옵니다.
   ```bash
   curl -i -X POST http://localhost:8080/api/v1/members/login \
     -H "Content-Type: application/json" \
     -d '{"username": "user1", "password": "1234"}'
   ```
   ```
   Set-Cookie: apiKey=user1; Expires=...; Max-Age=31536000; Domain=localhost; Path=/; Secure; HttpOnly; SameSite=Strict
   Set-Cookie: accessToken=eyJhbGciOiJIUzUxMiJ9....; Expires=...; Max-Age=31536000; Domain=localhost; Path=/; Secure; HttpOnly; SameSite=Strict

   {"resultCode":"200-1","msg":"유저1님 환영합니다.",
    "data":{"item":{"id":3,...,"name":"유저1"},"apiKey":"user1","accessToken":"eyJhbGciOiJIUzUxMiJ9...."}}
   ```
2. 글을 씁니다. 인증 정보는 세 가지 중 아무 방법으로나 보낼 수 있습니다.
   ```bash
   # (가) apiKey만
   -H "Authorization: Bearer user1"
   # (나) apiKey + accessToken (형식: Bearer {apiKey} {accessToken})
   -H "Authorization: Bearer user1 eyJhbGciOiJIUzUxMiJ9...."
   # (다) 쿠키 (브라우저는 로그인 때 받은 쿠키를 자동으로 보냅니다)
   -H "Cookie: apiKey=user1; accessToken=eyJhbGciOiJIUzUxMiJ9...."
   ```
3. 내 정보 확인: `GET /api/v1/members/me`
4. 로그아웃: `DELETE /api/v1/members/logout` → 두 쿠키가 지워집니다.
5. 관리자 API: `Authorization: Bearer admin`으로 `GET /api/v1/adm/members`, `GET /api/v1/adm/posts/count`

> accessToken이 만료(20분)됐거나 망가졌는데 apiKey가 맞으면, 서버가 **새 accessToken을 발급**해서 응답의 `Set-Cookie`와 `Authorization` 헤더로 줍니다([9번 항목](#인증-순서-076까지는-rqgetactor-안에-077부터는-인증-필터-안에)).

---

## 2. 기술 스택

| 분류 | 사용 기술 |
|---|---|
| 언어 / 빌드 | Java 25, Gradle (Kotlin DSL, `build.gradle.kts`) |
| 프레임워크 | Spring Boot 4.2.0 (Web MVC, Data JPA, Validation) |
| DB | H2 (개발: 파일 `./db_dev`, 테스트: 메모리 `db_test`) |
| JWT | jjwt 0.13.0 (`jjwt-api`, `jjwt-impl`, `jjwt-jackson`) |
| 보안 | Spring Security (필터 체인, BCrypt `PasswordEncoder`) |
| 기타 | Lombok, DevTools, springdoc-openapi (Swagger UI) |

설정 파일은 `src/main/resources`에 있습니다.

- `application.yaml`: 공통 설정. 기본 프로필은 `dev`. 실행되는 SQL과 바인딩 값을 로그로 보여 줍니다. 049부터 JWT 설정이, 066부터 `com.back: DEBUG` 로그 설정이 들어 있습니다.
  ```yaml
  custom:
    jwt:
      secretKey: abcdefghijklmnopqrstuvwxyz0123456789...   # 연습용 값
    accessToken:
      expirationSeconds: "#{60*20}"                       # 20분
  ```
- `application-dev.yaml`: 파일 DB (`./db_dev`)
- `application-test.yaml`: 메모리 DB (테스트가 끝나면 사라짐)

> **주의:** 이 비밀키는 학습용으로 공개 저장소에 그대로 둔 연습용 값입니다. 실제 서비스에서는 비밀키를 코드나 공개 설정 파일에 두지 말고 환경 변수 등으로 따로 관리해야 합니다. 비밀키를 아는 사람은 누구든 "진짜" 토큰을 만들 수 있기 때문입니다.

---

## 3. 폴더 구조

```
com.back
├── domain
│   ├── home/home/controller            # 홈 화면
│   ├── member/member
│   │   ├── controller                  #   /api/v1/members (가입, 로그인, 내 정보, 로그아웃)
│   │   │                               #   /api/v1/adm/members (관리자: 회원 목록·단건)
│   │   ├── dto/MemberDto               #   응답용 회원 정보 (비밀번호·apiKey 제외)
│   │   ├── dto/MemberWithUsernameDto   #   + username (내 정보, 관리자 화면용)
│   │   ├── entity/Member               #   username, password(BCrypt), nickname, apiKey, isAdmin(), getAuthorities()
│   │   ├── repository                  #   findByUsername, findByApiKey
│   │   └── service
│   │       ├── MemberService           #   가입(비밀번호 암호화), 비밀번호 확인, 조회, 토큰 발급·해석 창구
│   │       └── AuthTokenService        #   JWT 액세스 토큰 만들기·해석하기
│   └── post
│       ├── post                        # 글 (entity에 권한 체크 메서드), /api/v1/adm/posts (관리자: 글 개수)
│       └── postComment                 # 댓글 (entity에 권한 체크 메서드)
├── global
│   ├── app/AppConfig                   # 지금 dev/test/prod 중 무엇인지 알려 줌, PasswordEncoder 빈, Ut.json에 ObjectMapper 전달
│   ├── aspect/ResponseAspect           # RsData의 코드대로 HTTP 상태 코드를 맞춰 줌
│   ├── exception/ServiceException      # "401-1" 같은 결과 코드를 담는 예외
│   ├── globalExceptionHandler          # 예외를 깔끔한 JSON 응답으로 바꿔 줌
│   ├── initData/BaseInitData           # 앱 시작 시 샘플 데이터 생성
│   ├── jpa/entity/BaseEntity           # id, 생성일, 수정일 공통 필드
│   ├── rq/Rq                           # 요청에서 "지금 누구인가"를 꺼내 줌, 쿠키 굽기·지우기
│   ├── rsData/RsData                   # 공통 응답 형식
│   ├── security/SecurityConfig         # Spring Security 설정 (주소별 규칙표, 401·403 JSON, CORS)
│   ├── security/CustomAuthenticationFilter # 컨트롤러 전에 apiKey·accessToken 확인, 재발급
│   ├── security/SecurityUser           # Spring Security에 등록하는 회원 정보 (번호, 아이디, 이름, 권한)
│   ├── security/CustomUserDetailsService # 아이디로 SecurityUser 찾기 (테스트의 @WithUserDetails가 사용)
│   └── springDoc                       # Swagger 설정 (Bearer 로그인 버튼)
└── standard/util/Ut                    # Ut.jwt (토큰), Ut.json (객체 → JSON)
```

**한 요청이 흘러가는 순서 (현재):**
`CustomAuthenticationFilter`(인증 정보가 있으면 먼저 확인, 틀리면 여기서 401) → `SecurityConfig` 규칙표(로그인이 필요한가, 관리자만인가) → `Controller` → `rq.getActor()`로 확인된 회원 꺼내기 → `entity.checkActorCanXxx(actor)`로 "내 글인가" 확인(인가) → `Service` → `Repository` → 응답은 **DTO**로

---

## 4. 데이터 모델과 샘플 데이터

```
Member (회원) 1 ──── N Post (글)
Member (회원) 1 ──── N PostComment (댓글)
Post   (글)   1 ──── N PostComment (댓글)
```

- 글과 댓글은 모두 `author`(작성자)로 `Member`를 가리킵니다. `@ManyToOne(fetch = LAZY)`라서 작성자 정보가 실제로 필요할 때 불러옵니다.
- 모든 엔티티는 `BaseEntity`를 상속해서 `id`, `createDate`, `modifyDate`를 가집니다.

### 샘플 데이터 (`BaseInitData`)

앱이 시작될 때 DB가 비어 있으면 만듭니다. 이미 데이터가 있으면 건너뜁니다.

| id | username | password | nickname | apiKey (개발·테스트) | 관리자 |
|---|---|---|---|---|---|
| 1 | system | 1234 | 시스템 | `system` | O |
| 2 | admin | 1234 | 관리자 | `admin` | O |
| 3 | user1 | 1234 | 유저1 | `user1` | |
| 4 | user2 | 1234 | 유저2 | `user2` | |
| 5 | user3 | 1234 | 유저3 | `user3` | |

- 새로 가입한 회원의 apiKey는 여전히 무작위 UUID입니다.
- 064부터 비밀번호는 DB에 `1234`가 아니라 `$2a$10$...` 같은 **BCrypt 해시**로 저장됩니다. 로그인할 때 입력하는 값은 그대로 `1234`입니다.

| 글 | 작성자 | 댓글 (작성자) |
|---|---|---|
| 1번 "제목 1" | user1 | 1-1 (user1), 1-2 (user1), 1-3 (user2) |
| 2번 "제목 2" | user1 | 2-1 (user3), 2-2 (user3) |
| 3번 "제목 3" | user2 | 없음 |

---

## 5. API 목록

인증이 필요한 API는 [1번 항목](#로그인해서-쓰기)의 세 가지 방법 중 하나로 인증 정보를 보냅니다.

### 회원 `/api/v1/members`

| 메서드 | 경로 | 설명 | 인증 |
|---|---|---|---|
| POST | `/api/v1/members` | 회원가입 `{"username","password","nickname"}` (각 2~30자) | 없음 |
| POST | `/api/v1/members/login` | 로그인 `{"username","password"}`. apiKey·accessToken을 본문과 쿠키로 줌 | 없음 |
| GET | `/api/v1/members/me` | 내 정보. 059부터 RsData로 감싸지 않고 `{id, createDate, modifyDate, username, name}`를 바로 줌 | **필요** |
| DELETE | `/api/v1/members/logout` | 로그아웃. apiKey·accessToken 쿠키 삭제 | 없음 |

### 글 `/api/v1/posts`

| 메서드 | 경로 | 설명 | 인증 | 인가 |
|---|---|---|---|---|
| GET | `/api/v1/posts` | 글 목록 | 없음 | |
| GET | `/api/v1/posts/{id}` | 글 하나 | 없음 | |
| POST | `/api/v1/posts` | 글 작성 | **필요** | |
| PUT | `/api/v1/posts/{id}` | 글 수정 | **필요** | 작성자 본인만 (`403-1`) |
| DELETE | `/api/v1/posts/{id}` | 글 삭제 | **필요** | 작성자 본인만 (`403-2`) |

### 댓글 `/api/v1/posts/{postId}/comments`

| 메서드 | 경로 | 설명 | 인증 | 인가 |
|---|---|---|---|---|
| GET | `.../comments` | 댓글 목록 | 없음 | |
| GET | `.../comments/{id}` | 댓글 하나 | 없음 | |
| POST | `.../comments` | 댓글 작성. **인증된 회원이 작성자** | **필요** | |
| PUT | `.../comments/{id}` | 댓글 수정 | **필요** | 작성자 본인만 (`403-1`) |
| DELETE | `.../comments/{id}` | 댓글 삭제 | **필요** | 작성자 본인만 (`403-2`) |

### 관리자 `/api/v1/adm/...` (059~061)

| 메서드 | 경로 | 설명 | 인증 | 인가 |
|---|---|---|---|---|
| GET | `/api/v1/adm/members` | 회원 목록 (username 포함) | **필요** | 관리자만 (`403-1`) |
| GET | `/api/v1/adm/members/{id}` | 회원 하나 | **필요** | 관리자만 (`403-1`) |
| GET | `/api/v1/adm/posts/count` | 전체 글 개수 `{"all": 3}` | **필요** | 관리자만 (`403-1`) |

- 076부터 "인증 없음/필요/관리자만" 구분은 각 컨트롤러가 아니라 **`SecurityConfig`의 규칙표**가 정합니다([14번 항목](#정문-규칙표-securityconfig-075076)). 그래서 막히는 요청은 컨트롤러까지 가지 않습니다.
- `{id}`, `{postId}` 자리는 **숫자만** 공개 규칙에 맞습니다. `/api/v1/posts/abc`처럼 숫자가 아니면 "그 밖의 API"로 분류되어 로그인 안 한 사람에게는 `401-1`이 납니다.

DTO에는 **화면에 필요한 정보만** 담습니다(최소 공개 원칙). 글·댓글 응답에는 작성자의 `authorId`, `authorName`만 있고 비밀번호나 apiKey는 없습니다. apiKey와 accessToken은 **로그인에 성공한 본인에게만** 로그인 응답으로 줍니다.

---

## 6. 응답 규칙: RsData와 resultCode

```java
public record RsData<T>(
        String resultCode,          // "201-1", "401-1" 같은 결과 코드
        @JsonIgnore int statusCode, // resultCode의 앞자리 숫자 (JSON에는 안 나감)
        String msg,
        T data
) { ... }
```

**resultCode 읽는 법:** `앞자리-뒷자리`. 앞자리가 곧 **HTTP 상태 코드**이고, 뒷자리는 같은 상태 안에서 원인을 구분합니다.

| resultCode | 의미 | 언제 |
|---|---|---|
| `200-1` | 성공 | 로그인, 내 정보, 로그아웃, 수정·삭제 성공 |
| `201-1` | 생성됨 | 회원가입, 글·댓글 작성 |
| `400-1` | 잘못된 요청 | 입력값 검증 실패, JSON 문법 오류, 필수 헤더 누락 |
| `401-1` | 인증 실패 | **인증 정보 없음 "로그인 후 이용해주세요."** / 로그인: 없는 아이디, 틀린 비밀번호(064부터) |
| `401-2` | 인증 실패 | **Authorization 헤더가 Bearer 형식이 아님** |
| `401-3` | 인증 실패 | **API 키가 유효하지 않음** |
| `403-1` | 권한 없음 | 남의 글·댓글 **수정**, 관리자가 아닌데 관리자 API 호출 "권한이 없습니다." |
| `403-2` | 권한 없음 | 남의 글·댓글 **삭제** |
| `404-1` | 없음 | 없는 글 번호 조회 |
| `409-1` | 충돌 | 회원가입: 이미 존재하는 아이디 |

**401과 403의 차이**
- **401 Unauthorized**: "당신이 누구인지 모르겠다" → 인증 문제. 로그인하면 해결될 수 있음.
- **403 Forbidden**: "누구인지는 알지만, 그건 당신이 할 수 없는 일이다" → 인가(권한) 문제. 로그인해도 해결 안 됨.

상태 코드가 맞춰지는 길은 두 가지입니다.
1. **정상 응답:** `ResponseAspect`가 `RsData.statusCode`를 HTTP 상태로 설정
2. **예외:** `GlobalExceptionHandler`가 예외를 `RsData`로 바꾸고 상태 설정
   (`ServiceException`, 검증 예외, `MissingRequestHeaderException` 등)
3. **필터에서 난 예외 (068):** 필터는 컨트롤러보다 앞이라 `GlobalExceptionHandler`가 닿지 않습니다. 그래서 `CustomAuthenticationFilter`가 직접 `try/catch`로 `ServiceException`을 잡아 JSON을 씁니다. 082부터는 `RsData`를 그대로 변환하므로 다른 에러와 똑같이 `"data": null`도 들어 있습니다.

---

## 7. 인증이 발전해 온 과정 (핵심)

**"이 요청을 보낸 사람이 누구인지 어떻게 믿을 것인가?"**에 단계적으로 답해 갑니다.

| 단계 | 커밋 | 방식 | 남은 문제 |
|---|---|---|---|
| 1 | 002 | 작성자 없음 | 누가 썼는지 모름 |
| 2 | 004 | 모든 글을 user1이 쓴 것으로 | 진짜 작성자가 아님 |
| 3 | 008 | 요청에 `username`을 실어 보냄 | 남의 아이디만 알면 **사칭** 가능 |
| 4 | 009~011 | `username` + `password` | 매 요청마다 비밀번호가 오가서 유출 위험 |
| 5 | 012~014 | 회원마다 무작위 **apiKey** (`?apiKey=`) | apiKey를 받을 방법이 없음, URL에 노출 |
| 6 | 016~019 | **회원가입·로그인**으로 apiKey 발급 | |
| 7 | 020~022 | `Authorization: Bearer {apiKey}` **헤더** | 헤더를 매번 붙여야 함 |
| 8 | 027~034 | 인증 코드를 **`Rq.getActor()`** 한 곳으로 | |
| 9 | 035~044 | **HttpOnly 쿠키**로도 받기 (헤더 없으면 쿠키) | 요청마다 apiKey로 DB 조회 |
| 10 | 045~052 | **JWT accessToken** 먼저, 안 되면 apiKey | 토큰이 맞아도 DB 조회 |
| 11 | 055~058 | 토큰이 유효하면 **DB 조회 없이** 토큰 내용으로 회원 객체, 무효하면 **재발급** | |
| 12 | 063~069 | **Spring Security 필터**에서 인증 | 인증 코드가 필터와 `Rq` 두 곳에 중복 |
| 13 | 071~080 | 인증은 **필터 한 곳**, 결과는 **`SecurityContext` 한 곳** | |

각 단계의 핵심 코드:

```java
// 3단계 (008): username만 보면 → 사칭 가능
Member actor = memberService.findByUsername(username).get();

// 4단계 (009~011): 비밀번호까지 확인
if (!actor.getPassword().equals(password))
    throw new ServiceException("401-2", "비밀번호가 일치하지 않습니다.");

// 5단계 (012~013): 가입할 때 UUID로 apiKey 자동 발급, 중복 불가
@Column(unique = true) private String apiKey;
this.apiKey = UUID.randomUUID().toString();

// 6단계 (018): 로그인 = 신분증(아이디·비밀번호)을 보여 주고 카드키(apiKey)를 받는 것
return new RsData<>("200-1", "%s님 환영합니다.".formatted(member.getName()), ...);

// 7단계 (020): 표준 자리인 Authorization 헤더로
@RequestHeader("Authorization") String authorization
```

8~13단계는 아래 9·10·11·14번 항목에서 자세히 다룹니다.

---

## 8. 인가: 권한 체크

**인증(Authentication)**은 "누구인가", **인가(Authorization)**는 "그 사람이 이걸 해도 되는가"입니다. 023~026에서 글·댓글의 수정·삭제를 작성자 본인만 할 수 있게 했고, 029에서 그 규칙을 **엔티티 안으로** 옮겼습니다.

```java
// Post.java (029, 031에서 메시지에 번호 추가)
public void checkActorCanModify(Member actor) {
    if (!author.equals(actor))
        throw new ServiceException("403-1", "%d번 글 수정 권한이 없습니다.".formatted(getId()));
}

public void checkActorCanDelete(Member actor) {
    if (!author.equals(actor))
        throw new ServiceException("403-2", "%d번 글 삭제 권한이 없습니다.".formatted(getId()));
}
```

```java
// ApiV1PostController.delete
Member actor = rq.getActor();               // 인증: 누구인가
Post post = postService.findById(id).get();
post.checkActorCanDelete(actor);            // 인가: 해도 되는가
postService.delete(post);
```

**왜 엔티티에 두나요?** "글은 작성자만 지울 수 있다"는 **글 자신의 규칙**이기 때문입니다. 글을 지우는 길이 여러 개(API, 관리자 화면, 배치 작업 …)가 생겨도 같은 규칙을 다시 쓸 필요가 없습니다.

### `BaseEntity.equals`를 고친 이유 (023)

`author.equals(actor)`로 "같은 회원인가"를 비교하려면 `equals`가 제대로 동작해야 합니다. 그런데 작성자는 `LAZY`라서, `post.getAuthor()`는 진짜 `Member`가 아니라 **Hibernate가 만든 대리 객체(프록시)**입니다. 프록시의 클래스 이름은 `Member$HibernateProxy...`처럼 다릅니다.

```java
// 예전: 클래스가 정확히 같아야만 같다고 봄 → 프록시와 진짜 Member는 항상 "다름"
if (o == null || getClass() != o.getClass()) return false;

// 지금: 같은 BaseEntity 계열이고 id가 같으면 같음 → 프록시여도 OK
if (!(o instanceof BaseEntity that)) return false;
return getId() == that.getId();
```

> 직접 확인: `equals`를 예전 코드로 되돌리면 **본인 글인데도 수정이 403**으로 막힙니다(테스트 "글 수정"이 실패).

---

## 9. Rq: 요청마다 "지금 누구인가"를 알려 주는 도우미

023~026까지는 수정·삭제·작성 컨트롤러마다 "헤더 읽기 → Bearer 떼기 → apiKey로 회원 찾기"가 **똑같이 반복**됐습니다. 027에서 이것을 `Rq`(Request의 줄임) 클래스로 모았습니다.

```java
@Component
@RequiredArgsConstructor
public class Rq {
    private final MemberService memberService;
    private final HttpServletRequest req;   // 지금 처리 중인 요청
    private final HttpServletResponse resp; // 지금 만들고 있는 응답

    public Member getActor() { ... }        // 지금 요청을 보낸 회원
    public void setCookie(String name, String value) { ... }
    public void deleteCookie(String name) { ... }
}
```

컨트롤러는 이제 한 줄이면 됩니다: `Member actor = rq.getActor();`

### `@RequestScope`를 빼도 되는 이유 (027~028)

처음에는 요청마다 새 `Rq`를 만들려고 `@RequestScope`를 붙였다가, 028에서 이걸 뺐습니다. 이제 `Rq`는 앱 전체에 **하나만** 있는데도 괜찮은 이유는, 주입받은 `HttpServletRequest`가 진짜 요청이 아니라 **"지금 이 스레드가 처리 중인 요청"을 그때그때 찾아 주는 대리 객체**이기 때문입니다.

> 직접 확인: 세 사용자가 동시에 글 30개를 써도 작성자가 30개 모두 정확했습니다.

> **077에서 `@RequestScope`가 다시 붙었습니다.** 077부터 `Rq`는 "지금 요청한 회원"을 **자기 필드에 직접 저장**합니다. 필드에 값을 담는 객체가 앱 전체에 하나뿐이면, 동시에 들어온 user1과 user2의 요청이 같은 칸을 덮어쓸 수 있습니다. 그래서 이제는 요청마다 새 `Rq`를 만들어야 합니다([아래](#077-rq는-명찰만-들고-있다)).
> **080에서 다시 빠졌습니다.** `Rq`가 회원을 필드에 저장하지 않고 `SecurityContext`에서 꺼내게 되면서, 나눠 가질 값이 없어졌기 때문입니다([아래](#080-rq는-장부를-펼쳐서-읽는다)).

### 인증 순서 (076까지는 `Rq.getActor()` 안에, 077부터는 인증 필터 안에)

아래 코드는 076까지의 `Rq.getActor()`입니다. 077부터는 **같은 내용이 인증 필터(`CustomAuthenticationFilter`)에만** 있고, `Rq`에서는 지워졌습니다. 순서와 결과는 같습니다.

```java
public Member getActor() {
    String apiKey;
    String accessToken;

    String headerAuthorization = getHeader("Authorization", "");

    if (!headerAuthorization.isBlank()) {
        if (!headerAuthorization.startsWith("Bearer "))
            throw new ServiceException("401-2", "Authorization 헤더가 Bearer 형식이 아닙니다.");

        String[] headerAuthorizationBits = headerAuthorization.split(" ", 3);

        apiKey = headerAuthorizationBits[1];
        accessToken = headerAuthorizationBits.length == 3 ? headerAuthorizationBits[2] : "";
    } else {
        apiKey = getCookieValue("apiKey", "");
        accessToken = getCookieValue("accessToken", "");
    }

    if (apiKey.isBlank())
        throw new ServiceException("401-1", "로그인 후 이용해주세요.");

    Member member = null;
    boolean isAccessTokenExists = !accessToken.isBlank();
    boolean isAccessTokenValid = false;

    if (isAccessTokenExists) {
        Map<String, Object> payload = memberService.payload(accessToken);

        if (payload != null) {
            int id = (int) payload.get("id");
            String username = (String) payload.get("username");
            String name = (String) payload.get("name");

            member = new Member(id, username, name);

            isAccessTokenValid = true;
        }
    }

    if (member == null) {
        member = memberService
                .findByApiKey(apiKey)
                .orElseThrow(() -> new ServiceException("401-3", "API 키가 유효하지 않습니다."));
    }

    if (isAccessTokenExists && !isAccessTokenValid) {
        String actorAccessToken = memberService.genAccessToken(member);

        setCookie("accessToken", actorAccessToken);
        setHeader("Authorization", actorAccessToken);
    }

    return member;
}
```

**순서를 말로 풀면**
1. `Authorization` 헤더가 있으면 거기서, 없으면 쿠키에서 apiKey·accessToken을 꺼낸다. (**헤더가 쿠키보다 우선**)
2. apiKey가 없으면 `401-1`.
3. accessToken이 **유효하면** 토큰 안의 `id`, `username`, `name`으로 **DB 조회 없이** 회원 객체를 만든다(056).
4. 토큰이 없거나 위조·만료됐으면 apiKey로 DB에서 찾고, 그것도 틀리면 `401-3`.
5. 토큰을 보냈는데 **무효였다면**, apiKey로 확인된 회원에게 **새 토큰을 발급**해서 쿠키와 `Authorization` 응답 헤더로 준다(057).

**비유:** accessToken은 20분짜리 **출입증**, apiKey는 **신분증**입니다. 출입증이 멀쩡하면 그냥 통과, 출입증이 만료됐거나 이상하면 신분증을 확인한 뒤 통과시키고 **새 출입증**을 만들어 줍니다. 출입증을 아예 안 들고 왔으면 새로 만들어 주지는 않습니다.

**토큰으로 만든 회원 객체의 한계:** 이 객체에는 id·username·name만 들어 있습니다. 그래서 가입일 같은 다른 정보가 필요한 내 정보(`/me`)는 `memberService.findById(actor.getId())`로 DB에서 다시 읽습니다. 이를 위해 `Member`에 `(id, username, name)` 생성자를, `BaseEntity.id`에 `@Setter(PROTECTED)`를 추가했습니다.

**실제로 확인한 결과**

| 보낸 것 | 결과 |
|---|---|
| 아무것도 없음 | `401-1` |
| `Authorization: Token user1` | `401-2` |
| `Authorization: Bearer 없는키` | `401-3` |
| 헤더 user1 + 쿠키 user2 | 유저1 (헤더 우선) |
| `Bearer 아무키 {user1의 유효한 토큰}` | 유저1 (토큰 우선), **회원 조회 SQL 0번** |
| `Bearer user1` (토큰 없음) | 유저1, 회원 조회 SQL 1번 |
| `Bearer user3 {내용을 조작한 토큰}` | 유저3 (토큰 무시, apiKey로) + **새 토큰 재발급** |
| `Bearer 틀린키 {틀린 토큰}` | `401-3`, 재발급 없음 |
| 쿠키 `accessToken`만 | `401-1` (apiKey는 아직 필수) |

> 직접 확인: 서버 비밀키로 서명하되 이름만 "토큰속이름"으로 넣은 user1 토큰으로 글을 쓰면, 작성자 이름이 DB의 "유저1"이 아니라 **"토큰속이름"**으로 나옵니다. 서버가 DB를 보지 않고 토큰만 믿었다는 증거입니다(글 테스트 `t105`).

> 077부터 달라진 점: `Authorization: Bearer`처럼 **한 단어만** 보내면 인증 정보가 없는 것으로 봅니다(071). 그래서 위 표의 "아무것도 없음"과 같아져, 공개 API는 통과하고 로그인이 필요한 API는 `401-1`입니다.

### 077: Rq는 명찰만 들고 있다

```java
@RequestScope
@Component
@RequiredArgsConstructor
public class Rq {
    private final HttpServletRequest req;
    private final HttpServletResponse resp;

    @Getter
    @Setter
    private Member actor;   // 인증 필터가 넣어 준 "지금 요청한 회원"

    // getHeader, getCookieValue, setCookie, setHeader, deleteCookie ...
}
```

```java
// CustomAuthenticationFilter (인증을 마친 뒤)
rq.setActor(member);
```

- **비유:** 예전에는 정문 경비(필터)가 신분증을 확인한 뒤에도, 사무실 직원(`Rq`)이 **같은 사람의 신분증을 또 확인**했습니다. 이제 경비가 확인 결과를 **명찰에 적어 넘기고**, 직원은 명찰만 읽습니다.
- 컨트롤러 코드는 그대로 `rq.getActor()`입니다. 다만 이제는 아무것도 확인하지 않고 꺼내기만 합니다.
- 덕분에 인증 코드가 한 곳(필터)에만 남고, 재발급도 **한 번만** 일어납니다(076까지는 필터와 `Rq`가 각각 재발급해서 `Set-Cookie: accessToken`이 2개였음).

> 직접 확인: `rq.setActor(member);` 한 줄을 지우면 글·댓글 작성 등 **테스트 22개가 실패**합니다(작성자가 `null`).

### 080: Rq는 장부를 펼쳐서 읽는다

077에서는 필터가 같은 회원을 **두 곳**(`SecurityContext`와 `Rq`)에 적었습니다. 080부터는 `SecurityContext`에만 적고, `Rq`는 필요할 때 읽습니다.

```java
@Component
@RequiredArgsConstructor
public class Rq {
    private final HttpServletRequest req;
    private final HttpServletResponse resp;

    public Member getActor() {
        return Optional.ofNullable(
                        SecurityContextHolder
                                .getContext()
                                .getAuthentication()
                )
                .map(Authentication::getPrincipal)
                .filter(principal -> principal instanceof SecurityUser)   // 익명 사용자는 걸러짐
                .map(principal -> (SecurityUser) principal)
                .map(securityUser -> new Member(securityUser.getId(), securityUser.getUsername(), securityUser.getName()))
                .orElse(null);
    }
}
```

- 같은 정보를 두 곳에 적으면 한쪽만 바뀌어 어긋날 수 있습니다. 한 곳이면 그럴 일이 없습니다.
- `getActor()`가 주는 회원에는 이제 **항상 번호·아이디·이름만** 있습니다. 가입일처럼 다른 정보가 필요하면 `/me`처럼 DB에서 다시 찾습니다.
- 테스트에서 `@WithUserDetails`로 로그인한 척할 수 있는 것도, `Rq`가 장부를 읽기 때문입니다([17번 항목](#로그인한-상태로-시작하기-withuserdetails-087088)).

---

## 10. 쿠키와 XSS, HttpOnly

### apiKey를 브라우저 어디에 둘까?

| 저장 위치 | 특징 |
|---|---|
| 자바스크립트 변수 | 새로고침·페이지 이동하면 사라짐 |
| 로컬 스토리지 | 남아 있지만, **자바스크립트로 읽을 수 있음** |
| 쿠키 | 요청할 때 브라우저가 **자동으로 같이 보냄** |

**XSS(크로스 사이트 스크립팅)**: 게시글 내용 등에 악성 스크립트를 몰래 넣어, 다른 사람의 브라우저에서 실행되게 하는 공격입니다. 스크립트가 실행되면 로컬 스토리지나 일반 쿠키에 있는 apiKey를 읽어 공격자에게 보낼 수 있습니다.

### HttpOnly 쿠키 (035~036)

`HttpOnly`가 붙은 쿠키는 **자바스크립트로 읽을 수 없고**, 오직 요청에 실려 서버로만 갑니다. XSS로 스크립트가 실행되더라도 apiKey를 훔쳐 갈 수 없습니다. 대신 **브라우저 쪽에서는 지울 수도 없어서, 로그아웃은 서버가 해 줘야 합니다**(041).

```java
// Rq.setCookie (035·036·043)
public void setCookie(String name, String value) {
    if (value == null) value = "";

    Cookie cookie = new Cookie(name, value);
    cookie.setPath("/");        // 사이트의 모든 주소에 쿠키를 보냄
    cookie.setHttpOnly(true);   // 자바스크립트에서 못 읽게

    // 값이 없다면 해당 쿠키변수를 삭제하라는 뜻 (089에서 속성이 더 늘어남, 아래 참고)
    if (value.isBlank()) {
        cookie.setMaxAge(0);
    }

    resp.addCookie(cookie);
}

public void deleteCookie(String name) {
    setCookie(name, null);
}
```

### 로그아웃 = 같은 이름의 빈 쿠키를 "수명 0"으로 덮어쓰기

서버는 브라우저의 쿠키를 직접 지울 수 없습니다. 대신 같은 이름·같은 path의 빈 쿠키를 수명 0으로 보내면 브라우저가 지웁니다.

```
Set-Cookie: apiKey=; Expires=Thu, 01 Jan 1970 00:00:10 GMT; Path=/; HttpOnly
```

> 다른 예제에서는 `Max-Age=0`이 보이기도 하는데 여기서는 `Expires=1970년...`만 보입니다. 코드가 틀린 게 아니라, 쿠키를 헤더 글자로 바꾸는 **Tomcat 11**이 수명 0을 "이미 지난 날짜"로 적기 때문입니다. 효과는 똑같습니다.

### 쿠키를 더 안전하게 (089)

```java
cookie.setPath("/");
cookie.setHttpOnly(true);
cookie.setDomain("localhost");
cookie.setSecure(true);
cookie.setAttribute("SameSite", "Strict");

if (value.isBlank()) cookie.setMaxAge(0);
else cookie.setMaxAge(60 * 60 * 24 * 365);   // 1년
```

| 설정 | 뜻 |
|---|---|
| `Secure` | 암호화된 연결(https)로만 보냄. 브라우저는 `http://localhost`를 예외로 허용 |
| `SameSite=Strict` | **다른 사이트에서 시작된 요청**에는 쿠키를 붙이지 않음. 남의 사이트가 내 로그인 상태를 몰래 이용하는 공격(CSRF)을 막음 |
| `Domain=localhost` | `localhost`에서만 쓰는 쿠키 |
| `Max-Age` 1년 | 브라우저를 꺼도 로그인이 유지됨. 전에는 브라우저를 끄면 사라지는 쿠키였음 |

- 로그아웃 쿠키도 **같은 `Domain`·`Path`로** 보내야 브라우저가 같은 쿠키로 보고 지웁니다. 둘 다 `setCookie`를 거치므로 저절로 맞습니다.

**직접 확인 (브라우저에서):** `http://localhost`로 열면 로그인 → `/me` 200 → 로그아웃 → `/me` 401입니다. 같은 앱을 `http://127.0.0.1`로 열면 **로그인은 200인데 `/me`는 401**입니다. 주소가 `Domain`과 달라 브라우저가 쿠키를 버리기 때문입니다.

### 헤더와 쿠키를 둘 다 받는 이유 (037~038)

- 브라우저(웹 화면)는 쿠키가 편합니다. 로그인만 하면 이후 요청에 자동으로 실립니다.
- 모바일 앱, 다른 서버, Postman 같은 곳은 헤더가 편합니다.
- 그래서 인증할 때 **헤더를 먼저 보고, 없으면 쿠키**를 봅니다(077부터는 인증 필터가 담당).

---

## 11. JWT 액세스 토큰

### 왜 또 다른 토큰이 필요한가?

apiKey 방식은 요청마다 `SELECT * FROM member WHERE api_key = ?`로 **DB를 조회해야** 진짜인지 알 수 있습니다. 

**JWT(JSON Web Token)**는 내용과 함께 **서명**이 들어 있는 토큰입니다. 서버는 비밀키만 있으면 "내가 발급한 토큰이 맞는지, 중간에 바뀌지 않았는지, 만료되지 않았는지"를 **DB 없이** 확인할 수 있습니다. 앞으로 apiKey는 **리프레시 토큰**(토큰을 다시 받기 위한 열쇠) 역할로 바꿔 갈 수 있습니다.

JWT는 점(`.`)으로 나뉜 세 부분입니다.

```
eyJhbGciOiJIUzUxMiJ9 . eyJ1c2VybmFtZSI6InVzZXIxIiwiaWQiOjMsImlhdCI6...fQ . g16_Xmo...
     헤더(알고리즘)              내용(payload)                                 서명
```

내용 부분은 **암호화가 아니라 단순 인코딩(Base64)**이라 누구나 읽을 수 있습니다. 그래서 비밀번호 같은 비밀 정보를 넣으면 안 됩니다. 우리 토큰에는 `id`, `username`, `name`(056부터), 발급 시각(`iat`), 만료 시각(`exp`)만 들어 있습니다.

```json
{"username":"user1","id":3,"name":"유저1","iat":1797231036,"exp":1797232236}
```

`exp - iat = 1200초 = 20분` (설정값)

### 코드 흐름

```java
// Ut.jwt.toString: 비밀키로 서명한 JWT 만들기
String jwt = Jwts.builder()
        .claims(claims)
        .issuedAt(issuedAt)
        .expiration(expiration)
        .signWith(secretKey)
        .compact();

// Ut.jwt.isValid / payload: 서명·만료를 확인하고, 문제가 있으면 false / null
Jwts.parser()
        .verifyWith(secretKey)
        .build()
        .parseSignedClaims(jwtStr);
```

```java
// AuthTokenService
String genAccessToken(Member member) {
    long id = member.getId();
    String username = member.getUsername();
    String name = member.getName();

    return Ut.jwt.toString(
            secret,
            expireSeconds,
            Map.of("id", id, "username", username, "name", name)
    );
}
```

- 050: 로그인하면 accessToken을 발급해 **응답 본문과 쿠키**로 줍니다. 로그아웃하면 accessToken 쿠키도 지웁니다.
- 050: `AuthTokenService`의 메서드는 `MemberService`를 통해서만 쓰도록 바깥 공개를 막았습니다(package-private).
- 051: `Rq.getActor()`가 accessToken을 먼저 확인합니다([9번 항목](#인증-순서-076까지는-rqgetactor-안에-077부터는-인증-필터-안에)). 처음에는 토큰의 id로 DB를 한 번 조회했습니다.
- 056: 토큰에 `name`을 추가하고, 토큰이 유효하면 **DB 조회 없이** 토큰 내용으로 회원 객체를 만듭니다.
- 057: 무효한 토큰은 apiKey로 확인한 뒤 **재발급**합니다.

> 직접 확인: 토큰의 내용(id)을 다른 회원으로 바꿔치기하거나 서명을 한 글자 바꾸면 `isValid`가 `false`가 되고, `Rq`는 그 토큰을 무시하고 apiKey로 넘어갑니다.

---

## 12. 관리자 API: 역할로 막기

지금까지의 인가는 "**이 글의 주인인가**"였습니다. 관리자 API는 "**이 사람이 관리자인가**"라는, 사람의 **역할**에 따른 인가입니다.

```java
// Member.java (060)
public boolean isAdmin() {
    if ("system".equals(username)) return true;
    if ("admin".equals(username)) return true;

    return false;
}
```

```java
// ApiV1AdmPostController.count (061)
Member actor = rq.getActor();

if (!actor.isAdmin())
    throw new ServiceException("403-1", "권한이 없습니다.");

return new AdmPostCountResBody(
        postService.count()
);
```

> **075부터는 이 검사가 컨트롤러에서 사라졌습니다.** 관리자 확인은 `SecurityConfig`의 `.requestMatchers("/api/*/adm/**").hasRole("ADMIN")` 한 줄이 맡습니다([14번 항목](#정문-규칙표-securityconfig-075076)). 위 코드는 그 전 단계의 모습입니다.

- `isAdmin()`은 `username`만 보므로, 토큰으로 만든 회원 객체(DB 조회 없음)로도 판단할 수 있습니다.
- 관리자 화면에는 아이디(`username`)도 보여야 해서 `MemberWithUsernameDto`를 따로 만들었습니다. 일반 응답용 `MemberDto`에는 여전히 아이디가 없습니다.

| 요청한 사람 | 관리자 API 결과 |
|---|---|
| admin, system | 200 |
| admin의 accessToken만 (apiKey 틀림) | 200 |
| user1 | `403-1` "권한이 없습니다." (자기 자신의 정보도) |
| 로그인 안 함 | `401-1` |

> 직접 확인: 글 개수 API에서 관리자 검사를 지워도 "관리자는 성공한다"만 보는 테스트는 통과합니다. "일반 회원은 403"을 확인하는 테스트(`ApiV1AdmPostControllerTest.t101`)가 있어야 잡힙니다.

---

## 13. 비밀번호 암호화 (BCrypt)

지금까지는 비밀번호를 DB에 `1234` 그대로 저장했습니다. DB가 유출되면 모든 회원의 비밀번호가 그대로 드러납니다. 064부터는 **BCrypt 해시**로 바꿔 저장합니다.

```java
// MemberService.join
password = passwordEncoder.encode(password);   // "1234" → "$2a$10$gbSPlXTM..."

// MemberService.checkPassword
if (!passwordEncoder.matches(password, member.getPassword()))
    throw new ServiceException("401-1", "비밀번호가 일치하지 않습니다.");
```

- **해시는 되돌릴 수 없습니다.** 그래서 로그인할 때는 "저장된 값을 풀어서 비교"하는 게 아니라, `matches`가 입력값을 같은 방식으로 다시 계산해서 비교합니다.
- **솔트(salt):** BCrypt는 해시를 만들 때마다 임의의 값을 섞습니다. 그래서 user1과 user2가 똑같이 `1234`여도 저장값이 서로 다릅니다. 한 사람의 비밀번호를 알아내도 같은 비밀번호를 쓰는 다른 사람을 찾을 수 없습니다.
- `PasswordEncoder`는 `SecurityConfig`에 만들었다가(064) `AppConfig`로 옮겼습니다(067).

| 확인한 것 | 결과 |
|---|---|
| DB에 저장된 비밀번호 | `$2a$10$...` 해시. `1234`는 한 번도 저장되지 않음 |
| user1, user2 (둘 다 `1234`) | 저장값이 서로 다름 |
| 저장된 해시값 자체를 비밀번호로 사용 | 실패 |
| 틀린 비밀번호 | `401-1` (064부터 401-2에서 바뀜) |

---

## 14. Spring Security와 인증 필터

### Spring Security 추가 (063)

`spring-boot-starter-security`를 넣기만 하면 **모든 요청에 로그인이 필요**해집니다. 그래서 `SecurityConfig`에서 일단 모두 허용(`permitAll`)으로 열어 두었습니다. (이 규칙은 075~076에서 [주소별 규칙표](#정문-규칙표-securityconfig-075076)로 바뀝니다.)

```java
http
        .authorizeHttpRequests(
                auth -> auth
                        .requestMatchers("/favicon.ico").permitAll()
                        .requestMatchers("/h2-console/**").permitAll()
                        .requestMatchers("/**").permitAll()
                        .anyRequest().authenticated()
        )
        .headers(
                headers -> headers
                        .frameOptions(
                                HeadersConfigurer.FrameOptionsConfig::sameOrigin // H2 콘솔 화면을 iframe으로 보여 주기 위해
                        )
        )
        .csrf(AbstractHttpConfigurer::disable)
        .addFilterBefore(customAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
```

- 이 설정만으로도 응답에 `X-Content-Type-Options: nosniff`, `X-Frame-Options: SAMEORIGIN`, `Cache-Control: no-store` 같은 **보안 헤더**가 자동으로 붙습니다.
- 직접 확인: `SecurityConfig`를 지우면(스프링 기본값) 테스트 67개 중 60개가 실패합니다.

### 필터란?

필터는 요청이 **컨트롤러에 닿기 전에 먼저 지나가는 관문**입니다. `CustomAuthenticationFilter`는 `OncePerRequestFilter`를 상속해서 요청 하나에 **한 번만** 실행됩니다.

```
요청 → [Spring Security 필터들] → [CustomAuthenticationFilter] → DispatcherServlet → Controller
                                         │
                                         └ 여기서 401이면 컨트롤러까지 가지 않음
```

### 필터가 하는 일 (066~068)

1. API(`/api/...`)가 아니면 그냥 통과
2. 로그인·로그아웃이면 그냥 통과
3. 헤더(없으면 쿠키)에서 apiKey·accessToken을 꺼냄. 둘 다 없으면 그냥 통과(로그인이 필요 없는 API일 수 있으니까)
4. 있으면 [9번 항목의 순서](#인증-순서-076까지는-rqgetactor-안에-077부터는-인증-필터-안에)대로 인증하고, 무효한 토큰은 재발급
5. 인증에 실패하면 **여기서 바로** JSON으로 401 응답
6. (072부터) 성공하면 그 회원을 Spring Security의 `SecurityContext`에 기록하고 다음으로 넘김(077~079에는 `Rq`에도 기록)

```java
@Override
protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
    logger.debug("Processing request for " + request.getRequestURI());

    try {
        work(request, response, filterChain);
    } catch (ServiceException e) {
        RsData<Void> rsData = e.getRsData();
        response.setContentType("application/json; charset=UTF-8"); // 071: charset이 없으면 한글이 ???로 깨짐
        response.setStatus(rsData.statusCode());
        response.getWriter().write("""
                {
                    "resultCode": "%s",
                    "msg": "%s"
                }
                """.formatted(rsData.resultCode(), rsData.msg()));
    }
}
```

> 위 코드는 081까지의 모습입니다. 082부터는 JSON을 손으로 쓰지 않습니다([아래](#에러-json을-손으로-쓰지-않기-082084)).

> **왜 `try/catch`가 필요한가:** 067 단계에는 이 처리가 없어서, Bearer 형식이 아닌 헤더를 보내면 **500 에러와 서버 내부 정보(스택 트레이스)**가 그대로 응답됐습니다. 필터는 `GlobalExceptionHandler`보다 앞단이라 평소의 예외 처리가 닿지 않기 때문입니다.

**확인한 결과**

| 요청 | 결과 |
|---|---|
| 요청 하나 | 필터 로그 정확히 1줄 (두 번 실행되지 않음) |
| `Authorization: Token user1`로 `/me` | 필터가 `401-2` JSON으로 응답, 컨트롤러 도달 안 함 |
| 예전 apiKey 쿠키를 달고 로그인 | 200 (로그인은 검사 생략) |
| `Token user1` 헤더로 홈(`/`) | 200 (API가 아니라 검사 생략) |
| 인증 정보 없이 글 목록 | 200 |

### Spring Security에 인증 결과 알리기 (072~074)

지금까지 필터는 회원을 확인하고도 **Spring Security에게는 아무 말도 하지 않았습니다**. 그래서 Spring Security는 모든 요청을 "익명 사용자(`anonymousUser`)"로 알고 있었고, "관리자만", "로그인한 사람만" 같은 규칙을 맡길 수 없었습니다.

```java
// CustomAuthenticationFilter, 인증 성공 후
Collection<? extends GrantedAuthority> authorities = member.isAdmin() ?
        List.of(new SimpleGrantedAuthority("ROLE_ADMIN")) : List.of();   // 074: 관리자 도장

UserDetails user = new SecurityUser(                                       // 073: 우리만의 양식
        member.getId(),
        member.getUsername(),
        member.getName(),
        authorities
);

Authentication authentication = new UsernamePasswordAuthenticationToken(
        user,
        user.getPassword(),
        user.getAuthorities()
);

SecurityContextHolder.getContext().setAuthentication(authentication);    // 072: 장부에 기록
```

```java
// SecurityUser (073)
@Getter
public class SecurityUser extends User {
    private final int id;
    private final String name;

    public SecurityUser(int id, String username, String name, Collection<? extends GrantedAuthority> authorities) {
        super(username, "", authorities); // 이미 확인된 사람의 기록이라 비밀번호는 담지 않음
        this.id = id;
        this.name = name;
    }
}
```

- **`SecurityContext`** = 이번 요청의 "출입 장부". 요청이 끝나면 지워집니다(서버가 로그인 상태를 기억하지 않는 stateless 방식).
- Spring Security 기본 양식(`User`)에는 아이디·비밀번호·권한 칸만 있어서, 회원 번호와 이름 칸을 늘린 `SecurityUser`를 만들었습니다.
- **`ROLE_` 접두어**는 Spring Security의 약속입니다. 규칙에 `hasRole("ADMIN")`이라고 쓰면 `ROLE_ADMIN` 권한을 찾습니다.
- 이 세 단계만으로는 **겉으로 바뀌는 동작이 없습니다.** 장부를 보고 문을 막는 규칙은 075부터 생깁니다.

> 직접 확인: 장부는 요청이 끝나면 지워져서 일반 테스트로는 볼 수 없습니다. 그래서 보안 필터 바로 뒤에 "엿보기 필터"를 붙인 테스트(`CustomAuthenticationFilterTest`)로 확인합니다. user1은 권한 없음, admin·system은 `ROLE_ADMIN`, 인증 정보가 없으면 `ROLE_ANONYMOUS`입니다.

> 087부터 권한 목록은 필터가 아니라 **`Member.getAuthorities()`**가 계산합니다. 필터와 `CustomUserDetailsService`가 같은 계산을 쓰므로 결과가 어긋나지 않습니다.

### 정문 규칙표: SecurityConfig (075~076)

```java
.authorizeHttpRequests(
        auth -> auth
                .requestMatchers(                                   // ① 글·댓글 보기는 누구나
                        HttpMethod.GET,
                        "/api/*/posts",
                        "/api/*/posts/{id:\\d+}",
                        "/api/*/posts/{postId:\\d+}/comments",
                        "/api/*/posts/{postId:\\d+}/comments/{id:\\d+}"
                ).permitAll()
                .requestMatchers(                                   // ② 로그인·로그아웃은 누구나
                        "/api/*/members/login",
                        "/api/*/members/logout"
                ).permitAll()
                .requestMatchers(                                   // ③ 회원가입은 누구나
                        HttpMethod.POST,
                        "/api/*/members"
                ).permitAll()
                .requestMatchers("/api/*/adm/**").hasRole("ADMIN")  // ④ 관리자 주소는 관리자만
                .requestMatchers("/api/*/**").authenticated()       // ⑤ 나머지 API는 로그인한 사람만
                .anyRequest().permitAll()                           // ⑥ API가 아닌 주소(홈, H2 콘솔 등)는 통과
)
```

- 위에서부터 차례로 보고 **처음 맞는 줄**을 따릅니다. 그래서 넓은 규칙(⑤, ⑥)은 맨 아래에 둡니다.
- `*`는 `v1`, `v2` 같은 버전 자리, `{id:\\d+}`는 "숫자만"이라는 뜻입니다.
- ④가 생기면서 관리자 컨트롤러 안의 `isAdmin()` 검사는 지웠습니다. **규칙이 한곳에 모여 있으니** 누가 어디에 들어갈 수 있는지 한눈에 보입니다.

**막혔을 때의 응답도 JSON으로**

Spring Security는 원래 막을 때 빈 본문이나 HTML을 보냅니다. API 형식에 맞게 바꿨습니다.

```java
.exceptionHandling(
        exceptionHandling -> exceptionHandling
                .authenticationEntryPoint(          // 누군지 모름 → 401
                        (request, response, authException) -> {
                            response.setContentType("application/json;charset=UTF-8");
                            response.setStatus(401);
                            response.getWriter().write("""
                                    { "resultCode": "401-1", "msg": "로그인 후 이용해주세요." }
                                    """);
                        }
                )
                .accessDeniedHandler(               // 누군지는 알지만 권한 없음 → 403
                        (request, response, accessDeniedException) -> {
                            response.setContentType("application/json;charset=UTF-8");
                            response.setStatus(403);
                            response.getWriter().write("""
                                    { "resultCode": "403-1", "msg": "권한이 없습니다." }
                                    """);
                        }
                )
)
```

**확인한 결과**

| 요청 | admin | user1 | 로그인 안 함 |
|---|---|---|---|
| 관리자 API 3개 | 200 | `403-1` | `401-1` |
| 글·댓글 보기 | 200 | 200 | 200 |
| 글 쓰기 | 201 | 201 | `401-1` |
| 회원가입 / 로그인 / 로그아웃 | | | 201 / 200 / 200 |
| `/api/v1/posts/abc` | | | `401-1` (숫자가 아니라 ①에 안 맞고 ⑤로 떨어짐) |

> 직접 확인
> - ④를 지우면 일반 회원도 관리자 API가 200이 되어 **6개 테스트가 실패**합니다. 컨트롤러 검사를 지웠으니 이 한 줄이 유일한 문지기입니다.
> - ①에서 `"/api/*/posts/{id:\\d+}"` 한 줄만 빠져도 **글 하나 보기가 401**로 막힙니다(글 목록은 되는데 글은 못 여는 상태). 규칙표를 고칠 때는 테스트로 꼭 확인해야 하는 이유입니다.
> - 401 응답기를 기본값으로 되돌리면, 로그인 안 한 요청에 401이 아니라 **403**이 나갑니다.

### 에러 JSON을 손으로 쓰지 않기 (082~084)

글자로 직접 쓴 JSON은 메시지에 따옴표(`"`)가 하나만 들어가도 깨집니다. 그래서 객체를 JSON으로 바꿔 주는 `ObjectMapper`에 맡겼습니다.

| 커밋 | 방식 | 남은 문제 |
|---|---|---|
| 082 | 필터와 `SecurityConfig`가 각자 `ObjectMapper`를 주입받아 사용 | 같은 코드가 여러 곳에 |
| 083 | `Ut.json.toString(객체)`로 모음 | `Ut`가 `ObjectMapper`를 따로 만들어, 스프링 것과 설정이 달라질 수 있음 |
| 084 | 앱이 켜질 때 `AppConfig`가 **스프링의 `ObjectMapper`**를 `Ut.json`에 넘겨줌 | |

```java
// AppConfig (084)
@PostConstruct   // 빈이 다 조립된 직후 한 번 실행
public void postConstruct() {
    Ut.json.objectMapper = objectMapper;
}

// 쓰는 쪽
response.getWriter().write(Ut.json.toString(rsData));
```

- `Ut`는 스프링이 관리하지 않는 단순 도구 모음이라 주입을 받을 수 없습니다. 그래서 `AppConfig`가 대신 전달합니다.

### 쓰지 않는 기본 기능 끄기 (086)

```java
.formLogin(AbstractHttpConfigurer::disable)
.logout(AbstractHttpConfigurer::disable)
.httpBasic(AbstractHttpConfigurer::disable)
.sessionManagement(AbstractHttpConfigurer::disable)
```

우리는 apiKey와 토큰으로 인증하므로 기본 로그인 화면, 기본 로그아웃, HTTP Basic, 세션 관리가 필요 없습니다.

> 직접 확인: 끄기 전과 후를 비교하니 겉으로 달라진 것은 **`/logout` 하나**였습니다(302 → 404). `/login`은 원래 404였습니다. 또 세션 관리를 꺼도, 로그인 없이 막힌 요청의 응답에는 **`JSESSIONID` 쿠키가 여전히** 나옵니다. 이 쿠키는 우리 인증에 쓰이지 않습니다.

### CORS는 보안 단계에서 (090)

브라우저는 다른 주소의 화면(예: `http://localhost:3000`)이 우리 API를 부르면, 서버가 그 화면을 **허락했는지** 확인합니다. 로그인 헤더가 붙는 요청처럼 단순하지 않은 요청은, 먼저 `OPTIONS`로 "보내도 되나요?"라고 묻습니다(**사전 요청**, preflight).

전에는 이 허락 목록이 `WebMvcConfig`(컨트롤러 쪽)에 있었습니다. 그런데 사전 요청에는 로그인 정보가 없어서, 목록에 닿기도 전에 **보안 규칙표가 401로 막았습니다.** 그래서 목록을 `SecurityConfig`로 옮겼습니다.

```java
http
        .cors(cors -> cors.configurationSource(corsConfigurationSource()))
        // ...

@Bean
public UrlBasedCorsConfigurationSource corsConfigurationSource() {
    CorsConfiguration configuration = new CorsConfiguration();
    configuration.setAllowedOrigins(List.of("https://cdpn.io", "http://localhost:3000"));
    configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
    configuration.setAllowCredentials(true);
    configuration.setAllowedHeaders(List.of("*"));

    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/api/**", configuration);
    return source;
}
```

**확인한 결과** (`Origin: http://localhost:3000`을 붙여 curl로 비교)

| 요청 | 옮기기 전 | 옮긴 후 |
|---|---|---|
| 사전 요청 (`OPTIONS`) | `401-1` | **200** + 허락 헤더 |
| 로그인 안 한 `/me`, 틀린 키 `/me` | 401, 허락 헤더 **없음**(화면이 에러 내용을 못 읽음) | 401, 허락 헤더 있음 |
| 허락하지 않은 주소의 사전 요청 | `401-1` | 403 `Invalid CORS request` |

> 직접 확인: `.cors(...)` 한 줄만 지우면 테스트가 모두 통과합니다. 허락 목록 빈(`corsConfigurationSource`)이 남아 있으면 CORS가 계속 동작했습니다. 정말 끄려면 `.cors(AbstractHttpConfigurer::disable)`로 바꿔야 하고, 이때는 CORS 테스트 3개가 실패합니다.

---

## 15. Postman과 Swagger로 테스트하기

### Postman

1. **콜렉션 변수 `apiKey`:** 콜렉션 → Variables 탭에서 `apiKey` 추가. 요청에는 `{{apiKey}}`로 씁니다.
2. **로그인할 때 자동 저장:** 로그인 요청의 Scripts → Post-response에 아래 스크립트를 넣습니다. `accessToken` 변수도 Variables 탭에 만들어 두세요.
   ```javascript
   if (pm.response.code === 200) {
       const data = pm.response.json().data;

       if (data?.apiKey) pm.collectionVariables.set("apiKey", data.apiKey);
       if (data?.accessToken) pm.collectionVariables.set("accessToken", data.accessToken);
   }
   ```
3. **Authorization 탭의 Bearer Token:** Auth Type을 Bearer Token으로 고르고 Token에 `{{apiKey}} {{accessToken}}`을 입력하면, Postman이 `Authorization: Bearer ...` 헤더를 붙여 줍니다. 변수 이름이 **빨간색**이면 그 변수가 없다는 뜻입니다.
   - 재발급을 눈으로 보려면 Variables에서 `accessToken` 값의 한 글자를 바꾸고 요청해 보세요. 응답 헤더에 `Set-Cookie: accessToken=...`과 `Authorization: ...`이 생깁니다.
4. **인증 정보 상속:** 요청은 폴더의, 폴더는 콜렉션의 인증 설정을 물려받을 수 있습니다. 요청의 Authorization 탭을 **Inherit auth from parent**로 두고 콜렉션에서 한 번만 Bearer Token을 설정하면 모든 요청에 적용됩니다.
5. **쿠키:** 로그인하면 Postman이 쿠키를 저장해서 이후 요청에 자동으로 보냅니다. 응답 아래 **Cookies** 탭이나 오른쪽 위 Cookies에서 확인·삭제할 수 있습니다.

> Postman 왼쪽 목록에는 **저장된 상태**가 보입니다. 메서드를 바꾸고 저장하지 않으면(탭의 주황 점) 목록에는 예전 메서드가 그대로 보입니다. `Cmd + S`로 저장하세요.

### Swagger

- **쿠키로 로그인:** 쿠키 방식이라 Swagger 화면에서 **로그인 API를 실행하기만 하면** 이후 요청에 쿠키가 같이 갑니다. 로그아웃하면 쿠키가 지워집니다.
  089부터는 주소를 `localhost`로 열어야 쿠키가 저장됩니다(`127.0.0.1`은 안 됨).
- **API 설명 (085):** 모든 API에 `@Operation(summary = "...")`을 붙여 목록에서 무슨 기능인지 바로 보입니다.
- **Authorize 버튼 (042):** `@SecurityScheme`과 `@SecurityRequirement(name = "bearerAuth")`를 붙여 오른쪽 위에 **Authorize** 버튼이 생겼습니다. 여기에 `user1`(또는 `user1 {accessToken}`)을 넣으면 `Authorization: Bearer ...`로 요청합니다.

```java
@SecurityScheme(
        name = "bearerAuth",
        type = SecuritySchemeType.HTTP,
        bearerFormat = "JWT",
        scheme = "bearer"
)
```

---

## 16. 커밋별 학습 가이드

```bash
git checkout 030        # 030 단계 코드로 이동 (태그 이름 = 커밋 번호)
git diff 029 030        # 029 → 030에서 무엇이 바뀌었는지 보기
git checkout main       # 최신으로 돌아오기
```

> 단계를 바꿔서 앱을 실행할 때는 `db_dev.mv.db`를 지우세요([19번 항목](#19-자주-겪는-문제)).

### 1~2단계 앞부분: apiKey 인증 만들기

| 태그 | 내용 |
|---|---|
| `001` | 프로젝트 초기 세팅 |
| `002` | 기본 글·댓글 API(CRUD, RsData, 예외 처리, Swagger) 준비 |
| `003` | 회원 엔티티, 샘플 회원 5명 |
| `004` | 글·댓글에 작성자(author), 임시로 user1 |
| `005`~`007` | DTO에 작성자·postId, 테스트 |
| `008` | username으로 작성자 지정 (**사칭 가능** 체험) |
| `009`~`011` | password 확인, ServiceException, 401 응답 |
| `012`~`014` | apiKey 발급, apiKey 인증, 테스트 |
| `015` | README |

### 2단계: 회원가입·로그인과 헤더 인증

| 태그 | 내용 |
|---|---|
| `016`~`018` | 회원가입, 중복 확인을 서비스로, 로그인으로 apiKey 발급 |
| `019` | 회원가입·로그인 실패 테스트 |
| `020` | `Authorization: Bearer` 헤더 |
| `021` | README, Postman |

### 3~5단계: 인가, Rq, 쿠키, JWT

| 태그 | 내용 | 공부 포인트 |
|---|---|---|
| `022` | 헤더 누락을 `400-1`로 | `@ExceptionHandler(MissingRequestHeaderException.class)` |
| `023` | 글 수정 권한 체크, `BaseEntity.equals` 수정 | 인가, LAZY 프록시와 equals |
| `024` | 글 삭제 권한 체크 | |
| `025` | 댓글 작성자를 인증된 회원으로 | |
| `026` | 댓글 수정·삭제 권한 체크 | |
| `027` | **Rq 도입**, `401-1·401-2·401-3` | 중복 코드 모으기, 요청 범위 빈 |
| `028` | `@RequestScope` 제거 | 주입된 `HttpServletRequest`는 대리 객체 |
| `029` | 권한 체크를 엔티티로, `403-2` | 규칙은 그 규칙의 주인에게 |
| `030` | "로그인 후 이용해주세요." | |
| `031` | 글 인증·권한 테스트, 메시지에 번호 | |
| `032` | 댓글 권한 테스트 | |
| `033` | 내 정보 API | |
| `034` | Bearer 형식 아님, 내 정보 401, 댓글 인증 테스트 | |
| `035` | 로그인 시 apiKey 쿠키 | `HttpServletResponse.addCookie` |
| `036` | 쿠키에 `Path=/`, `HttpOnly` | XSS 방어 |
| `037` | 헤더가 없으면 쿠키로 인증 | |
| `038` | `getCookieValue`, `getHeader` 정리 | `Optional`, 스트림 |
| `039` | 헤더 우선, 빈 쿠키, 쿠키로 글 작성 테스트 | |
| `040` | 샘플 회원 apiKey = username, `AppConfig` | 프로필(dev/test/prod) |
| `041` | 로그아웃 | 서버가 쿠키를 지우는 법 |
| `042` | Swagger Authorize 버튼 | `@SecurityScheme` |
| `043` | 쿠키 삭제 리팩토링 | |
| `044` | 샘플 키, 로그인→로그아웃 흐름 테스트 | |
| `045` | jjwt, `AuthTokenService`, JWT 생성 | |
| `046` | `Ut.jwt.toString` | |
| `047` | `genAccessToken` | 토큰에 담을 정보 |
| `048` | `Ut.jwt.isValid`, `Ut.jwt.payload` | 서명·만료 검증 |
| `049` | 비밀키·만료시간을 설정 파일로 | `@Value`, SpEL `#{60*20}` |
| `050` | 로그인 시 accessToken 발급 | |
| `051` | accessToken 우선 인증 | |
| `052` | 위조·만료 토큰 거절, 토큰 우선/대체 인증 테스트 | |
| `053`~`054` | README (이 문서) | |

### 6~7단계: 토큰만으로 인증, 재발급, 관리자, Security, 필터

| 태그 | 내용 | 공부 포인트 |
|---|---|---|
| `055` | apiKey가 틀려도 유효한 토큰이면 글 작성 성공 테스트 | |
| `056` | 토큰 내용으로 회원 객체 생성(DB 조회 없음), 토큰에 `name` | stateless 인증 |
| `057` | 무효 토큰 재발급(쿠키 + `Authorization` 응답 헤더) | 출입증과 신분증 |
| `058` | 재발급·DB 미조회 테스트 | |
| `059` | 관리자 회원 목록, `MemberWithUsernameDto`, `/me` 응답 모양 변경 | |
| `060` | 관리자 회원 단건, `isAdmin()` | 역할 기반 인가 |
| `061` | 관리자 글 개수 | |
| `062` | 관리자 API 권한 테스트 | |
| `063` | Spring Security 추가, `SecurityConfig` | 필터 체인, 보안 헤더 |
| `064` | 비밀번호 BCrypt 암호화 | 해시, 솔트 |
| `065` | 비밀번호 저장 방식 테스트 | |
| `066` | `CustomAuthenticationFilter` 뼈대 | `OncePerRequestFilter` |
| `067` | 필터가 apiKey·accessToken 꺼내기, `PasswordEncoder`를 `AppConfig`로 | |
| `068` | 필터에서 인증·재발급, 필터 예외를 JSON으로 | 필터 예외는 `GlobalExceptionHandler`가 못 잡음 |
| `069` | 필터 테스트 | |
| `070` | README (이 문서) | |

### 8단계: Spring Security에 인증 맡기기

| 태그 | 내용 | 공부 포인트 |
|---|---|---|
| `071` | 필터 에러 응답에 UTF-8 지정, `Bearer` 한 단어 헤더 처리 | 응답 문자 인코딩 |
| `072` | 인증된 회원을 `SecurityContext`에 등록 | 요청마다의 출입 장부 |
| `073` | `SecurityUser`(회원 번호·이름 칸 추가) | `UserDetails` 확장 |
| `074` | 관리자에게 `ROLE_ADMIN` 권한 | `GrantedAuthority`, `ROLE_` 접두어 |
| `075` | 관리자 주소는 `hasRole("ADMIN")`, 401·403을 JSON으로, 컨트롤러의 관리자 검사 삭제 | `authenticationEntryPoint`, `accessDeniedHandler` |
| `076` | 주소별 규칙표 완성(보기·로그인·가입은 누구나, 나머지 API는 로그인 필요) | 규칙 순서, `{id:\\d+}` |
| `077` | `Rq`에서 인증 코드 삭제, 필터가 `rq.setActor()` | 중복 제거, `@RequestScope` |
| `078` | Security 등록 내용·재발급 1회·UTF-8·`Bearer` 한 단어·숫자 아닌 번호 테스트 | 요청 중간을 엿보는 테스트 |
| `079` | README | |

### 9단계: 한 곳으로 모으고, 더 안전하게

| 태그 | 내용 | 공부 포인트 |
|---|---|---|
| `080` | `Rq.getActor()`가 `SecurityContext`에서 회원을 꺼냄 | 같은 정보는 한 곳에만 |
| `081` | Bearer 형식이 아닌 헤더 테스트 | |
| `082` | 에러 응답을 `ObjectMapper`로 생성 | 손으로 쓴 JSON의 위험 |
| `083` | `Ut.json.toString` | 공용 도구 |
| `084` | `Ut.json`이 스프링의 `ObjectMapper`를 사용 | `@PostConstruct`, static에 빈 전달 |
| `085` | 회원·관리자 API에 `@Operation` 설명 | Swagger |
| `086` | 폼 로그인·로그아웃·HTTP Basic·세션 관리 끄기 | Spring Security 기본 기능 |
| `087` | `CustomUserDetailsService`, `Member.getAuthorities()` | `@WithUserDetails`의 원리 |
| `088` | 테스트의 로그인 준비를 `@WithUserDetails`로 | 필터 테스트와의 차이 |
| `089` | 쿠키에 `Secure`, `SameSite`, `Domain`, 유효기간 | CSRF, 쿠키 수명 |
| `090` | CORS 설정을 `SecurityConfig`로 | 사전 요청(preflight) |
| `091` | 쿠키·CORS·`Ut.json`·회원 찾기 테스트 | |
| `092` | README (이 문서) | |

**추천 공부 순서**
1. `022`~`029`: 인증(401)과 인가(403)가 어떻게 다른지, 반복 코드가 `Rq`와 엔티티로 정리되는 과정
2. `035`~`043`: 같은 요청을 curl로 헤더 / 쿠키로 각각 보내 보기. 브라우저 개발자도구(Application → Cookies)에서 HttpOnly 확인
3. `045`~`051`: 로그인 응답의 accessToken을 [jwt.io](https://jwt.io) 같은 곳에 붙여 내용이 그대로 보이는 것 확인, 한 글자 바꿔서 거절되는 것 확인
4. `056`~`057`: SQL 로그를 켜 둔 채 `Bearer 아무키 {토큰}`과 `Bearer user1`로 각각 글을 써 보고 회원 조회 SQL 개수 비교, 토큰을 망가뜨려 재발급 확인
5. `063`~`068`: `SecurityConfig`를 지워 보고 무엇이 막히는지 확인, 필터의 `try/catch`를 지우고 Bearer 아닌 헤더를 보내 500이 되는 것 확인
6. `072`~`077`: `CustomAuthenticationFilterTest`를 돌려 장부에 무엇이 적히는지 보고, `SecurityConfig` 규칙표의 줄을 하나씩 빼 가며 어떤 요청이 401·403으로 바뀌는지 확인
7. `089`~`090`: 같은 앱을 `localhost`와 `127.0.0.1`로 각각 열어 로그인해 보고, `SecurityConfig`의 `.cors(...)`를 `.cors(AbstractHttpConfigurer::disable)`로 바꿔 CORS 테스트가 실패하는 것 확인

---

## 17. 테스트

```bash
./gradlew test
```

- `test` 프로필(메모리 DB)로 실행되므로 개발용 DB(`db_dev`)에 영향을 주지 않습니다.
- 결과 보고서: `build/reports/tests/test/index.html`

| 테스트 클래스 | 개수 | 검사 내용 |
|---|---|---|
| `ApiV1MemberControllerTest` | 33 | 가입, 로그인(쿠키 발급, **쿠키 보안 속성**), 내 정보(헤더·쿠키), 로그아웃, **재발급(한 번만)**, **BCrypt**, **필터 통과·차단**, **에러 응답 UTF-8** |
| `ApiV1AdmMemberControllerTest` | 8 | 관리자 회원 목록·단건, 일반 회원 403, 비로그인 401, 관리자 토큰만으로 인정 |
| `AuthTokenServiceTest` | 7 | JWT 생성·검증·내용 꺼내기, **다른 비밀키·조작·만료 토큰 거절** |
| `ApiV1PostControllerTest` | 24 | 글 CRUD, 입력 검증, 인증 실패 3종, 권한 없음, 쿠키로 작성, **토큰 속 정보로 작성자 생성**, **`Bearer` 한 단어**, **숫자 아닌 글 번호** |
| `ApiV1AdmPostControllerTest` | 3 | 관리자 글 개수, 일반 회원 403, 비로그인 401 |
| `ApiV1PostCommentControllerTest` | 9 | 댓글 CRUD, 권한 없음, 인증된 작성자 |
| `CustomAuthenticationFilterTest` | 4 | Spring Security 장부에 적힌 `SecurityUser`(번호·아이디·이름), `ROLE_ADMIN`, 익명 사용자 |
| `CustomUserDetailsServiceTest` | 2 | 아이디로 회원·권한 찾기, 없는 아이디 |
| `SecurityConfigTest` | 4 | CORS 사전 요청 허용·거절, 401 응답의 CORS 헤더, 꺼 둔 `/logout` |
| `UtJsonTest` | 2 | 스프링의 `ObjectMapper` 사용, 따옴표·줄바꿈이 있는 메시지 |
| **합계** | **96** | |

- 기본 흐름 테스트는 `t1`, `t2`, … 이고, **실패·경계 상황을 집중적으로 확인하는 추가 테스트는 `t101`부터** 번호를 붙여 구분했습니다.

### 로그인한 상태로 시작하기: @WithUserDetails (087~088)

```java
@Test
@WithUserDetails("user1")   // user1으로 로그인한 상태에서 시작
void t1() throws Exception {
    mvc.perform(post("/api/v1/posts") /* Authorization 헤더 없음 */ );
}
```

`@WithUserDetails`는 `CustomUserDetailsService`로 회원을 찾아 `SecurityContext`에 미리 넣어 줍니다.

| 방식 | 인증 필터의 신분 확인 | 언제 |
|---|---|---|
| `@WithUserDetails` | 거치지 않음 | 로그인 **다음의 일**(작성, 수정, 권한)을 확인할 때 |
| `Authorization` 헤더·쿠키 | 실제처럼 거침 | **로그인 확인 자체**를 시험할 때 |

> 모두 첫 번째 방식으로 바꾸면 필터가 고장 나도 모릅니다. 필터가 회원을 기록하지 않게 고장 내 보니 바꾸기 전에는 41개, 바꾼 후에는 **23개**가 실패했습니다. 헤더를 쓰는 테스트를 남겨 둔 덕분에 여전히 잡아냅니다.

### 테스트 예시: 위조 토큰이면 apiKey로 인증 (회원 t110)

```java
// 다른 비밀키로 서명한 user1 토큰 = 우리 서버 입장에서는 위조된 토큰
String forgedAccessToken = Ut.jwt.toString(
        "zyxwvutsrqponmlkjihgfedcba9876543210zyxwvutsrqponmlkjihgfedcba9876543210",
        60,
        Map.of("id", 3, "username", "user1")
);

// 토큰은 무시되고 apiKey(user3)로 인증된다
ResultActions resultActions = mvc
        .perform(
                get("/api/v1/members/me")
                        .header("Authorization", "Bearer user3 " + forgedAccessToken)
        )
        .andDo(print());

resultActions
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("유저3"));   // 059부터 /me는 RsData 없이 바로 응답
```

### 테스트가 진짜로 문제를 잡는지 확인하기 (일부러 고장 내기)

단계마다 코드를 일부러 망가뜨려서 테스트가 실패하는지 확인했습니다.

| 망가뜨린 것 | 실패한 테스트 |
|---|---|
| `BaseEntity.equals`를 예전 코드로 | 글 수정 (본인인데 403) |
| `Post.checkActorCanDelete`를 아무것도 안 하게 | 글 삭제, without permission |
| `Rq`의 Bearer 형식 검사 삭제 | 글 작성, with non-Bearer authorization header |
| 쿠키에 `setHttpOnly(true)` 삭제 | 로그인 |
| `Rq`가 쿠키를 읽지 않게 | 내 정보, with apiKey Cookie / 쿠키로 글 작성 |
| `Ut.jwt.isValid`가 항상 `true`를 돌려주게 | 다른 비밀키·조작·만료 토큰 3개 (**정상 토큰만 확인하는 테스트로는 못 잡음**) |
| `Rq`가 accessToken을 무시하게 | 유효한 accessToken이 apiKey보다 우선 |
| 작성자를 토큰 대신 DB에서 읽게 | 토큰 속 정보로 작성자 생성 (`t105`) |
| 토큰이 멀쩡해도 항상 재발급하게 | 유효한 토큰은 재발급하지 않는다 |
| 재발급 코드 삭제 | 만료·무효 토큰이면 재발급 |
| `isAdmin()`이 항상 `true` | 다건·단건 조회 without permission |
| 글 개수 API의 관리자 검사 삭제 | 일반 회원은 403-1 (**성공만 확인하는 테스트로는 못 잡음**) |
| 가입할 때 `encode` 생략 | BCrypt 해시 저장, 솔트, 로그인 |
| `SecurityConfig` 삭제 | 75개 중 60개 |
| 필터의 `try/catch` 삭제 | 인증 실패 글 작성 테스트 3개 |
| 필터가 로그인·로그아웃도 검사 | 예전 쿠키로 로그인, 틀린 헤더로 로그아웃 |
| `SecurityUser`의 이름 칸에 아이디를 넣음 | 장부에 번호·아이디·이름이 담긴다 |
| 관리자에게 `ROLE_ADMIN`을 안 줌 | 관리자 API 성공 테스트들 + 장부 권한 테스트 (7개) |
| 규칙표에서 `hasRole("ADMIN")` 줄 삭제 | 일반 회원·비로그인 관리자 API 테스트 (6개) |
| 규칙표의 "보기는 누구나"를 로그인 필요로 | 글·댓글 조회 (6개) |
| 재발급 쿠키를 두 번 보냄 | 재발급 쿠키는 한 번만 (`t122`) |
| 필터 에러 응답의 `charset=UTF-8` 삭제 | `t123` (**처음엔 못 잡았음**: MockMvc가 인코딩 기본값을 UTF-8로 채워 주기 때문. 응답 헤더 글자를 직접 보도록 고침) |
| `rq.setActor(member)` 삭제 (077~079) | 22개 |
| `Ut.json`에 `ObjectMapper`를 안 넘겨줌 | 22개 (원인과 다른 `NullPointerException`으로 보임) |
| `Ut.json`에 따로 만든 `ObjectMapper`를 넣음 | `UtJsonTest` 1개 |
| `CustomUserDetailsService`에서 `@Service` 삭제 (087 당시) | `@WithUserDetails`를 쓰는 테스트 |
| `.cors(AbstractHttpConfigurer::disable)`로 CORS 끄기 | CORS 테스트 3개 |
| 기본 로그아웃 다시 켜기 | `/logout` 테스트 1개 |
| 쿠키의 `SameSite` 삭제 / `Domain` 삭제 | 1개 / 2개 |

---

## 18. 알려진 문제와 남은 한계

직접 실행하고 일부러 고장 내 보며 찾은 점입니다. 아직 고치지 않은 것도 있으니, 직접 고쳐 보는 연습 과제로 써도 좋습니다.

| 내용 | 영향 | 상태 |
|---|---|---|
| **운영(prod)에서도 샘플 회원 apiKey가 username** (`BaseInitData`에 조건 없는 `modifyApiKey` 줄이 `if (AppConfig.isNotProd())` 줄과 함께 남아 있음) | prod 프로필로 띄워도 `Bearer user1`이 통함. 실제 운영이라면 누구나 샘플 계정으로 로그인 가능 | 041에서 system만 고쳐졌고, admin·user1~3은 그대로 |
| `AppConfig.isTest()`에 `!`가 붙어 반대로 동작 | 아직 쓰는 곳이 없어 영향 없음 | 그대로 |
| 025~026 사이 댓글 컨트롤러: 내용이 너무 짧으면 RsData가 아닌 기본 에러 | 헤더 파라미터에 `@NotBlank` 등을 붙이면서 스프링의 메서드 검증이 켜졌는데, 댓글 컨트롤러에는 `@Validated`가 없어 `HandlerMethodValidationException`을 처리하는 곳이 없었음 | 027에서 헤더 파라미터가 사라지며 해결 |
| 048~051 `Ut.jwt.isValid`를 망가뜨려도 기존 테스트는 통과 | "거절해야 하는 토큰" 테스트가 없음 | 052에서 직접 테스트 추가 |
| 비밀번호를 평문으로 저장 | DB가 유출되면 비밀번호가 그대로 드러남 | 064에서 BCrypt로 해결 |
| 토큰 확인 후에도 DB를 한 번 조회 | JWT의 장점(DB 없이 확인)을 못 살림 | 056에서 해결 |
| 필터 에러 메시지의 한글이 `???`로 깨짐 | 필터가 `application/json`만 지정해서 응답 문자 인코딩이 ISO-8859-1이 됨. MockMvc 테스트에서는 드러나지 않고 실제 앱에서만 보임 | 071에서 `charset=UTF-8`을 붙여 해결 |
| **로그인이 필요 없는 API도 틀린 apiKey를 보내면 401** | 필터는 인증 정보가 있으면 무조건 검사함. 예: 틀린 키로 `GET /api/v1/posts` → 401-3 | 그대로 |
| **예전 apiKey 쿠키가 남아 있으면 회원가입이 401-3** | 필터의 "검사 생략" 목록에 `/api/v1/members/join`이라고 적혀 있지만 실제 가입 주소는 `POST /api/v1/members`. 규칙표(076)에서는 가입을 허용해도, 그보다 앞선 필터가 틀린 쿠키를 보고 먼저 막음 | 그대로 |
| 토큰 재발급이 두 번 일어남 | 필터와 `Rq.getActor()`가 각각 재발급 → 응답에 `Set-Cookie: accessToken`이 2개 | 077에서 해결(인증은 필터에서만) |
| 인증 코드가 필터와 `Rq` 두 곳에 똑같이 있음 | 고칠 때 두 곳을 다 고쳐야 함 | 077에서 해결(`Rq`는 필터가 넣어 준 회원을 꺼내기만) |
| 숫자가 아닌 글 번호(`/api/v1/posts/abc`)가 400이 아니라 401 | 규칙표의 공개 규칙이 숫자만 받아서, 로그인 안 한 사람에게는 "로그인 필요"로 보임. 로그인한 사람은 예전처럼 400인데, 이 400은 `RsData`가 아닌 스프링 기본 에러 응답이고 개발 실행(devtools)에서는 스택 트레이스까지 담김 | 076부터. 큰 문제는 아니지만 응답 의미가 달라짐 |
| 컨트롤러가 받는 회원 정보가 인증 방법에 따라 다름 | 토큰으로 인증하면 `Rq.getActor()`는 id·username·name만 있는 객체, apiKey로 인증하면 DB에서 읽은 전체 객체 | 080에서 해결(항상 id·username·name만). 가입일 등이 필요하면 `/me`처럼 DB에서 다시 읽어야 함 |
| 다른 주소의 화면에서 보낸 사전 요청이 401 | 로그인이 필요한 API를 브라우저에서 부를 수 없음 | 규칙표가 생긴 076부터의 문제(관리자 주소는 075부터). 090에서 해결 |
| **쿠키 `Domain`이 `localhost`로 고정** | 다른 주소로 배포하면 쿠키가 저장되지 않아 쿠키 로그인이 안 됨 | 089부터. 배포하려면 설정값으로 빼야 함 |
| `SameSite=Strict`라서 다른 사이트의 화면은 쿠키 로그인을 쓸 수 없음 | CORS로 허락한 `https://cdpn.io`도 쿠키는 안 실릴 것으로 예상(직접 시험하지는 않음). `Authorization` 헤더는 영향 없음 | 089부터 |
| `Ut.json.toString`이 변환 실패를 조용히 `null`로 바꿈 | 진짜 원인 대신 엉뚱한 `NullPointerException`이 보임 | 그대로 |
| 세션 관리를 꺼도 막힌 요청에 `JSESSIONID`가 나옴 | 인증에는 안 쓰여 동작에 영향 없음 | 그대로 |
| 필터가 apiKey·accessToken 값을 DEBUG 로그로 남김 | 비밀 값이 로그 파일에 쌓임 | 그대로 |
| 재발급 시 `Authorization` 응답 헤더에 `Bearer `가 없음 | 클라이언트가 그대로 다시 쓰려면 앞에 붙여야 함 | 그대로 |
| 067 단계: Bearer 아닌 헤더 → 500 + 스택 트레이스 | 서버 내부 정보 노출 | 068에서 필터 `try/catch`로 해결 |
| 061 단계: 관리자 검사를 지워도 기존 테스트 통과 | "일반 회원은 막힌다" 테스트가 없음 | 062에서 직접 테스트 추가 |
| JWT 비밀키가 공개 저장소에 있음 | 연습용. 실제로는 환경 변수 등으로 분리해야 함 | 그대로 |

---

## 19. 자주 겪는 문제

### `Bearer user1`이 401-3을 낸다 / `1234`로 로그인이 안 된다 / 앱 실행 후 500 에러가 난다

개발용 DB(`db_dev.mv.db`)는 파일에 저장되어 **이전 데이터가 계속 남고**, `BaseInitData`는 데이터가 이미 있으면 샘플 데이터를 다시 만들지 않습니다.
- 040 이전에 만들어진 DB: 샘플 회원의 apiKey가 무작위 UUID라서 `Bearer user1`이 통하지 않습니다.
- 064 이전에 만들어진 DB: 비밀번호가 평문 `1234`로 저장돼 있어서 BCrypt 비교에 실패하고 로그인이 `401-1`이 됩니다.

**해결:** 앱을 끄고 DB 파일을 지운 뒤 다시 실행합니다.

```bash
rm -f db_dev.mv.db db_dev.trace.db
```

### 로그아웃했는데 응답에 `Max-Age=0`이 없다

정상입니다. Tomcat 11은 수명 0인 쿠키를 `Expires=Thu, 01 Jan 1970 ...`(이미 지난 날짜)로 적습니다. 브라우저는 똑같이 바로 지웁니다([10번 항목](#로그아웃--같은-이름의-빈-쿠키를-수명-0으로-덮어쓰기)).

### 브라우저 콘솔의 `document.cookie`에 apiKey가 안 보인다

정상입니다. `HttpOnly` 쿠키는 자바스크립트에서 보이지 않는 것이 목적입니다. 개발자도구 → Application → Cookies에서 확인하세요.

### 에러 메시지가 `"API ?? ???? ????."`처럼 깨진다

`068`~`070` 단계에서 인증 필터가 보내는 에러(401-2, 401-3)에서만 생깁니다. 필터가 응답 문자 인코딩을 지정하지 않아서입니다([18번 항목](#18-알려진-문제와-남은-한계)). **`071`부터는 고쳐졌습니다.** 예전 단계를 보고 있다면 `resultCode`로 판단하세요.

### 로그인했는데 관리자 API가 403이다 / 로그인 안 했는데 403이 아니라 401이다

정상입니다. **401은 "누군지 모름"**(인증 정보가 없거나 틀림), **403은 "누군지는 알지만 권한 없음"**입니다. 관리자 API는 `admin`, `system` 계정만 200입니다.

### 로그인은 200인데 바로 다음 요청이 401이다 (쿠키 방식)

주소창이 `localhost`인지 확인하세요. `089`부터 쿠키가 `Domain=localhost`라서, `127.0.0.1`이나 다른 주소로 열면 브라우저가 쿠키를 저장하지 않습니다.

### 글 번호에 숫자가 아닌 값을 넣었더니 401이 난다

`076`부터의 동작입니다. 규칙표의 "보기는 누구나" 규칙은 **숫자 번호만** 받기 때문에, `abc` 같은 값은 "로그인이 필요한 그 밖의 API"로 분류됩니다([14번 항목](#정문-규칙표-securityconfig-075076)).

### 응답 헤더에 새 accessToken이 안 나온다

정상일 수 있습니다. 재발급은 **토큰을 보냈는데 그 토큰이 무효할 때만** 일어납니다. 토큰을 안 보냈거나(`Bearer user1`) 유효한 토큰이면 재발급하지 않습니다.

### `Authorization: Bearer {accessToken}`만 보냈더니 401-3

헤더 형식은 `Bearer {apiKey} {accessToken}`입니다. 값을 하나만 보내면 그 값을 **apiKey로** 읽습니다. 아직은 apiKey가 필수입니다.

### 8080 포트가 이미 사용 중이라고 나온다

다른 곳(예: IntelliJ)에서 앱이 이미 실행 중입니다. 그 앱을 끄거나 아래 명령으로 종료합니다.

```bash
kill $(lsof -ti :8080)
```
