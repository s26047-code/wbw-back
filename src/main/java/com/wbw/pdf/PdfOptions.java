package com.wbw.pdf;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;

/**
 * PDF 내보내기 옵션. 모든 값은 선택이며 생략 시 기본값을 사용한다.
 * 기본값: A4 세로, 상하좌우 24mm(작성 화면 기본 여백과 동일), 제목 포함. 여백 단위는 mm.
 */
@Schema(description = "PDF 옵션. 모든 값 선택, 생략 시 A4 세로·상하좌우 24mm·제목 포함")
public record PdfOptions(
        @Schema(description = "용지 크기", example = "A4", defaultValue = "A4")
        PageSize pageSize,
        @Schema(description = "방향", example = "PORTRAIT", defaultValue = "PORTRAIT")
        Orientation orientation,
        @Schema(description = "위 여백(mm), 0~60", example = "24", defaultValue = "24")
        @DecimalMin(value = "0", message = "여백은 0mm 이상이어야 합니다.")
        @DecimalMax(value = "60", message = "여백은 60mm 이하여야 합니다.") Double marginTop,
        @Schema(description = "오른쪽 여백(mm), 0~60", example = "24", defaultValue = "24")
        @DecimalMin(value = "0", message = "여백은 0mm 이상이어야 합니다.")
        @DecimalMax(value = "60", message = "여백은 60mm 이하여야 합니다.") Double marginRight,
        @Schema(description = "아래 여백(mm), 0~60", example = "24", defaultValue = "24")
        @DecimalMin(value = "0", message = "여백은 0mm 이상이어야 합니다.")
        @DecimalMax(value = "60", message = "여백은 60mm 이하여야 합니다.") Double marginBottom,
        @Schema(description = "왼쪽 여백(mm), 0~60", example = "24", defaultValue = "24")
        @DecimalMin(value = "0", message = "여백은 0mm 이상이어야 합니다.")
        @DecimalMax(value = "60", message = "여백은 60mm 이하여야 합니다.") Double marginLeft,
        @Schema(description = "본문 위에 제목 표시", example = "true", defaultValue = "true")
        Boolean includeTitle
) {
    /** 작성 화면의 기본 여백과 같은 값 */
    public static final double DEFAULT_MARGIN_MM = 24;

    public enum PageSize {
        A4(210, 297), A5(148, 210), B5(176, 250), LETTER(215.9, 279.4);

        public final double widthMm;
        public final double heightMm;

        PageSize(double widthMm, double heightMm) {
            this.widthMm = widthMm;
            this.heightMm = heightMm;
        }
    }

    public enum Orientation { PORTRAIT, LANDSCAPE }

    public static PdfOptions defaults() {
        return new PdfOptions(null, null, null, null, null, null, null);
    }

    public PageSize pageSizeOrDefault() { return pageSize == null ? PageSize.A4 : pageSize; }
    public Orientation orientationOrDefault() { return orientation == null ? Orientation.PORTRAIT : orientation; }
    public double top() { return marginTop == null ? DEFAULT_MARGIN_MM : marginTop; }
    public double right() { return marginRight == null ? DEFAULT_MARGIN_MM : marginRight; }
    public double bottom() { return marginBottom == null ? DEFAULT_MARGIN_MM : marginBottom; }
    public double left() { return marginLeft == null ? DEFAULT_MARGIN_MM : marginLeft; }
    public boolean titleIncluded() { return includeTitle == null || includeTitle; }

    public double pageWidthMm() {
        PageSize s = pageSizeOrDefault();
        return orientationOrDefault() == Orientation.PORTRAIT ? s.widthMm : s.heightMm;
    }

    public double pageHeightMm() {
        PageSize s = pageSizeOrDefault();
        return orientationOrDefault() == Orientation.PORTRAIT ? s.heightMm : s.widthMm;
    }

    /** 본문 영역 너비(mm) = 용지 너비 − 좌우 여백 */
    public double contentWidthMm() {
        return pageWidthMm() - left() - right();
    }

    /** 여백이 페이지를 다 차지하지 않는지 검사 (본문 영역 최소 40mm) */
    public boolean hasUsableArea() {
        return contentWidthMm() >= 40 && pageHeightMm() - top() - bottom() >= 40;
    }
}
