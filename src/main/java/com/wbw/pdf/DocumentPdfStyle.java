package com.wbw.pdf;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 프론트엔드가 문서 본문 JSON 최상위 attrs.wbw 에 저장하는 문서별 글쓰기 설정.
 * <pre>
 * {"type":"doc","attrs":{"wbw":{
 *   "style":  {"fontFamily":"Georgia","fontSize":16,"lineHeight":1.9,"letterSpacing":"0px","paragraphSpacing":0.8,"color":"#252525"},
 *   "layout": {"page":"A4","marginTop":24,"marginRight":24,"marginBottom":24,"marginLeft":24,"firstLineIndent":true}
 * }}, "content":[...]}
 * </pre>
 * 값이 없거나 형식이 맞지 않는 항목은 null 이며, 그 경우 사용자 설정(/api/settings) 값을 쓴다.
 * 모든 CSS 값은 검증된 형식으로만 만든다.
 */
public record DocumentPdfStyle(
        String fontFamily,
        String fontSize,
        String lineHeight,
        String letterSpacing,
        String paragraphSpacing,
        String color,
        Boolean firstLineIndent,
        PdfOptions.PageSize pageSize,
        Double marginTop,
        Double marginRight,
        Double marginBottom,
        Double marginLeft
) {
    private static final Pattern HEX_COLOR = Pattern.compile("^#(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{6})$");

    public static final DocumentPdfStyle EMPTY = new DocumentPdfStyle(
            null, null, null, null, null, null, null, null, null, null, null, null);

    public static DocumentPdfStyle from(JsonNode doc) {
        if (doc == null) {
            return EMPTY;
        }
        JsonNode wbw = doc.path("attrs").path("wbw");
        if (!wbw.isObject()) {
            return EMPTY;
        }
        JsonNode style = wbw.path("style");
        JsonNode layout = wbw.path("layout");

        String fontFamily = text(style.get("fontFamily"));
        String fontSize = TiptapHtmlRenderer.cssLength(style.get("fontSize"), "px", 6, 96, 6, 72, 0.3, 6);
        String lineHeight = TiptapHtmlRenderer.lineHeightCss(style.get("lineHeight"));
        String letterSpacing = TiptapHtmlRenderer.cssLength(style.get("letterSpacing"), "em", -10, 30, -8, 24, -0.5, 1.5);
        String paragraphSpacing = TiptapHtmlRenderer.paragraphSpacingCss(style.get("paragraphSpacing"));
        String color = text(style.get("color"));
        if (color != null && !HEX_COLOR.matcher(color).matches()) {
            color = null;
        }
        JsonNode indent = layout.get("firstLineIndent");
        Boolean firstLineIndent = indent != null && indent.isBoolean() ? indent.asBoolean() : null;

        return new DocumentPdfStyle(fontFamily, fontSize, lineHeight, letterSpacing, paragraphSpacing, color,
                firstLineIndent, pageSize(layout.get("page")),
                margin(layout.get("marginTop")), margin(layout.get("marginRight")),
                margin(layout.get("marginBottom")), margin(layout.get("marginLeft")));
    }

    /** 요청에 없는 용지·여백은 문서에 저장된 값으로 채운다. (우선순위: 요청 → 문서 → 서버 기본값) */
    public PdfOptions applyTo(PdfOptions request) {
        PdfOptions r = request == null ? PdfOptions.defaults() : request;
        return new PdfOptions(
                r.pageSize() != null ? r.pageSize() : pageSize,
                r.orientation(),
                r.marginTop() != null ? r.marginTop() : marginTop,
                r.marginRight() != null ? r.marginRight() : marginRight,
                r.marginBottom() != null ? r.marginBottom() : marginBottom,
                r.marginLeft() != null ? r.marginLeft() : marginLeft,
                r.includeTitle());
    }

    private static String text(JsonNode node) {
        if (node == null || !node.isTextual()) {
            return null;
        }
        String s = node.asText().trim();
        return s.isEmpty() ? null : s;
    }

    private static PdfOptions.PageSize pageSize(JsonNode node) {
        String s = text(node);
        if (s == null) {
            return null;
        }
        try {
            return PdfOptions.PageSize.valueOf(s.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static Double margin(JsonNode node) {
        if (node == null || !node.isNumber()) {
            return null;
        }
        double v = node.asDouble();
        return v >= 0 && v <= 60 ? v : null;
    }
}
