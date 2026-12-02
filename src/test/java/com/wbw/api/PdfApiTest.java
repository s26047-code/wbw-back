package com.wbw.api;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PdfApiTest extends ApiTestSupport {

    private long createDoc() throws Exception {
        JsonNode content = mapper.readTree("""
                {"type":"doc","content":[
                  {"type":"paragraph","attrs":{"lineHeight":2},"content":[{"type":"text","text":"Hello <PDF> & world","marks":[{"type":"bold"}]}]},
                  {"type":"paragraph","attrs":{"pageBreak":true}},
                  {"type":"paragraph","content":[{"type":"text","text":"second","marks":[{"type":"textStyle","attrs":{"fontSize":"20px","letterSpacing":"0.1em"}}]}]}
                ]}
                """);
        return read(mvc.perform(postAs(ALICE, "/api/documents", Map.of("title", "My/Essay", "content", content)))
                .andReturn()).get("id").asLong();
    }

    @Test
    void exportsPdfWithOptions() throws Exception {
        long id = createDoc();
        MvcResult result = mvc.perform(postAs(ALICE, "/api/documents/{id}/pdf",
                        Map.of("pageSize", "A5", "orientation", "LANDSCAPE", "marginTop", 15, "marginLeft", 10), id))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(header().string("Content-Disposition", containsString("MyEssay.pdf")))
                .andReturn();
        byte[] pdf = result.getResponse().getContentAsByteArray();
        assertThat(new String(pdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
    }

    @Test
    void exportsWithDefaultOptionsWhenBodyIsEmpty() throws Exception {
        long id = createDoc();
        mvc.perform(postAs(ALICE, "/api/documents/{id}/pdf", Map.of(), id))
                .andExpect(status().isOk());
    }

    @Test
    void rejectsInvalidOptions() throws Exception {
        long id = createDoc();
        mvc.perform(postAs(ALICE, "/api/documents/{id}/pdf", Map.of("marginTop", 100), id))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        mvc.perform(postAs(ALICE, "/api/documents/{id}/pdf",
                        Map.of("pageSize", "A5", "marginLeft", 60, "marginRight", 60), id))
                .andExpect(status().isBadRequest());
        mvc.perform(postAs(ALICE, "/api/documents/{id}/pdf", Map.of("pageSize", "HUGE"), id))
                .andExpect(status().isBadRequest());
    }

    @Test
    void previewHtmlShowsAppliedParagraphStyles() throws Exception {
        long id = createDoc();
        mvc.perform(postAs(ALICE, "/api/documents/{id}/pdf/html", Map.of("pageSize", "A5"), id))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", containsString("text/html")))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .string(containsString("line-height:2;")))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .string(containsString("@page{size:148mm 210mm;")))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .string(containsString("word-break:keep-all;")));
        mvc.perform(postAs(BOB, "/api/documents/{id}/pdf/html", Map.of(), id)).andExpect(status().isNotFound());
    }

    @Test
    void defaultMarginIs24mmOnEverySide() throws Exception {
        long id = createDoc();
        mvc.perform(postAs(ALICE, "/api/documents/{id}/pdf/html", Map.of(), id))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .string(containsString("@page{size:210mm 297mm;margin:24mm 24mm 24mm 24mm;}")));
        // 요청에 보낸 값은 그대로 적용
        mvc.perform(postAs(ALICE, "/api/documents/{id}/pdf/html",
                        Map.of("marginTop", 10, "marginRight", 15, "marginBottom", 20, "marginLeft", 30), id))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .string(containsString("margin:10mm 15mm 20mm 30mm;")));
    }

    @Test
    void documentSettingsFromFrontendAreApplied() throws Exception {
        JsonNode content = mapper.readTree("""
                {"type":"doc","attrs":{"wbw":{
                  "style":{"color":"#252525","fontSize":16,"fontFamily":"Georgia","lineHeight":1.9,"letterSpacing":"0px","paragraphSpacing":0.8},
                  "layout":{"page":"A4","marginTop":24,"marginLeft":24,"marginRight":24,"marginBottom":24,"firstLineIndent":true}}},
                 "content":[{"type":"paragraph","content":[{"type":"text","text":"첫 줄\\n이어지는 문장"}]}]}
                """);
        long id = read(mvc.perform(postAs(ALICE, "/api/documents", Map.of("title", "설정 문서", "content", content)))
                .andReturn()).get("id").asLong();

        String html = mvc.perform(postAs(ALICE, "/api/documents/{id}/pdf/html", Map.of("includeTitle", false), id))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        org.assertj.core.api.Assertions.assertThat(html)
                .contains("margin:24mm 24mm 24mm 24mm;")
                .contains("color:#252525;")
                .contains("font-size:16px;line-height:1.9;letter-spacing:0px;")
                .contains("p,h1,h2,h3{margin:0 0 0.8em 0;}")
                .contains("p{text-indent:1em;}")
                .contains("<p>첫 줄이어지는 문장</p>")
                .contains("-fs-max-justification-inter-char:0;")
                .doesNotContain("<br/>");

        // 요청 값이 문서 설정보다 우선
        mvc.perform(postAs(ALICE, "/api/documents/{id}/pdf/html", Map.of("marginLeft", 10), id))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .string(containsString("margin:24mm 24mm 24mm 10mm;")));
    }

    @Test
    void cannotExportOthersDocument() throws Exception {
        long id = createDoc();
        mvc.perform(postAs(BOB, "/api/documents/{id}/pdf", Map.of(), id)).andExpect(status().isNotFound());
    }
}
