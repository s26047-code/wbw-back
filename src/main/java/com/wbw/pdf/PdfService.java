package com.wbw.pdf;

import com.openhtmltopdf.outputdevice.helper.BaseRendererBuilder;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import com.fasterxml.jackson.databind.JsonNode;
import com.wbw.common.ApiException;
import com.wbw.common.ErrorCode;
import com.wbw.document.Document;
import com.wbw.document.DocumentService;
import com.wbw.settings.SettingsService;
import com.wbw.settings.UserSettings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

@Service
public class PdfService {

    private static final Logger log = LoggerFactory.getLogger(PdfService.class);

    private final DocumentService documentService;
    private final SettingsService settingsService;
    private final FontCatalog fontCatalog;

    public PdfService(DocumentService documentService, SettingsService settingsService, FontCatalog fontCatalog) {
        this.documentService = documentService;
        this.settingsService = settingsService;
        this.fontCatalog = fontCatalog;
    }

    public record PdfFile(String title, byte[] bytes) {
    }

    @Transactional
    public PdfFile export(Long userId, Long documentId, PdfOptions options) {
        Document doc = documentService.getOwned(userId, documentId);
        String html = buildHtml(doc, settingsService.get(userId), options);
        return new PdfFile(doc.getTitle(), render(html));
    }

    /** PDF를 만들 때 쓰는 XHTML을 그대로 돌려준다. (화면과 PDF 레이아웃 비교용) */
    @Transactional
    public String previewHtml(Long userId, Long documentId, PdfOptions options) {
        Document doc = documentService.getOwned(userId, documentId);
        return buildHtml(doc, settingsService.get(userId), options);
    }

