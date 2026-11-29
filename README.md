# 작문 플랫폼 백엔드

## 2. 배포

### 방법 A: 서버에 Docker로 배포 (권장)
Docker가 설치된 리눅스 서버(예: AWS Lightsail, 오라클 클라우드, 개인 서버)에서:
```bash
# 프로젝트 업로드 후
cd backend
cp .env.example .env   # 값 채우기 (아래 운영 설정 참고)
docker compose up -d --build
docker compose logs -f app
```
- MySQL과 백엔드가 함께 실행되고, DB 데이터는 `db-data` 볼륨에 보관됩니다.
- 앱은 서버 내부(127.0.0.1:8080)에서만 열리므로 앞단에 HTTPS 리버스 프록시를 둡니다. Caddy 예시:
  ```
  내도메인.com {
      handle /api/* { reverse_proxy 127.0.0.1:8080 }
      handle /oauth2/* { reverse_proxy 127.0.0.1:8080 }
      handle /login/oauth2/* { reverse_proxy 127.0.0.1:8080 }
      handle { root * /srv/frontend; try_files {path} /index.html; file_server }
  }
  ```
  프론트엔드 빌드 결과물과 API를 **같은 도메인**에서 서비스하면 쿠키·CSRF 설정이 가장 단순합니다.

### 방법 B: JAR 파일로 실행
```bat
gradlew.bat bootJar
java -jar build\libs\wbw-backend-0.1.0.jar
```
`.env` 는 실행 위치(작업 디렉터리)에서 읽습니다.

### 운영 환경 `.env` 체크리스트
| 항목 | 값 |
|---|---|
| `FRONTEND_URL`, `CORS_ALLOWED_ORIGINS` | `https://내도메인.com` |
| `SESSION_COOKIE_SECURE` | `true` |
| `SESSION_COOKIE_SAME_SITE` | 같은 도메인이면 `lax`, 프론트와 API 도메인이 다르면 `none` |
| `DB_PASSWORD`, `MYSQL_ROOT_PASSWORD` | 길고 무작위인 값 |
| 구글 콘솔 | 운영 리디렉션 URI 추가 |

## 3. 구조
```
src/main/java/com/wbw/
├─ auth/       구글 OIDC 사용자 처리, @LoginUser, SPA용 CSRF
├─ user/       사용자, /api/me
├─ settings/   개인 글쓰기 환경
├─ folder/     폴더 (삭제 시 안의 글까지 함께 삭제)
├─ document/   글 CRUD, 자동 저장 버전 충돌 처리, 글자 수 계산, TipTap JSON 처리
├─ share/      공유 링크, 비밀번호 인증, 시도 횟수 제한
├─ pdf/        TipTap JSON → XHTML → PDF, 글꼴 목록
├─ config/     보안·CORS·설정값
└─ common/     공통 예외/에러 응답
```

## 4. 알아둘 제약
- **세션은 서버 메모리에 저장**됩니다. 서버를 재시작하면 다시 로그인해야 하고, 서버 여러 대로 늘리려면 Spring Session(JDBC/Redis)을 추가해야 합니다.
- 공유 비밀번호 시도 제한도 메모리 기반이며 서버 1대를 전제로 합니다.
- 글 삭제와 폴더 삭제는 영구 삭제입니다(휴지통 없음).
