package com.wbw.pdf;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DocumentPdfStyleTest {

    private final ObjectMapper mapper = new ObjectMapper();

    /** 프론트가 실제로 저장하는 형식 (문서 21과 같은 구조) */
    private static final String DOC = """
            {"type":"doc","attrs":{"wbw":{
              "style":{"color":"#252525","fontSize":16,"fontFamily":"Georgia","lineHeight":1.9,
                       "uiFontFamily":"Georgia","letterSpacing":"0px","paragraphSpacing":0.8},
              "layout":{"page":"A4","viewMode":"single","marginTop":24,"marginLeft":24,"marginRight":24,
                        "marginBottom":24,"firstLineIndent":true}}},
             "content":[{"type":"paragraph"}]}
            """;

    @Test
    void readsFrontendDocumentSettings() throws Exception {
        DocumentPdfStyle s = DocumentPdfStyle.from(mapper.readTree(DOC));
        assertThat(s.fontFamily()).isEqualTo("Georgia");
        assertThat(s.fontSize()).isEqualTo("16px");
        assertThat(s.lineHeight()).isEqualTo("1.9");
        assertThat(s.letterSpacing()).isEqualTo("0px");
        assertThat(s.paragraphSpacing()).isEqualTo("0.8em");
        assertThat(s.color()).isEqualTo("#252525");
        assertThat(s.firstLineIndent()).isTrue();
        assertThat(s.pageSize()).isEqualTo(PdfOptions.PageSize.A4);
        assertThat(s.marginTop()).isEqualTo(24.0);
        assertThat(s.marginLeft()).isEqualTo(24.0);
    }

    @Test
    void requestValuesWinOverDocumentLayout() throws Exception {
        DocumentPdfStyle s = DocumentPdfStyle.from(mapper.readTree(DOC));
        PdfOptions merged = s.applyTo(new PdfOptions(PdfOptions.PageSize.A5, null, null, null, null, 10.0, false));
        assertThat(merged.pageSizeOrDefault()).isEqualTo(PdfOptions.PageSize.A5);
        assertThat(merged.left()).isEqualTo(10.0);   // 요청 값
        assertThat(merged.top()).isEqualTo(24.0);    // 문서 값
        assertThat(merged.titleIncluded()).isFalse();
    }

    @Test
    void documentWithoutSettingsFallsBackToDefaults() throws Exception {
        DocumentPdfStyle s = DocumentPdfStyle.from(mapper.readTree("{\"type\":\"doc\",\"content\":[]}"));
        assertThat(s).isEqualTo(DocumentPdfStyle.EMPTY);
        assertThat(s.applyTo(null).left()).isEqualTo(PdfOptions.DEFAULT_MARGIN_MM);
    }

    @Test
    void invalidValuesAreIgnored() throws Exception {
        DocumentPdfStyle s = DocumentPdfStyle.from(mapper.readTree("""
                {"type":"doc","attrs":{"wbw":{
                  "style":{"color":"red;x","fontSize":"16px;color:red","lineHeight":99,"letterSpacing":"wide"},
                  "layout":{"page":"HUGE","marginTop":100,"firstLineIndent":"yes"}}}}
                """));
        assertThat(s.color()).isNull();
        assertThat(s.fontSize()).isNull();
        assertThat(s.lineHeight()).isNull();
        assertThat(s.letterSpacing()).isNull();
        assertThat(s.pageSize()).isNull();
        assertThat(s.marginTop()).isNull();
        assertThat(s.firstLineIndent()).isNull();
    }
}
