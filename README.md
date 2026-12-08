# p-14181-2-practice

Spring Boot로 만든 **글·댓글 REST API**에 **"누가 썼는지"를 붙이고, 그 사람이 진짜 본인인지 확인(인증)하는 과정**을 단계별로 쌓아 올린 연습 프로젝트입니다.

- 참고 강의: [slog.gg/p/14181](https://www.slog.gg/p/14181) 1강 ~ 17강
- 최종 목표: **글을 쓸 때 `apiKey` 파라미터로 작성자를 인증한다.**
- 커밋 하나가 학습 단계 하나입니다. 커밋마다 `001` ~ `014` 태그가 붙어 있어서, 원하는 단계로 코드를 되돌려 가며 공부할 수 있습니다.

---

## 목차

1. [빠르게 실행해 보기](#1-빠르게-실행해-보기)
2. [기술 스택](#2-기술-스택)
3. [폴더 구조](#3-폴더-구조)
4. [데이터 모델과 샘플 데이터](#4-데이터-모델과-샘플-데이터)
5. [API 목록](#5-api-목록)
6. [응답 규칙: RsData와 resultCode](#6-응답-규칙-rsdata와-resultcode)
7. [인증이 발전해 온 과정 (핵심)](#7-인증이-발전해-온-과정-핵심)
8. [커밋별 학습 가이드](#8-커밋별-학습-가이드)
9. [테스트](#9-테스트)
10. [아직 남은 한계와 다음 단계](#10-아직-남은-한계와-다음-단계)
11. [자주 겪는 문제](#11-자주-겪는-문제)

---

## 1. 빠르게 실행해 보기

**필요한 것:** JDK 25 (Gradle은 동봉된 `gradlew`가 알아서 받습니다)

```bash
git clone https://github.com/Minse5k/p-14181-2-practice.git
cd p-14181-2-practice
./gradlew bootRun
```

실행되면 아래 주소를 브라우저로 열어 보세요.

| 주소 | 내용 |
|---|---|
| http://localhost:8080 | 홈 화면 (API 문서 링크) |
| http://localhost:8080/swagger-ui/index.html | Swagger API 문서. 여기서 바로 요청을 보내 볼 수 있습니다 |
| http://localhost:8080/h2-console | DB 내용을 직접 보는 화면 (JDBC URL: `jdbc:h2:./db_dev`, 사용자 `sa`, 비밀번호 없음) |

### 글 작성을 직접 해 보기

글을 쓰려면 회원의 **apiKey**가 필요합니다. apiKey는 회원이 만들어질 때 무작위(UUID)로 생기므로 실행할 때마다 다릅니다.

1. `/h2-console`에 접속해서 아래 SQL로 apiKey를 확인합니다.
   ```sql
   SELECT id, username, nickname, api_key FROM member;
   ```
2. 확인한 apiKey를 쿼리 파라미터로 붙여서 글을 씁니다.
   ```bash
   curl -X POST "http://localhost:8080/api/v1/posts?apiKey=여기에_apiKey" \
     -H "Content-Type: application/json" \
     -d '{"title": "제목입니다", "content": "내용입니다"}'
   ```
3. 응답의 `authorName`이 apiKey 주인의 닉네임인지 확인합니다.

---

## 2. 기술 스택

| 분류 | 사용 기술 |
|---|---|
| 언어 / 빌드 | Java 25, Gradle (Kotlin DSL, `build.gradle.kts`) |
| 프레임워크 | Spring Boot 4.2.0 (Web MVC, Data JPA, Validation) |
| DB | H2 (개발: 파일 `./db_dev`, 테스트: 메모리 `db_test`) |
| 기타 | Lombok, DevTools, springdoc-openapi (Swagger UI) |

설정 파일은 `src/main/resources`에 있습니다.

- `application.yaml`: 공통 설정. 기본 프로필은 `dev`입니다. 실행되는 SQL과 바인딩 값을 로그로 보여 주도록 설정되어 있어서, JPA가 어떤 쿼리를 날리는지 공부하기 좋습니다.
- `application-dev.yaml`: 파일 DB (`./db_dev`)
- `application-test.yaml`: 메모리 DB (테스트가 끝나면 사라짐)

---

## 3. 폴더 구조

`src/main/java/com/back` 아래가 **도메인(`domain`)**과 **공통 기능(`global`)**으로 나뉘어 있습니다.

```
com.back
├── domain                         # 비즈니스 기능별 묶음
│   ├── home/home/controller       # 홈 화면
│   ├── member/member              # 회원
│   │   ├── entity/Member          #   회원 테이블 (username, password, nickname, apiKey)
│   │   ├── repository             #   DB 조회 (findByUsername, findByApiKey)
│   │   └── service/MemberService  #   회원 가입, 조회
│   └── post
│       ├── post                   # 글
│       │   ├── controller         #   /api/v1/posts
│       │   ├── dto/PostDto        #   응답용 데이터
│       │   ├── entity/Post
│       │   ├── repository
│       │   └── service
│       └── postComment            # 댓글
│           ├── controller         #   /api/v1/posts/{postId}/comments
│           ├── dto/PostCommentDto
│           └── entity/PostComment
└── global                         # 모든 도메인이 같이 쓰는 것
    ├── aspect/ResponseAspect      # RsData의 코드대로 HTTP 상태 코드를 맞춰 줌
    ├── exception/ServiceException # "401-1" 같은 결과 코드를 담는 예외
    ├── globalExceptionHandler     # 예외를 깔끔한 JSON 응답으로 바꿔 줌
    ├── initData/BaseInitData      # 앱 시작 시 샘플 데이터 생성
    ├── jpa/entity/BaseEntity      # id, 생성일, 수정일 공통 필드
    ├── rsData/RsData              # 공통 응답 형식
    ├── springDoc                  # Swagger 설정
    └── webMvc                     # CORS 등 웹 설정
```

**한 요청이 흘러가는 순서:**
`Controller`(요청 받기, 입력 검증) → `Service`(업무 처리) → `Repository`(DB) → `Entity` → 다시 `Controller`에서 **DTO**로 바꿔서 응답

---

## 4. 데이터 모델과 샘플 데이터

### 관계

```
Member (회원) 1 ──── N Post (글)
Member (회원) 1 ──── N PostComment (댓글)
Post   (글)   1 ──── N PostComment (댓글)
```

- 글과 댓글은 모두 `author`(작성자)로 `Member`를 가리킵니다.
- 모든 엔티티는 `BaseEntity`를 상속해서 `id`, `createDate`, `modifyDate`를 자동으로 가집니다.
- 작성자는 `@ManyToOne(fetch = LAZY)`라서, 실제로 작성자 정보가 필요해지는 순간에 DB에서 불러옵니다.

```java
@Entity @Getter @NoArgsConstructor
public class Member extends BaseEntity {
    @Column(unique = true) private String username;   // 아이디 (중복 불가)
    private String password;
    private String nickname;
    @Column(unique = true) private String apiKey;     // 인증용 열쇠 (중복 불가)

    public Member(String username, String password, String nickname) {
        this.username = username;
        this.password = password;
        this.nickname = nickname;
        this.apiKey = UUID.randomUUID().toString();    // 가입할 때 자동 발급
    }

    public String getName() { return nickname; }
}
```

### 샘플 데이터 (`BaseInitData`)

앱이 시작될 때 DB가 비어 있으면 아래 데이터를 만듭니다. 이미 데이터가 있으면 건너뜁니다.

| id | username | password | nickname |
|---|---|---|---|
| 1 | system | 1234 | 시스템 |
| 2 | admin | 1234 | 관리자 |
| 3 | user1 | 1234 | 유저1 |
| 4 | user2 | 1234 | 유저2 |
| 5 | user3 | 1234 | 유저3 |

| 글 | 작성자 | 댓글 (작성자) |
|---|---|---|
| 1번 "제목 1" | user1 | 1-1 (user1), 1-2 (user1), 1-3 (user2) |
| 2번 "제목 2" | user1 | 2-1 (user3), 2-2 (user3) |
| 3번 "제목 3" | user2 | 없음 |

---

## 5. API 목록

### 글 `/api/v1/posts`

| 메서드 | 경로 | 설명 | 인증 |
|---|---|---|---|
| GET | `/api/v1/posts` | 글 목록 | 없음 |
| GET | `/api/v1/posts/{id}` | 글 하나 | 없음 |
| POST | `/api/v1/posts?apiKey=...` | 글 작성 | **apiKey 필수** |
| PUT | `/api/v1/posts/{id}` | 글 수정 | 없음 (아직) |
| DELETE | `/api/v1/posts/{id}` | 글 삭제 | 없음 (아직) |

### 댓글 `/api/v1/posts/{postId}/comments`

| 메서드 | 경로 | 설명 | 비고 |
|---|---|---|---|
| GET | `.../comments` | 댓글 목록 | |
| GET | `.../comments/{id}` | 댓글 하나 | |
| POST | `.../comments` | 댓글 작성 | 작성자가 임시로 user1 고정 |
| PUT | `.../comments/{id}` | 댓글 수정 | |
| DELETE | `.../comments/{id}` | 댓글 삭제 | |

### 응답 예시: 글 하나 조회

DTO에는 **화면에 필요한 정보만** 담습니다. 작성자의 비밀번호나 apiKey는 절대 응답에 넣지 않고, `authorId`와 `authorName`만 보냅니다.

```json
{
  "id": 1,
  "createDate": "2026-12-08T10:00:00",
  "modifyDate": "2026-12-08T10:00:00",
  "authorId": 3,
  "authorName": "유저1",
  "title": "제목 1",
  "content": "내용 1"
}
```

댓글 DTO에는 어느 글의 댓글인지 알 수 있도록 `postId`가 추가로 들어갑니다.

---

## 6. 응답 규칙: RsData와 resultCode

작성, 수정, 삭제처럼 "결과"를 알려 줘야 하는 API는 `RsData`로 감싸서 응답합니다.

```java
public record RsData<T>(
        String resultCode,          // "201-1", "401-1" 같은 결과 코드
        @JsonIgnore int statusCode, // resultCode의 앞자리 숫자 (JSON에는 안 나감)
        String msg,                 // 사람이 읽을 메시지
        T data                      // 실제 데이터
) {
    public RsData(String resultCode, String msg, T data) {
        this(resultCode, Integer.parseInt(resultCode.split("-", 2)[0]), msg, data);
    }
}
```

**resultCode 읽는 법:** `앞자리-뒷자리`
- 앞자리는 **HTTP 상태 코드**입니다. 그래서 `"401-1"`이면 실제 HTTP 응답도 401이 됩니다.
- 뒷자리는 같은 상태 안에서 원인을 구분하는 번호입니다.

| resultCode | 의미 | 언제 |
|---|---|---|
| `200-1` | 성공 | 수정, 삭제 성공 |
| `201-1` | 생성됨 | 글·댓글 작성 성공 |
| `400-1` | 잘못된 요청 | 입력값 검증 실패, JSON 문법 오류, apiKey 누락 |
| `401-1` | 인증 실패 | 존재하지 않는 apiKey |
| `404-1` | 없음 | 없는 글 번호 조회 |

### 상태 코드가 맞춰지는 두 가지 길

1. **정상 응답:** `ResponseAspect`가 컨트롤러가 돌려준 `RsData`의 `statusCode`를 HTTP 상태로 설정합니다.
2. **예외 발생:** `GlobalExceptionHandler`가 예외를 잡아서 `RsData`로 바꾸고 상태를 설정합니다.

```java
// 서비스나 컨트롤러 어디서든 이렇게 던지면
throw new ServiceException("401-1", "존재하지 않는 apiKey 입니다.");

// GlobalExceptionHandler가 받아서 401 상태 + JSON으로 응답
@ExceptionHandler(ServiceException.class)
public RsData<Void> handle(ServiceException ex, HttpServletResponse response) {
    RsData<Void> rsData = ex.getRsData();
    response.setStatus(rsData.statusCode());
    return rsData;
}
```

**입력 검증 실패 메시지 형식:** `필드-검증규칙-메시지` (예: `apiKey-NotBlank-must not be blank`)
- 요청 본문(JSON) 검증 실패: `MethodArgumentNotValidException`
- 파라미터 검증 실패 (`@Validated` 컨트롤러): `ConstraintViolationException`

---

## 7. 인증이 발전해 온 과정 (핵심)

이 프로젝트에서 가장 중요한 부분입니다. **"글을 쓴 사람이 누구인지 어떻게 믿을 것인가?"**라는 질문에 단계적으로 답해 갑니다.

### 1단계: 작성자 없음 (002)

기반 프로젝트에는 글에 작성자가 없었습니다. 누가 썼는지 전혀 알 수 없습니다.

### 2단계: 작성자를 붙이되, 임시로 user1 고정 (004)

글·댓글 엔티티에 `author`를 추가했습니다. 하지만 로그인 기능이 없으니 일단 모든 글을 user1이 쓴 것으로 처리했습니다.

### 3단계: username으로 작성자 지정 (008)

```java
public RsData<PostDto> write(@RequestBody @Valid PostWriteReqBody reqBody,
                             @NotBlank @Size(min = 2, max = 30) String username) {
    Member actor = memberService.findByUsername(username).get();
```

- 좋아진 점: 요청에 담긴 username의 회원이 작성자가 됩니다.
- **문제점:** 아이디는 공개 정보입니다. 남의 아이디만 알면 그 사람인 척 글을 쓸 수 있습니다(**사칭**).

### 4단계: password까지 확인 (009 ~ 011)

```java
Member actor = memberService.findByUsername(username)
        .orElseThrow(() -> new ServiceException("401-1", "존재하지 않는 회원입니다."));

if (!actor.getPassword().equals(password))
    throw new ServiceException("401-2", "비밀번호가 일치하지 않습니다.");
```

- 좋아진 점: 비밀번호를 알아야 하므로 사칭이 막힙니다.
- 009 시점의 문제: 실패하면 서버 내부 오류(500)와 긴 에러 내용이 그대로 나갔습니다.
- 010: `ServiceException`을 만들어 실패 원인마다 `401-1`(없는 회원), `401-2`(틀린 비밀번호) 코드를 붙였습니다.
- 011: `GlobalExceptionHandler`가 이 예외를 잡아서 **진짜 HTTP 401**과 깔끔한 JSON으로 응답하게 했습니다.
- **남은 문제:** 글을 쓸 때마다 비밀번호를 보내야 합니다. 비밀번호가 요청에 자주 실릴수록 유출될 위험이 커집니다.

### 5단계: apiKey로 인증 (012 ~ 014) ← 현재

비밀번호 대신 **회원마다 발급되는 무작위 열쇠(apiKey)**를 보냅니다.

```java
// 012: 가입할 때 UUID로 apiKey 자동 발급, 중복 불가
@Column(unique = true) private String apiKey;
this.apiKey = UUID.randomUUID().toString();

// 013: 글 작성은 apiKey 하나로 인증
public RsData<PostDto> write(
        @RequestBody @Valid PostWriteReqBody reqBody,
        @NotBlank @Size(min = 30, max = 50) String apiKey
) {
    Member actor = memberService.findByApiKey(apiKey)
            .orElseThrow(() -> new ServiceException("401-1", "존재하지 않는 apiKey 입니다."));
```

**비밀번호 대신 apiKey를 쓰면 좋은 점**
- 비밀번호가 요청에 실리지 않습니다.
- apiKey는 추측하기 어려운 긴 무작위 문자열입니다.
- 유출되면 apiKey만 새로 발급하면 됩니다(비밀번호를 바꿀 필요가 없음).

**요청별 결과 (014의 테스트로 확인)**

| 요청 | 결과 |
|---|---|
| 올바른 apiKey | `201-1`, apiKey 주인이 작성자 |
| 존재하지 않는 apiKey | `401-1`, 글이 만들어지지 않음 |
| apiKey 없음 | `400-1` (`apiKey-NotBlank-must not be blank`), 글이 만들어지지 않음 |
| 너무 짧은 apiKey | `400-1` (`@Size(min = 30, max = 50)` 위반) |

`unique = true`를 붙인 이유: username이나 apiKey가 겹치면 "이 열쇠의 주인이 누구인가?"에 답이 둘이 되어 인증이 무너집니다. DB 단계에서 중복을 아예 막습니다.

---

## 8. 커밋별 학습 가이드

원하는 단계로 이동해서 코드를 읽고 실행해 볼 수 있습니다.

```bash
git checkout 008        # 008 단계 코드로 이동 (태그 이름 = 커밋 번호)
git diff 007 008        # 007 → 008에서 무엇이 바뀌었는지 보기
git checkout main       # 최신으로 돌아오기
```

> 단계를 바꿔서 앱을 실행할 때는 `db_dev.mv.db` 파일을 지우세요. 이전 단계의 데이터가 남아 있으면 오류가 납니다 ([11번 항목](#11-자주-겪는-문제) 참고).

| 태그 | 내용 | 공부 포인트 |
|---|---|---|
| `001` | 프로젝트 초기 세팅 | Spring Boot 프로젝트 생성, Gradle을 Kotlin DSL(`.kts`)로 변환 |
| `002` | 기반 프로젝트(p-14172-2 068) 가져오기 | 글·댓글 CRUD, RsData, 예외 처리, Swagger가 갖춰진 출발점 |
| `003` | 회원(Member) 엔티티 추가, 샘플 회원 5명 생성 | 엔티티, Repository, Service 만들기. `BaseInitData`로 초기 데이터 넣기 |
| `004` | 글·댓글에 작성자(author) 추가 | `@ManyToOne(fetch = LAZY)` 연관관계. 작성자는 임시로 user1 |
| `005` | PostDto에 authorId, authorName 추가 | DTO에 필요한 정보만 담기(비밀번호 등은 숨김) |
| `006` | PostCommentDto에 authorId, authorName, postId 추가 | 댓글이 어느 글 소속인지 응답에 포함 |
| `007` | 테스트에 작성자·postId 검사 추가 | 기능을 추가했으면 테스트로 확인하기 |
| `008` | username으로 작성자 지정, ConstraintViolationException 처리 | `@Validated` + 파라미터 검증. **사칭이 가능하다는 문제 체험** |
| `009` | password까지 확인해서 사칭 방지 | 비밀번호 비교. 실패 시 500이 나는 문제 체험 |
| `010` | ServiceException 도입, 401-1·401-2 결과 코드 | 실패 원인을 코드로 구분하는 커스텀 예외 |
| `011` | GlobalExceptionHandler에서 ServiceException 처리 | `@RestControllerAdvice`로 예외를 HTTP 401 응답으로 변환 |
| `012` | Member에 apiKey 추가, username·apiKey에 unique 설정 | UUID 발급, DB 유니크 제약 |
| `013` | 글 작성 인증을 apiKey 파라미터 방식으로 변경 | 비밀번호 대신 apiKey로 인증 |
| `014` | apiKey 인증 테스트 추가 | 성공, 잘못된 키, 키 없음 세 가지 경우 검증 |

**추천 공부 순서**
1. `002`에서 기본 구조(Controller → Service → Repository, RsData, 예외 처리)를 먼저 이해합니다.
2. `003` ~ `007`에서 "작성자"라는 개념이 엔티티 → DTO → 테스트로 퍼져 나가는 흐름을 봅니다.
3. `008` → `009` → `011` → `013`을 차례로 실행하며 **같은 요청이 단계마다 어떻게 다르게 처리되는지** 직접 비교해 봅니다. 이 부분이 가장 중요합니다.

---

## 9. 테스트

```bash
./gradlew test
```

- 테스트는 `test` 프로필(메모리 DB)로 실행되므로, 개발용 DB(`db_dev`)에 영향을 주지 않습니다.
- `MockMvc`로 실제 HTTP 요청처럼 API를 호출하고, 응답 코드·JSON 내용·DB 상태를 검사합니다.
- 결과 보고서: `build/reports/tests/test/index.html`

| 테스트 클래스 | 개수 | 검사 내용 |
|---|---|---|
| `ApiV1PostControllerTest` | 12 | 글 작성·수정·삭제·조회, 404, 입력값 누락, 잘못된 JSON, **apiKey 인증 3종 (t10 ~ t12)** |
| `ApiV1PostCommentControllerTest` | 5 | 댓글 조회·작성·수정·삭제 |

apiKey 테스트 예시 (t11: 잘못된 apiKey):

```java
long postCountBefore = postService.count();

ResultActions resultActions = mvc
        .perform(
                post("/api/v1/posts")
                        .param("apiKey", "00000000-0000-0000-0000-000000000000")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "title": "제목",
                                    "content": "내용"
                                }
                                """)
        )
        .andDo(print());

resultActions
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.resultCode").value("401-1"))
        .andExpect(jsonPath("$.msg").value("존재하지 않는 apiKey 입니다."));

// 인증에 실패했으니 글이 저장되면 안 된다
assertThat(postService.count()).isEqualTo(postCountBefore);
```

---

## 10. 아직 남은 한계와 다음 단계

지금 코드는 **"글 작성"만** 인증합니다. 다음 강의들에서 이어서 해결할 부분입니다.

| 한계 | 왜 문제인가 |
|---|---|
| 글 수정·삭제에 인증이 없음 | 아무나 남의 글을 고치거나 지울 수 있음 |
| 댓글 작성자가 user1로 고정 | 누가 써도 user1이 쓴 것으로 저장됨 |
| apiKey를 URL 쿼리 파라미터로 보냄 | URL은 서버 로그, 브라우저 기록 등에 남기 쉬워서 apiKey가 노출될 수 있음. 보통은 `Authorization: Bearer <apiKey>` **헤더**로 보냄 |
| apiKey를 받을 방법이 없음 | 로그인 API가 없어서 지금은 DB에서 직접 확인해야 함 |
| 비밀번호를 평문으로 저장 | DB가 유출되면 비밀번호가 그대로 드러남. 실제 서비스는 암호화(해시)해서 저장 |

---

## 11. 자주 겪는 문제

### 앱 실행 후 API가 500 에러를 낸다

개발용 DB는 파일(`db_dev.mv.db`)에 저장되고 `ddl-auto: update` 설정이라 **이전 데이터가 계속 남습니다.** 또 `BaseInitData`는 데이터가 이미 있으면 샘플 데이터를 다시 만들지 않습니다.

그래서 예를 들어 "작성자가 없던 시절(002)"에 만든 글이 남아 있으면, 작성자를 읽으려다 `null` 때문에 오류가 납니다.

**해결:** 앱을 끄고 DB 파일을 지운 뒤 다시 실행합니다.

```bash
rm -f db_dev.mv.db db_dev.trace.db
```

### 8080 포트가 이미 사용 중이라고 나온다

다른 곳(예: IntelliJ)에서 앱이 이미 실행 중입니다. 그 앱을 끄거나, 아래 명령으로 8080을 쓰는 프로세스를 종료합니다.

```bash
kill $(lsof -ti :8080)
```
