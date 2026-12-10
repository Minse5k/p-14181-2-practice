# p-14181-2-practice

Spring Boot로 만든 **글·댓글 REST API**에 **"누가 썼는지"를 붙이고, 그 사람이 진짜 본인인지 확인(인증)하고, 그 일을 할 권한이 있는지 확인(인가)하는 과정**을 단계별로 쌓아 올린 연습 프로젝트입니다.

- 참고 강의: [slog.gg/p/14181](https://www.slog.gg/p/14181) 1강 ~ 75강
- 1차 목표(1~17강): **글을 쓸 때 `apiKey`로 작성자를 인증한다.**
- 2차 목표(18~24강): **회원가입·로그인으로 apiKey를 받고, `Authorization: Bearer` 헤더에 담아 보낸다.**
- 3차 목표(25~75강)
  - 1부 마무리(25~40강): 글·댓글의 **수정·삭제 권한 체크(인가)**, 인증 코드를 `Rq` 한 곳으로 모으기, 내 정보 API
  - 2부(41~59강): **HttpOnly 쿠키**로 apiKey를 주고받기, 로그아웃
  - 3부(60~75강): **JWT 액세스 토큰**을 발급하고, DB 조회 없이 검증할 수 있는 토큰으로 인증
- 커밋 하나가 학습 단계 하나입니다. 커밋마다 `001` ~ `053` 태그가 붙어 있어서, 원하는 단계로 코드를 되돌려 가며 공부할 수 있습니다.

---

## 목차

1. [빠르게 실행해 보기](#1-빠르게-실행해-보기)
2. [기술 스택](#2-기술-스택)
3. [폴더 구조](#3-폴더-구조)
4. [데이터 모델과 샘플 데이터](#4-데이터-모델과-샘플-데이터)
5. [API 목록](#5-api-목록)
6. [응답 규칙: RsData와 resultCode](#6-응답-규칙-rsdata와-resultcode)
7. [인증이 발전해 온 과정 (핵심)](#7-인증이-발전해-온-과정-핵심)
8. [인가: 권한 체크 (27~39강)](#8-인가-권한-체크-2739강)
9. [Rq: 요청마다 "지금 누구인가"를 알려 주는 도우미](#9-rq-요청마다-지금-누구인가를-알려-주는-도우미)
10. [쿠키와 XSS, HttpOnly (41~59강)](#10-쿠키와-xss-httponly-4159강)
11. [JWT 액세스 토큰 (60~75강)](#11-jwt-액세스-토큰-6075강)
12. [Postman과 Swagger로 테스트하기](#12-postman과-swagger로-테스트하기)
13. [커밋별 학습 가이드](#13-커밋별-학습-가이드)
14. [테스트](#14-테스트)
15. [강사님 코드에서 발견한 점과 남은 한계](#15-강사님-코드에서-발견한-점과-남은-한계)
16. [자주 겪는 문제](#16-자주-겪는-문제)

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

### 가장 쉬운 방법: 샘플 회원의 apiKey = username (53~54강)

개발·테스트 환경에서는 샘플 회원(admin, user1~3, system)의 apiKey가 **username과 같습니다.** 로그인하지 않고 바로 쓸 수 있습니다.

```bash
curl -X POST http://localhost:8080/api/v1/posts \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer user1" \
  -d '{"title": "제목입니다", "content": "내용입니다"}'
```

> 예전 단계에서 만든 `db_dev.mv.db`가 남아 있으면 샘플 회원의 apiKey가 무작위 값이라 `Bearer user1`이 통하지 않습니다. 앱을 끄고 DB 파일을 지운 뒤 다시 실행하세요([16번 항목](#16-자주-겪는-문제)).

### 로그인해서 쓰기

1. 로그인합니다. 응답 본문으로 `apiKey`와 `accessToken`을 받고, 같은 값이 **쿠키**로도 내려옵니다.
   ```bash
   curl -i -X POST http://localhost:8080/api/v1/members/login \
     -H "Content-Type: application/json" \
     -d '{"username": "user1", "password": "1234"}'
   ```
   ```
   Set-Cookie: apiKey=user1; Path=/; HttpOnly
   Set-Cookie: accessToken=eyJhbGciOiJIUzUxMiJ9....; Path=/; HttpOnly

   {"resultCode":"200-1","msg":"유저1님 환영합니다.",
    "data":{"item":{"id":3,...,"name":"유저1"},"apiKey":"user1","accessToken":"eyJhbGciOiJIUzUxMiJ9...."}}
   ```
2. 글을 씁니다. 인증 정보는 세 가지 중 아무 방법으로나 보낼 수 있습니다.
   ```bash
   # (가) apiKey만
   -H "Authorization: Bearer user1"
   # (나) apiKey + accessToken (75강 형식: Bearer {apiKey} {accessToken})
   -H "Authorization: Bearer user1 eyJhbGciOiJIUzUxMiJ9...."
   # (다) 쿠키 (브라우저는 로그인 때 받은 쿠키를 자동으로 보냅니다)
   -H "Cookie: apiKey=user1; accessToken=eyJhbGciOiJIUzUxMiJ9...."
   ```
3. 내 정보 확인: `GET /api/v1/members/me`
4. 로그아웃: `DELETE /api/v1/members/logout` → 두 쿠키가 지워집니다.

---

## 2. 기술 스택

| 분류 | 사용 기술 |
|---|---|
| 언어 / 빌드 | Java 25, Gradle (Kotlin DSL, `build.gradle.kts`) |
| 프레임워크 | Spring Boot 4.2.0 (Web MVC, Data JPA, Validation) |
| DB | H2 (개발: 파일 `./db_dev`, 테스트: 메모리 `db_test`) |
| JWT | jjwt 0.13.0 (`jjwt-api`, `jjwt-impl`, `jjwt-jackson`) |
| 기타 | Lombok, DevTools, springdoc-openapi (Swagger UI) |

설정 파일은 `src/main/resources`에 있습니다.

- `application.yaml`: 공통 설정. 기본 프로필은 `dev`. 실행되는 SQL과 바인딩 값을 로그로 보여 줍니다. 73강부터 JWT 설정이 들어 있습니다.
  ```yaml
  custom:
    jwt:
      secretKey: abcdefghijklmnopqrstuvwxyz0123456789...   # 연습용 값
    accessToken:
      expirationSeconds: "#{60*20}"                       # 20분
  ```
- `application-dev.yaml`: 파일 DB (`./db_dev`)
- `application-test.yaml`: 메모리 DB (테스트가 끝나면 사라짐)

> **주의:** 이 비밀키는 강의를 따라 공개 저장소에 그대로 올린 연습용 값입니다. 실제 서비스에서는 비밀키를 코드나 공개 설정 파일에 두지 말고 환경 변수 등으로 따로 관리해야 합니다. 비밀키를 아는 사람은 누구든 "진짜" 토큰을 만들 수 있기 때문입니다.

---

## 3. 폴더 구조

```
com.back
├── domain
│   ├── home/home/controller            # 홈 화면
│   ├── member/member
│   │   ├── controller                  #   /api/v1/members (가입, 로그인, 내 정보, 로그아웃)
│   │   ├── dto/MemberDto               #   응답용 회원 정보 (비밀번호·apiKey 제외)
│   │   ├── entity/Member               #   username, password, nickname, apiKey
│   │   ├── repository                  #   findByUsername, findByApiKey
│   │   └── service
│   │       ├── MemberService           #   가입(중복 확인), 조회, 토큰 발급·해석 창구
│   │       └── AuthTokenService        #   JWT 액세스 토큰 만들기·해석하기 (64~74강)
│   └── post
│       ├── post                        # 글 (entity에 권한 체크 메서드)
│       └── postComment                 # 댓글 (entity에 권한 체크 메서드)
├── global
│   ├── app/AppConfig                   # 지금 dev/test/prod 중 무엇인지 알려 줌 (54강)
│   ├── aspect/ResponseAspect           # RsData의 코드대로 HTTP 상태 코드를 맞춰 줌
│   ├── exception/ServiceException      # "401-1" 같은 결과 코드를 담는 예외
│   ├── globalExceptionHandler          # 예외를 깔끔한 JSON 응답으로 바꿔 줌
│   ├── initData/BaseInitData           # 앱 시작 시 샘플 데이터 생성
│   ├── jpa/entity/BaseEntity           # id, 생성일, 수정일 공통 필드
│   ├── rq/Rq                           # 요청에서 "지금 누구인가"를 꺼내 줌, 쿠키 굽기·지우기 (31~75강)
│   ├── rsData/RsData                   # 공통 응답 형식
│   ├── springDoc                       # Swagger 설정 (Bearer 로그인 버튼, 57강)
│   └── webMvc                          # CORS 등 웹 설정
└── standard/util/Ut                    # Ut.jwt.toString / isValid / payload (66~71강)
```

**한 요청이 흘러가는 순서 (현재):**
`Controller` → `rq.getActor()`로 "누구인가" 확인(인증) → `entity.checkActorCanXxx(actor)`로 "해도 되는가" 확인(인가) → `Service` → `Repository` → 응답은 **DTO**로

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

| id | username | password | nickname | apiKey (개발·테스트) |
|---|---|---|---|---|
| 1 | system | 1234 | 시스템 | `system` |
| 2 | admin | 1234 | 관리자 | `admin` |
| 3 | user1 | 1234 | 유저1 | `user1` |
| 4 | user2 | 1234 | 유저2 | `user2` |
| 5 | user3 | 1234 | 유저3 | `user3` |

새로 가입한 회원의 apiKey는 여전히 무작위 UUID입니다.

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
| GET | `/api/v1/members/me` | 내 정보 | **필요** |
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
| `400-1` | 잘못된 요청 | 입력값 검증 실패, JSON 문법 오류, 필수 헤더 누락(25강) |
| `401-1` | 인증 실패 | **인증 정보 없음 "로그인 후 이용해주세요."** / 로그인: 없는 아이디 |
| `401-2` | 인증 실패 | **Authorization 헤더가 Bearer 형식이 아님** / 로그인: 틀린 비밀번호 |
| `401-3` | 인증 실패 | **API 키가 유효하지 않음** |
| `403-1` | 권한 없음 | 남의 글·댓글 **수정** |
| `403-2` | 권한 없음 | 남의 글·댓글 **삭제** |
| `404-1` | 없음 | 없는 글 번호 조회 |
| `409-1` | 충돌 | 회원가입: 이미 존재하는 아이디 |

**401과 403의 차이**
- **401 Unauthorized**: "당신이 누구인지 모르겠다" → 인증 문제. 로그인하면 해결될 수 있음.
- **403 Forbidden**: "누구인지는 알지만, 그건 당신이 할 수 없는 일이다" → 인가(권한) 문제. 로그인해도 해결 안 됨.

상태 코드가 맞춰지는 길은 두 가지입니다.
1. **정상 응답:** `ResponseAspect`가 `RsData.statusCode`를 HTTP 상태로 설정
2. **예외:** `GlobalExceptionHandler`가 예외를 `RsData`로 바꾸고 상태 설정
   (`ServiceException`, 검증 예외, `MissingRequestHeaderException`(25강) 등)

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
| 10 | 045~052 | **JWT accessToken** 먼저, 안 되면 apiKey | (76강~) 토큰만으로 회원 객체 만들기 |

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

8~10단계는 아래 9·10·11번 항목에서 자세히 다룹니다.

---

## 8. 인가: 권한 체크 (27~39강)

**인증(Authentication)**은 "누구인가", **인가(Authorization)**는 "그 사람이 이걸 해도 되는가"입니다. 27~30강에서 글·댓글의 수정·삭제를 작성자 본인만 할 수 있게 했고, 36강에서 그 규칙을 **엔티티 안으로** 옮겼습니다.

```java
// Post.java (36강, 38강에서 메시지에 번호 추가)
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

### `BaseEntity.equals`를 고친 이유 (27강, 023)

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

27~30강까지는 수정·삭제·작성 컨트롤러마다 "헤더 읽기 → Bearer 떼기 → apiKey로 회원 찾기"가 **똑같이 반복**됐습니다. 31~33강에서 이것을 `Rq`(Request의 줄임) 클래스로 모았습니다.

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

### `@RequestScope`를 빼도 되는 이유 (31~35강)

31강에서는 요청마다 새 `Rq`를 만들려고 `@RequestScope`를 붙였습니다. 35강에서는 이걸 뺐습니다. 이제 `Rq`는 앱 전체에 **하나만** 있는데도 괜찮은 이유는, 주입받은 `HttpServletRequest`가 진짜 요청이 아니라 **"지금 이 스레드가 처리 중인 요청"을 그때그때 찾아 주는 대리 객체**이기 때문입니다.

> 직접 확인: 세 사용자가 동시에 글 30개를 써도 작성자가 30개 모두 정확했습니다.

### `getActor()`의 현재 모습 (75강)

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

    if (!accessToken.isBlank()) {
        Map<String, Object> payload = memberService.payload(accessToken);

        if (payload != null) {
            int id = (int) payload.get("id");
            member = memberService.findById(id) // 임시코드, 추후 DB 조회 없이 회원객체 생성할 예정
                    .orElse(null);
        }
    }

    if (member == null) {
        member = memberService
                .findByApiKey(apiKey)
                .orElseThrow(() -> new ServiceException("401-3", "API 키가 유효하지 않습니다."));
    }

    return member;
}
```

**순서를 말로 풀면**
1. `Authorization` 헤더가 있으면 거기서, 없으면 쿠키에서 apiKey·accessToken을 꺼낸다. (**헤더가 쿠키보다 우선**)
2. apiKey가 없으면 `401-1`.
3. accessToken이 **유효하면** 그 토큰의 주인으로 인증한다.
4. 토큰이 없거나 위조·만료됐으면 apiKey로 인증하고, 그것도 틀리면 `401-3`.

**실제로 확인한 결과**

| 보낸 것 | 결과 |
|---|---|
| 아무것도 없음 | `401-1` |
| `Authorization: Token user1` | `401-2` |
| `Authorization: Bearer 없는키` | `401-3` |
| 헤더 user1 + 쿠키 user2 | 유저1 (헤더 우선) |
| `Bearer 아무키 {user1의 유효한 토큰}` | 유저1 (토큰 우선) |
| `Bearer user3 {내용을 조작한 토큰}` | 유저3 (토큰 무시, apiKey로) |
| 쿠키 `accessToken`만 | `401-1` (apiKey는 아직 필수) |

---

## 10. 쿠키와 XSS, HttpOnly (41~59강)

### apiKey를 브라우저 어디에 둘까? (41~44강, 이론)

| 저장 위치 | 특징 |
|---|---|
| 자바스크립트 변수 | 새로고침·페이지 이동하면 사라짐 |
| 로컬 스토리지 | 남아 있지만, **자바스크립트로 읽을 수 있음** |
| 쿠키 | 요청할 때 브라우저가 **자동으로 같이 보냄** |

**XSS(크로스 사이트 스크립팅)**: 게시글 내용 등에 악성 스크립트를 몰래 넣어, 다른 사람의 브라우저에서 실행되게 하는 공격입니다. 스크립트가 실행되면 로컬 스토리지나 일반 쿠키에 있는 apiKey를 읽어 공격자에게 보낼 수 있습니다(43강의 탈취 시나리오).

### HttpOnly 쿠키 (46~49강)

`HttpOnly`가 붙은 쿠키는 **자바스크립트로 읽을 수 없고**, 오직 요청에 실려 서버로만 갑니다. XSS로 스크립트가 실행되더라도 apiKey를 훔쳐 갈 수 없습니다. 대신 **브라우저 쪽에서는 지울 수도 없어서, 로그아웃은 서버가 해 줘야 합니다**(55강).

```java
// Rq.setCookie (48·49·59강)
public void setCookie(String name, String value) {
    if (value == null) value = "";

    Cookie cookie = new Cookie(name, value);
    cookie.setPath("/");        // 사이트의 모든 주소에 쿠키를 보냄
    cookie.setHttpOnly(true);   // 자바스크립트에서 못 읽게

    // 값이 없다면 해당 쿠키변수를 삭제하라는 뜻
    if (value.isBlank()) {
        cookie.setMaxAge(0);
    }

    resp.addCookie(cookie);
}

public void deleteCookie(String name) {
    setCookie(name, null);
}
```

### 로그아웃 = 같은 이름의 빈 쿠키를 "수명 0"으로 덮어쓰기 (55강)

서버는 브라우저의 쿠키를 직접 지울 수 없습니다. 대신 같은 이름·같은 path의 빈 쿠키를 수명 0으로 보내면 브라우저가 지웁니다.

```
Set-Cookie: apiKey=; Expires=Thu, 01 Jan 1970 00:00:10 GMT; Path=/; HttpOnly
```

> 강의 화면에는 `Max-Age=0`이 보이는데 여기서는 `Expires=1970년...`만 보입니다. 코드는 같고, 쿠키를 헤더 글자로 바꾸는 **Tomcat 11**이 수명 0을 "이미 지난 날짜"로 적기 때문입니다. 효과는 똑같습니다.

### 헤더와 쿠키를 둘 다 받는 이유 (47·50~52강)

- 브라우저(웹 화면)는 쿠키가 편합니다. 로그인만 하면 이후 요청에 자동으로 실립니다.
- 모바일 앱, 다른 서버, Postman 같은 곳은 헤더가 편합니다.
- 그래서 `Rq.getActor()`는 **헤더를 먼저 보고, 없으면 쿠키**를 봅니다.

---

## 11. JWT 액세스 토큰 (60~75강)

### 왜 또 다른 토큰이 필요한가? (60~63강, 이론)

apiKey 방식은 요청마다 `SELECT * FROM member WHERE api_key = ?`로 **DB를 조회해야** 진짜인지 알 수 있습니다. 

**JWT(JSON Web Token)**는 내용과 함께 **서명**이 들어 있는 토큰입니다. 서버는 비밀키만 있으면 "내가 발급한 토큰이 맞는지, 중간에 바뀌지 않았는지, 만료되지 않았는지"를 **DB 없이** 확인할 수 있습니다. 강의 계획에서는 apiKey가 앞으로 **리프레시 토큰**(토큰을 다시 받기 위한 열쇠) 역할을 맡게 됩니다.

JWT는 점(`.`)으로 나뉜 세 부분입니다.

```
eyJhbGciOiJIUzUxMiJ9 . eyJ1c2VybmFtZSI6InVzZXIxIiwiaWQiOjMsImlhdCI6...fQ . g16_Xmo...
     헤더(알고리즘)              내용(payload)                                 서명
```

내용 부분은 **암호화가 아니라 단순 인코딩(Base64)**이라 누구나 읽을 수 있습니다. 그래서 비밀번호 같은 비밀 정보를 넣으면 안 됩니다. 우리 토큰에는 `id`, `username`, 발급 시각(`iat`), 만료 시각(`exp`)만 들어 있습니다(67·68강).

```json
{"username":"user1","id":3,"iat":1796888767,"exp":1796889967}
```

`exp - iat = 1200초 = 20분` (73강 설정값)

### 코드 흐름

```java
// Ut.jwt.toString (66강): 비밀키로 서명한 JWT 만들기
String jwt = Jwts.builder()
        .claims(claims)
        .issuedAt(issuedAt)
        .expiration(expiration)
        .signWith(secretKey)
        .compact();

// Ut.jwt.isValid / payload (70·71강): 서명·만료를 확인하고, 문제가 있으면 false / null
Jwts.parser()
        .verifyWith(secretKey)
        .build()
        .parseSignedClaims(jwtStr);
```

```java
// AuthTokenService (68·72·73강)
String genAccessToken(Member member) {
    long id = member.getId();
    String username = member.getUsername();

    return Ut.jwt.toString(
            secret,
            expireSeconds,
            Map.of("id", id, "username", username)
    );
}
```

- 74강: 로그인하면 accessToken을 발급해 **응답 본문과 쿠키**로 줍니다. 로그아웃하면 accessToken 쿠키도 지웁니다.
- 74강: `AuthTokenService`의 메서드는 `MemberService`를 통해서만 쓰도록 바깥 공개를 막았습니다(package-private).
- 75강: `Rq.getActor()`가 accessToken을 먼저 확인합니다([9번 항목](#getactor의-현재-모습-75강)). 아직은 토큰의 id로 DB를 한 번 조회하는 **임시 코드**이고, 다음 강의에서 DB 조회 없이 회원 객체를 만들 예정입니다.

> 직접 확인: 토큰의 내용(id)을 다른 회원으로 바꿔치기하거나 서명을 한 글자 바꾸면 `isValid`가 `false`가 되고, `Rq`는 그 토큰을 무시하고 apiKey로 넘어갑니다.

---

## 12. Postman과 Swagger로 테스트하기

### Postman (21·22·24·26강)

1. **콜렉션 변수 `apiKey` (21강):** 콜렉션 → Variables 탭에서 `apiKey` 추가. 요청에는 `{{apiKey}}`로 씁니다.
2. **로그인할 때 자동 저장 (22강):** 로그인 요청의 Scripts → Post-response에 아래 스크립트를 넣습니다.
   ```javascript
   if (pm.response.code === 200) {
       const apiKey = pm.response.json().data?.apiKey;

       if (apiKey) {
           pm.collectionVariables.set("apiKey", apiKey);
           console.log("apiKey 저장 완료");
       }
   }
   ```
3. **Authorization 탭의 Bearer Token (24강):** Auth Type을 Bearer Token으로 고르고 Token에 `{{apiKey}}`를 입력하면, Postman이 `Authorization: Bearer ...` 헤더를 붙여 줍니다.
4. **인증 정보 상속 (26강):** 요청은 폴더의, 폴더는 콜렉션의 인증 설정을 물려받을 수 있습니다. 요청의 Authorization 탭을 **Inherit auth from parent**로 두고 콜렉션에서 한 번만 Bearer Token을 설정하면 모든 요청에 적용됩니다.
5. **쿠키 (48강~):** 로그인하면 Postman이 쿠키를 저장해서 이후 요청에 자동으로 보냅니다. 응답 아래 **Cookies** 탭이나 오른쪽 위 Cookies에서 확인·삭제할 수 있습니다.

> Postman 왼쪽 목록에는 **저장된 상태**가 보입니다. 메서드를 바꾸고 저장하지 않으면(탭의 주황 점) 목록에는 예전 메서드가 그대로 보입니다. `Cmd + S`로 저장하세요.

### Swagger (56·57강)

- **56강:** 쿠키 방식이라 Swagger 화면에서 **로그인 API를 실행하기만 하면** 이후 요청에 쿠키가 같이 갑니다. 로그아웃하면 쿠키가 지워집니다.
- **57강:** `@SecurityScheme`과 `@SecurityRequirement(name = "bearerAuth")`를 붙여 오른쪽 위에 **Authorize** 버튼이 생겼습니다. 여기에 `user1`(또는 `user1 {accessToken}`)을 넣으면 `Authorization: Bearer ...`로 요청합니다.

```java
@SecurityScheme(
        name = "bearerAuth",
        type = SecuritySchemeType.HTTP,
        bearerFormat = "JWT",
        scheme = "bearer"
)
```

---

## 13. 커밋별 학습 가이드

```bash
git checkout 030        # 030 단계 코드로 이동 (태그 이름 = 커밋 번호)
git diff 029 030        # 029 → 030에서 무엇이 바뀌었는지 보기
git checkout main       # 최신으로 돌아오기
```

> 단계를 바꿔서 앱을 실행할 때는 `db_dev.mv.db`를 지우세요([16번 항목](#16-자주-겪는-문제)).

### 1부: apiKey 인증 만들기 (1~17강)

| 태그 | 내용 |
|---|---|
| `001` | 프로젝트 초기 세팅 |
| `002` | 기반 프로젝트(p-14172-2 068) 가져오기 |
| `003` | 회원 엔티티, 샘플 회원 5명 |
| `004` | 글·댓글에 작성자(author), 임시로 user1 |
| `005`~`007` | DTO에 작성자·postId, 테스트 |
| `008` | username으로 작성자 지정 (**사칭 가능** 체험) |
| `009`~`011` | password 확인, ServiceException, 401 응답 |
| `012`~`014` | apiKey 발급, apiKey 인증, 테스트 |
| `015` | README |

### 2부: 회원가입·로그인과 헤더 인증 (18~24강)

| 태그 | 강 | 내용 |
|---|---|---|
| `016`~`018` | 18~20 | 회원가입, 중복 확인을 서비스로, 로그인으로 apiKey 발급 |
| `019` | 본인 | 회원가입·로그인 실패 테스트 |
| `020` | 23 | `Authorization: Bearer` 헤더 |
| `021` | 21·22·24 | README, Postman |

### 3부: 인가, Rq, 쿠키, JWT (25~75강)

| 태그 | 강 | 내용 | 공부 포인트 |
|---|---|---|---|
| `022` | 25 | 헤더 누락을 `400-1`로 | `@ExceptionHandler(MissingRequestHeaderException.class)` |
| `023` | 27 | 글 수정 권한 체크, `BaseEntity.equals` 수정 | 인가, LAZY 프록시와 equals |
| `024` | 28 | 글 삭제 권한 체크 | |
| `025` | 29 | 댓글 작성자를 인증된 회원으로 | |
| `026` | 30 | 댓글 수정·삭제 권한 체크 | |
| `027` | 31~33 | **Rq 도입**, `401-1·401-2·401-3` | 중복 코드 모으기, 요청 범위 빈 |
| `028` | 34~35 | `@RequestScope` 제거 | 주입된 `HttpServletRequest`는 대리 객체 |
| `029` | 36 | 권한 체크를 엔티티로, `403-2` | 규칙은 그 규칙의 주인에게 |
| `030` | 37 | "로그인 후 이용해주세요." | |
| `031` | 38 | 글 인증·권한 테스트, 메시지에 번호 | |
| `032` | 39 | 댓글 권한 테스트 | |
| `033` | 40 | 내 정보 API | |
| `034` | 본인 | Bearer 형식 아님, 내 정보 401, 댓글 인증 테스트 | |
| `035` | 48 | 로그인 시 apiKey 쿠키 | `HttpServletResponse.addCookie` |
| `036` | 49 | 쿠키에 `Path=/`, `HttpOnly` | XSS 방어 |
| `037` | 50~51 | 헤더가 없으면 쿠키로 인증 | |
| `038` | 52 | `getCookieValue`, `getHeader` 정리 | `Optional`, 스트림 |
| `039` | 본인 | 헤더 우선, 빈 쿠키, 쿠키로 글 작성 테스트 | |
| `040` | 53~54 | 샘플 회원 apiKey = username, `AppConfig` | 프로필(dev/test/prod) |
| `041` | 55 | 로그아웃 | 서버가 쿠키를 지우는 법 |
| `042` | 57 | Swagger Authorize 버튼 | `@SecurityScheme` |
| `043` | 59 | 쿠키 삭제 리팩토링 | |
| `044` | 본인 | 샘플 키, 로그인→로그아웃 흐름 테스트 | |
| `045` | 64~65 | jjwt, `AuthTokenService`, JWT 생성 | |
| `046` | 66 | `Ut.jwt.toString` | |
| `047` | 68 | `genAccessToken` | 토큰에 담을 정보 |
| `048` | 69~71 | `Ut.jwt.isValid`, `Ut.jwt.payload` | 서명·만료 검증 |
| `049` | 72~73 | 비밀키·만료시간을 설정 파일로 | `@Value`, SpEL `#{60*20}` |
| `050` | 74 | 로그인 시 accessToken 발급 | |
| `051` | 75 | accessToken 우선 인증 | |
| `052` | 본인 | 위조·만료 토큰 거절, 토큰 우선/대체 인증 테스트 | |
| `053` | | README (이 문서) | |

**코드 없는 강의:** 26(Postman 상속), 34, 41~47(쿠키·XSS 이론), 56(Swagger 쿠키 로그인), 58(인증 시나리오 설명), 60~63(JWT 이론), 67(토큰에 담을 정보)

**추천 공부 순서**
1. `022`~`029`: 인증(401)과 인가(403)가 어떻게 다른지, 반복 코드가 `Rq`와 엔티티로 정리되는 과정
2. `035`~`043`: 같은 요청을 curl로 헤더 / 쿠키로 각각 보내 보기. 브라우저 개발자도구(Application → Cookies)에서 HttpOnly 확인
3. `045`~`051`: 로그인 응답의 accessToken을 [jwt.io](https://jwt.io) 같은 곳에 붙여 내용이 그대로 보이는 것 확인, 한 글자 바꿔서 거절되는 것 확인

---

## 14. 테스트

```bash
./gradlew test
```

- `test` 프로필(메모리 DB)로 실행되므로 개발용 DB(`db_dev`)에 영향을 주지 않습니다.
- 결과 보고서: `build/reports/tests/test/index.html`

| 테스트 클래스 | 개수 | 검사 내용 |
|---|---|---|
| `ApiV1MemberControllerTest` | 16 | 가입, 로그인(쿠키 발급), 내 정보(헤더·쿠키), 로그아웃 |
| `AuthTokenServiceTest` | 7 | JWT 생성·검증·내용 꺼내기, **다른 비밀키·조작·만료 토큰 거절** |
| `ApiV1PostControllerTest` | 17 | 글 CRUD, 입력 검증, 인증 실패 3종, 권한 없음, 쿠키로 작성 |
| `ApiV1PostCommentControllerTest` | 9 | 댓글 CRUD, 권한 없음, 인증된 작성자 |
| **합계** | **49** | |

- 강사님 테스트는 `t1`, `t2`, … 이고, **직접 추가한 테스트는 `t101`부터** 번호를 붙여 구분했습니다. 강사님이 나중에 추가하는 테스트와 이름이 겹치지 않게 하기 위해서입니다.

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
        .andExpect(jsonPath("$.data.name").value("유저3"));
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
| `Ut.jwt.isValid`가 항상 `true`를 돌려주게 | 다른 비밀키·조작·만료 토큰 3개 (**강사님 테스트만으로는 못 잡음**) |
| `Rq`가 accessToken을 무시하게 | 유효한 accessToken이 apiKey보다 우선 |

---

## 15. 강사님 코드에서 발견한 점과 남은 한계

실습하며 확인한 점입니다. 강의 흐름을 따르기 위해 코드는 강사님 코드 그대로 두었습니다.

| 내용 | 영향 | 상태 |
|---|---|---|
| **운영(prod)에서도 샘플 회원 apiKey가 username** (`BaseInitData`에 조건 없는 `modifyApiKey` 줄이 `if (AppConfig.isNotProd())` 줄과 함께 남아 있음) | prod 프로필로 띄워도 `Bearer user1`이 통함. 실제 운영이라면 누구나 샘플 계정으로 로그인 가능 | 55강에서 system만 고쳐졌고, 75강까지 admin·user1~3은 그대로 |
| `AppConfig.isTest()`에 `!`가 붙어 반대로 동작 | 아직 쓰는 곳이 없어 영향 없음 | 그대로 |
| 29~32강 사이 댓글 컨트롤러: 내용이 너무 짧으면 RsData가 아닌 기본 에러 | 헤더 파라미터에 `@NotBlank` 등을 붙이면서 스프링의 메서드 검증이 켜졌는데, 댓글 컨트롤러에는 `@Validated`가 없어 `HandlerMethodValidationException`을 처리하는 곳이 없었음 | 33강(027)에서 헤더 파라미터가 사라지며 해결 |
| 48~51강 `Ut.jwt.isValid`를 망가뜨려도 강사님 테스트는 통과 | "거절해야 하는 토큰" 테스트가 없음 | 052에서 직접 테스트 추가 |
| 비밀번호를 평문으로 저장 | DB가 유출되면 비밀번호가 그대로 드러남 | 104강 예정 |
| 토큰 확인 후에도 DB를 한 번 조회 | JWT의 장점(DB 없이 확인)을 아직 못 살림 | 76강~ 예정 |
| JWT 비밀키가 공개 저장소에 있음 | 연습용. 실제로는 환경 변수 등으로 분리해야 함 | 그대로 |

---

## 16. 자주 겪는 문제

### `Bearer user1`이 401-3을 낸다 / 앱 실행 후 500 에러가 난다

개발용 DB(`db_dev.mv.db`)는 파일에 저장되어 **이전 데이터가 계속 남고**, `BaseInitData`는 데이터가 이미 있으면 샘플 데이터를 다시 만들지 않습니다. 053 이전에 만들어진 DB라면 샘플 회원의 apiKey가 무작위 UUID라서 `Bearer user1`이 통하지 않습니다.

**해결:** 앱을 끄고 DB 파일을 지운 뒤 다시 실행합니다.

```bash
rm -f db_dev.mv.db db_dev.trace.db
```

### 로그아웃했는데 응답에 `Max-Age=0`이 없다

정상입니다. Tomcat 11은 수명 0인 쿠키를 `Expires=Thu, 01 Jan 1970 ...`(이미 지난 날짜)로 적습니다. 브라우저는 똑같이 바로 지웁니다([10번 항목](#로그아웃--같은-이름의-빈-쿠키를-수명-0으로-덮어쓰기-55강)).

### 브라우저 콘솔의 `document.cookie`에 apiKey가 안 보인다

정상입니다. `HttpOnly` 쿠키는 자바스크립트에서 보이지 않는 것이 목적입니다. 개발자도구 → Application → Cookies에서 확인하세요.

### `Authorization: Bearer {accessToken}`만 보냈더니 401-3

75강 형식은 `Bearer {apiKey} {accessToken}`입니다. 값을 하나만 보내면 그 값을 **apiKey로** 읽습니다. 아직은 apiKey가 필수입니다.

### 8080 포트가 이미 사용 중이라고 나온다

다른 곳(예: IntelliJ)에서 앱이 이미 실행 중입니다. 그 앱을 끄거나 아래 명령으로 종료합니다.

```bash
kill $(lsof -ti :8080)
```
