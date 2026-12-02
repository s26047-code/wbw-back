package com.wbw.pdf;

import com.wbw.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * 서비스에서 제공하는 글꼴 목록과 PDF 대체 규칙.
 * <p>
 * family 값은 프론트엔드 CSS font-family 및 TipTap textStyle.fontFamily 에 그대로 사용한다.
 * aliases 에 있는 이름(예: "바탕", "맑은 고딕")으로 보내도 같은 글꼴로 인식한다.
 * <p>
 * PDF에는 고정 굵기(static) TTF만 직접 임베드한다. (WOFF2·가변 글꼴·CFF 기반 OTF/TTC는 한글이 깨질 수 있어 사용하지 않음)
 * 라이선스상 서버에 둘 수 없는 글꼴(Georgia·바탕·맑은 고딕 = Microsoft 글꼴)은 파일 없이 목록에만 두고,
 * PDF에서는 substitutes 의 무료(OFL) 글꼴로 대체한다.
 * <p>
 * 글꼴 파일은 아래 순서로 찾는다.
 * <ol>
 *   <li>app.pdf.font-dir (기본 ./fonts) — 저장소에 포함된 글꼴(Gelasio)과 배포 스크립트가 받은 글꼴(Pretendard)</li>
 *   <li>/usr/share/fonts/truetype/nanum — 리눅스 서버의 fonts-nanum 패키지</li>
 *   <li>Windows 글꼴 폴더 — 로컬 개발 PC에 나눔 글꼴이 설치된 경우</li>
 * </ol>
 */
@Component
public class FontCatalog {

    private static final Logger log = LoggerFactory.getLogger(FontCatalog.class);

    /**
     * @param regularFiles / boldFiles 배포판마다 다른 파일명 후보 (앞쪽 우선). 비어 있으면 PDF용 파일을 두지 않는 글꼴
     * @param aliases      같은 글꼴로 인식할 다른 이름
     * @param substitutes  이 글꼴 파일이 없을 때 PDF에서 대신 쓸 글꼴 (앞쪽 우선)
     * @param korean       한글 글자를 포함하는 글꼴인지 (대체 순서 결정에 사용)
     */
    public record FontFace(String family, String label, String generic, List<String> regularFiles,
                           List<String> boldFiles, List<String> aliases, List<String> substitutes, boolean korean) {
    }

    /**
     * @param pdfAvailable 이 글꼴 파일 자체가 PDF에 임베드되는지
     * @param pdfFont      PDF에서 실제로 쓰이는 글꼴 (대체 포함). 쓸 수 있는 글꼴이 하나도 없으면 null
     * @param pdfFontStack PDF의 font-family 순서. 앞 글꼴에 없는 글자(예: Gelasio의 한글)는 다음 글꼴로 그려진다.
     *                     작성 화면 CSS도 이 순서로 지정하고 웹폰트를 로드하면 화면과 PDF의 글꼴이 같아진다.
     */
    public record FontInfo(String family, String label, String generic, boolean pdfAvailable, String pdfFont,
                           List<String> pdfFontStack) {
    }

    private static final List<String> NONE = List.of();

    private static final List<FontFace> FONTS = List.of(
            // ---- 서버에 임베드하는 무료(OFL) 글꼴 ----
            new FontFace("Pretendard", "프리텐다드 (Pretendard)", "sans-serif",
                    List.of("Pretendard-Regular.ttf"), List.of("Pretendard-Bold.ttf"),
                    List.of("프리텐다드"), List.of("Nanum Gothic", "Noto Sans KR"), true),
            new FontFace("Noto Serif KR", "본명조 (Noto Serif KR)", "serif",
                    List.of("NotoSerifKR-Regular.ttf"), List.of("NotoSerifKR-Bold.ttf"),
                    List.of("본명조"), List.of("Nanum Myeongjo", "Gowun Batang"), true),
            new FontFace("Noto Sans KR", "본고딕 (Noto Sans KR)", "sans-serif",
                    List.of("NotoSansKR-Regular.ttf"), List.of("NotoSansKR-Bold.ttf"),
                    List.of("본고딕"), List.of("Pretendard", "Nanum Gothic"), true),
            new FontFace("Nanum Myeongjo", "나눔명조", "serif",
                    List.of("NanumMyeongjo-Regular.ttf", "NanumMyeongjo.ttf"),
                    List.of("NanumMyeongjo-Bold.ttf", "NanumMyeongjoBold.ttf"),
                    List.of("나눔명조"), List.of("Noto Serif KR", "Gowun Batang"), true),
            new FontFace("Nanum Gothic", "나눔고딕", "sans-serif",
                    List.of("NanumGothic-Regular.ttf", "NanumGothic.ttf"),
                    List.of("NanumGothic-Bold.ttf", "NanumGothicBold.ttf"),
                    List.of("나눔고딕"), List.of("Pretendard", "Noto Sans KR"), true),
            new FontFace("Gowun Batang", "고운바탕", "serif",
                    List.of("GowunBatang-Regular.ttf"), List.of("GowunBatang-Bold.ttf"),
                    List.of("고운바탕"), List.of("Nanum Myeongjo", "Noto Serif KR"), true),
            new FontFace("Gowun Dodum", "고운돋움", "sans-serif",
                    List.of("GowunDodum-Regular.ttf"), NONE,
                    List.of("고운돋움"), List.of("Pretendard", "Nanum Gothic"), true),
            new FontFace("Gelasio", "Gelasio (Georgia 호환)", "serif",
                    List.of("Gelasio-Regular.ttf"), List.of("Gelasio-Bold.ttf"),
                    NONE, List.of("Nanum Myeongjo"), false),

            // ---- 라이선스상 서버에 둘 수 없는 글꼴 (Microsoft) → PDF에서 대체 ----
            new FontFace("Georgia", "Georgia (PDF: Gelasio)", "serif", NONE, NONE,
                    NONE, List.of("Gelasio", "Nanum Myeongjo"), false),
            new FontFace("Batang", "바탕 (PDF: 나눔명조)", "serif", NONE, NONE,
                    List.of("바탕", "BatangChe", "바탕체"), List.of("Nanum Myeongjo", "Noto Serif KR", "Gowun Batang"), true),
            new FontFace("Malgun Gothic", "맑은 고딕 (PDF: Pretendard)", "sans-serif", NONE, NONE,
                    List.of("맑은 고딕", "MalgunGothic"), List.of("Pretendard", "Nanum Gothic", "Noto Sans KR"), true)
    );