    /**
     * PDF용 XHTML을 만든다.
     * 값의 우선순위: 문서에 저장된 설정(attrs.wbw) → 사용자 설정(/api/settings) → 서버 기본값.
     * 용지·여백은 요청 값 → 문서 설정 → 서버 기본값(A4, 24mm).
     */
    String buildHtml(Document doc, UserSettings settings, PdfOptions request) {
        JsonNode content = documentService.contentOf(doc);
        DocumentPdfStyle docStyle = DocumentPdfStyle.from(content);
        PdfOptions opts = docStyle.applyTo(request);
        if (!opts.hasUsableArea()) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "여백이 너무 커서 본문을 배치할 수 없습니다.");
        }

        TiptapHtmlRenderer renderer = new TiptapHtmlRenderer(this::cssFontFamily);
        String body = renderer.renderBody(content);
        String baseFont = Optional.ofNullable(docStyle.fontFamily()).map(this::cssFontFamily)
                .or(() -> Optional.ofNullable(cssFontFamily(settings.getFontFamily())))
                .orElse(cssFontFamily(UserSettings.DEFAULT_FONT));
        String fontSize = docStyle.fontSize() != null ? docStyle.fontSize() : settings.getFontSize() + "px";
        String lineHeight = docStyle.lineHeight() != null ? docStyle.lineHeight() : TiptapHtmlRenderer.fmt(settings.getLineHeight());
        String letterSpacing = docStyle.letterSpacing() != null ? docStyle.letterSpacing()
                : TiptapHtmlRenderer.fmt(settings.getLetterSpacing()) + "em";
        String paragraphSpacing = docStyle.paragraphSpacing() != null ? docStyle.paragraphSpacing()
                : TiptapHtmlRenderer.fmt(settings.getParagraphSpacing()) + "em";
        String color = docStyle.color() != null ? docStyle.color() : "#1F1B16";

        StringBuilder html = new StringBuilder(body.length() + 2048);
        html.append("<!DOCTYPE html><html lang=\"ko\"><head><meta charset=\"UTF-8\"/><title>")
                .append(TiptapHtmlRenderer.escapeText(doc.getTitle().isEmpty() ? "제목 없음" : doc.getTitle()))
                .append("</title><style>")
                .append("@page{size:").append(TiptapHtmlRenderer.fmt(opts.pageWidthMm())).append("mm ")
                .append(TiptapHtmlRenderer.fmt(opts.pageHeightMm())).append("mm;margin:")
                .append(TiptapHtmlRenderer.fmt(opts.top())).append("mm ")
                .append(TiptapHtmlRenderer.fmt(opts.right())).append("mm ")
                .append(TiptapHtmlRenderer.fmt(opts.bottom())).append("mm ")
                .append(TiptapHtmlRenderer.fmt(opts.left())).append("mm;}")
                .append("body{margin:0;color:").append(color).append(";font-family:").append(baseFont).append(';')
                .append("font-size:").append(fontSize).append(';')
                .append("line-height:").append(lineHeight).append(';')
                .append("letter-spacing:").append(letterSpacing).append(';')
                // 한글도 띄어쓰기 단위로만 줄바꿈 (작성 화면의 word-break: keep-all 과 동일), 너무 긴 단어만 강제로 끊음
                .append("word-break:keep-all;overflow-wrap:break-word;word-wrap:break-word;")
                // 양쪽 정렬 시 브라우저처럼 띄어쓰기에만 공간을 나눈다 (OpenHTMLtoPDF 기본값은 글자 사이에도 나눔)
                .append("-fs-max-justification-inter-char:0;-fs-max-justification-inter-word:20em;}")
                .append("p,h1,h2,h3{margin:0 0 ").append(paragraphSpacing).append(" 0;}")
                .append(Boolean.TRUE.equals(docStyle.firstLineIndent()) ? "p{text-indent:1em;}li p,blockquote p{text-indent:0;}" : "")
                .append("h1.doc-title{font-size:1.6em;line-height:1.4;margin-bottom:1.2em;}")
                .append("h1{font-size:1.5em;}h2{font-size:1.3em;}h3{font-size:1.15em;}")
                .append("blockquote{margin:0 0 1em 0;padding-left:1em;border-left:2px solid #CFC6B8;color:#4A443C;}")
                .append("pre{white-space:pre-wrap;font-size:0.9em;background:#F4F1EA;padding:0.6em;}")
                .append("hr{border:none;border-top:1px solid #CFC6B8;margin:1.2em 0;}")
                .append("ul,ol{margin:0 0 1em 0;padding-left:1.5em;}")
                .append("div.page-break{page-break-after:always;height:0;margin:0;padding:0;}")
                .append("</style></head><body>");
        if (opts.titleIncluded() && !doc.getTitle().isEmpty()) {
            html.append("<h1 class=\"doc-title\">").append(TiptapHtmlRenderer.escapeText(doc.getTitle())).append("</h1>");
        }
        html.append(body).append("</body></html>");
        return html.toString();
    }

    byte[] render(String html) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PdfRendererBuilder builder = new PdfRendererBuilder();
            builder.useFastMode();
            for (FontCatalog.FontFace face : fontCatalog.all()) {
                fontCatalog.regularPath(face).ifPresent(p -> registerFont(builder, p, face.family(), 400));
                fontCatalog.boldPath(face).ifPresent(p -> registerFont(builder, p, face.family(), 700));
            }
            builder.withHtmlContent(html, null);
            builder.toStream(out);
            builder.run();
            return out.toByteArray();
        } catch (Exception e) {
            log.error("PDF 생성 실패", e);
            throw new ApiException(ErrorCode.PDF_GENERATION_FAILED);
        }
    }

    private static void registerFont(PdfRendererBuilder builder, Path file, String family, int weight) {
        builder.useFont(file.toFile(), family, weight, BaseRendererBuilder.FontStyle.NORMAL, true);
    }

    /**
     * 글꼴 이름을 PDF용 CSS font-family 값으로 바꾼다.
     * 서버에 실제로 있는 글꼴 이름만 우선순위대로 나열한다. (예: Georgia → 'Gelasio','Nanum Myeongjo',...)
     * 앞 글꼴에 없는 글자는 다음 글꼴로 그려지므로 한글이 빠지지 않는다.
     * 쓸 수 있는 글꼴이 하나도 없을 때만 generic(serif/sans-serif)을 쓴다.
     */
    String cssFontFamily(String family) {
        Optional<FontCatalog.FontFace> selected = fontCatalog.find(family);
        if (selected.isEmpty()) {
            return null;
        }
        List<String> chain = fontCatalog.pdfChain(selected.get());
        if (chain.isEmpty()) {
            return selected.get().generic();
        }
        StringBuilder css = new StringBuilder();
        for (int i = 0; i < chain.size(); i++) {
            if (i > 0) {
                css.append(',');
            }
            css.append('\'').append(chain.get(i)).append('\'');
        }
        return css.toString();
    }
}
