package com.wbw.pdf;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class FontCatalogTest {

    @TempDir
    Path dir;

    private FontCatalog catalogWith(String... files) throws Exception {
        for (String f : files) {
            Files.createFile(dir.resolve(f));
        }
        return new FontCatalog(List.of(dir));
    }

    private Map<String, FontCatalog.FontInfo> byFamily(FontCatalog catalog) {
        return catalog.list().stream().collect(Collectors.toMap(FontCatalog.FontInfo::family, Function.identity()));
    }

    @Test
    void microsoftFontsAreSubstitutedWithOpenFonts() throws Exception {
        // 학교 서버와 같은 구성: Pretendard, Gelasio, 나눔명조, 나눔고딕 (fonts-nanum 파일명)
        FontCatalog catalog = catalogWith("Pretendard-Regular.ttf", "Gelasio-Regular.ttf",
                "NanumMyeongjo.ttf", "NanumGothic.ttf");
        Map<String, FontCatalog.FontInfo> fonts = byFamily(catalog);

        assertThat(fonts.get("Georgia").pdfAvailable()).isFalse();
        assertThat(fonts.get("Georgia").pdfFont()).isEqualTo("Gelasio");
        assertThat(fonts.get("Batang").pdfAvailable()).isFalse();
        assertThat(fonts.get("Batang").pdfFont()).isEqualTo("Nanum Myeongjo");
        assertThat(fonts.get("Malgun Gothic").pdfAvailable()).isFalse();
        assertThat(fonts.get("Malgun Gothic").pdfFont()).isEqualTo("Pretendard");

        assertThat(fonts.get("Gelasio").pdfAvailable()).isTrue();
        assertThat(fonts.get("Pretendard").pdfFont()).isEqualTo("Pretendard");
        // 파일이 없는 글꼴은 같은 계열의 한글 글꼴로
        assertThat(fonts.get("Noto Serif KR").pdfFont()).isEqualTo("Nanum Myeongjo");
        assertThat(fonts.get("Noto Sans KR").pdfFont()).isEqualTo("Pretendard");
    }

    @Test
    void fontInfoExposesPdfFontStackForEditorCss() throws Exception {
        FontCatalog catalog = catalogWith("Pretendard-Regular.ttf", "Gelasio-Regular.ttf",
                "NanumMyeongjo.ttf", "NanumGothic.ttf");
        FontCatalog.FontInfo georgia = byFamily(catalog).get("Georgia");
        assertThat(georgia.pdfFontStack())
                .containsExactly("Gelasio", "Nanum Myeongjo", "Pretendard", "Nanum Gothic");
        assertThat(georgia.pdfFont()).isEqualTo(georgia.pdfFontStack().get(0));
    }

    @Test
    void koreanNamesAreRecognizedAsAliases() throws Exception {
        FontCatalog catalog = catalogWith();
        assertThat(catalog.find("바탕")).get().extracting(FontCatalog.FontFace::family).isEqualTo("Batang");
        assertThat(catalog.find("'맑은 고딕'")).get().extracting(FontCatalog.FontFace::family).isEqualTo("Malgun Gothic");
        assertThat(catalog.find("georgia")).get().extracting(FontCatalog.FontFace::family).isEqualTo("Georgia");
        assertThat(catalog.find("Comic Sans MS")).isEmpty();
    }

    @Test
    void pdfChainKeepsKoreanFallbackAfterLatinFont() throws Exception {
        FontCatalog catalog = catalogWith("Pretendard-Regular.ttf", "Gelasio-Regular.ttf", "NanumMyeongjo.ttf");
        // Georgia 본문의 한글은 Gelasio에 없으므로 뒤의 한글 글꼴로 그려진다
        assertThat(catalog.pdfChain(catalog.find("Georgia").orElseThrow()))
                .containsExactly("Gelasio", "Nanum Myeongjo", "Pretendard");
    }

    @Test
    void noFontFilesMeansNoPdfFont() throws Exception {
        FontCatalog catalog = catalogWith();
        assertThat(catalog.list()).allSatisfy(f -> {
            assertThat(f.pdfAvailable()).isFalse();
            assertThat(f.pdfFont()).isNull();
        });
    }
}