    private final List<Path> searchDirs;

    @Autowired
    public FontCatalog(AppProperties props) {
        this(defaultSearchDirs(props));
    }

    FontCatalog(List<Path> searchDirs) {
        this.searchDirs = List.copyOf(searchDirs);
        List<String> available = FONTS.stream().filter(this::hasFile).map(FontFace::family).toList();
        if (available.isEmpty()) {
            log.warn("PDF용 글꼴(TTF)을 찾지 못했습니다. PDF의 한글이 표시되지 않습니다. "
                    + "서버라면 'sudo apt install fonts-nanum', 또는 {} 에 TTF를 넣으세요.", this.searchDirs.get(0));
        } else {
            log.info("PDF 글꼴 {}개 임베드 가능: {}", available.size(), available);
        }
    }

    private static List<Path> defaultSearchDirs(AppProperties props) {
        String dir = props.pdf() != null && props.pdf().fontDir() != null ? props.pdf().fontDir() : "./fonts";
        List<Path> dirs = new ArrayList<>();
        dirs.add(Path.of(dir).toAbsolutePath().normalize());
        dirs.add(Path.of("/usr/share/fonts/truetype/nanum"));
        String windir = System.getenv("WINDIR");
        if (windir != null) {
            dirs.add(Path.of(windir, "Fonts"));
            String localAppData = System.getenv("LOCALAPPDATA");
            if (localAppData != null) {
                dirs.add(Path.of(localAppData, "Microsoft", "Windows", "Fonts"));
            }
        }
        return dirs;
    }

    public List<FontInfo> list() {
        return FONTS.stream()
                .map(f -> {
                    List<String> chain = pdfChain(f);
                    return new FontInfo(f.family(), f.label(), f.generic(), hasFile(f),
                            chain.isEmpty() ? null : chain.get(0), chain);
                })
                .toList();
    }

    public boolean isKnown(String family) {
        return find(family).isPresent();
    }

    /** family 또는 alias 로 글꼴을 찾는다. 따옴표·대소문자는 무시한다. */
    public Optional<FontFace> find(String family) {
        if (family == null) {
            return Optional.empty();
        }
        String normalized = family.replace("\"", "").replace("'", "").trim();
        return FONTS.stream()
                .filter(f -> f.family().equalsIgnoreCase(normalized)
                        || f.aliases().stream().anyMatch(a -> a.equalsIgnoreCase(normalized)))
                .findFirst();
    }

    public List<FontFace> all() {
        return FONTS;
    }

    /**
     * PDF에서 이 글꼴을 요청했을 때 실제로 쓰는 글꼴 이름 목록 (임베드 가능한 것만, 우선순위 순).
     * 선택한 글꼴 → 지정된 대체 글꼴 → 같은 계열의 한글 글꼴 → 나머지 한글 글꼴 → 나머지 글꼴.
     * 앞 글꼴에 없는 글자(예: Gelasio의 한글)는 뒤 글꼴로 그려진다.
     */
    public List<String> pdfChain(FontFace face) {
        Set<String> chain = new LinkedHashSet<>();
        if (hasFile(face)) {
            chain.add(face.family());
        }
        for (String sub : face.substitutes()) {
            find(sub).filter(this::hasFile).ifPresent(f -> chain.add(f.family()));
        }
        for (int pass = 0; pass < 3; pass++) {
            for (FontFace f : FONTS) {
                if (!hasFile(f)) {
                    continue;
                }
                boolean sameGeneric = f.generic().equals(face.generic());
                boolean match = switch (pass) {
                    case 0 -> sameGeneric && f.korean();
                    case 1 -> f.korean();
                    default -> true;
                };
                if (match) {
                    chain.add(f.family());
                }
            }
        }
        return List.copyOf(chain);
    }

    public boolean hasFile(FontFace face) {
        return regularPath(face).isPresent();
    }

    public Optional<Path> regularPath(FontFace face) {
        return resolve(face.regularFiles());
    }

    public Optional<Path> boldPath(FontFace face) {
        return resolve(face.boldFiles());
    }

    private Optional<Path> resolve(List<String> candidates) {
        for (Path dir : searchDirs) {
            for (String name : candidates) {
                Path p = dir.resolve(name);
                if (Files.isRegularFile(p)) {
                    return Optional.of(p);
                }
            }
        }
        return Optional.empty();
    }
}
