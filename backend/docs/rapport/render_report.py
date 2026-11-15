"""Render the French backend report as PDF and editable Word.

Install requirements-report.txt, then run this script. Final rendering refuses
unresolved validation markers. --draft permits a temporary layout proof.
"""
from __future__ import annotations

import argparse
import html
from pathlib import Path
import re
import sys
import tempfile

HERE = Path(__file__).resolve().parent
BACKEND = HERE.parents[1]
try:
    import docx
except ImportError:
    sys.path.insert(0, str(Path(tempfile.gettempdir()) / "sfa-report-libs"))
    import docx

import pymupdf as fitz
from docx import Document
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Cm, Pt, RGBColor
from reportlab.graphics import renderPDF, renderSVG
from reportlab.graphics.shapes import Drawing, Line, Polygon, Rect, String
from reportlab.lib import colors
from reportlab.lib.enums import TA_CENTER
from reportlab.lib.pagesizes import A4
from reportlab.lib.styles import ParagraphStyle, getSampleStyleSheet
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.platypus import (
    HRFlowable, LongTable, PageBreak, Paragraph,
    SimpleDocTemplate, Spacer, TableStyle,
)

GREEN = colors.HexColor("#153F2C")
TEXT = colors.HexColor("#24332B")
MUTED = colors.HexColor("#5F6E66")
PALE = colors.HexColor("#F2F6F3")
RULE = colors.HexColor("#D5DFD8")
FONT = "ReportNotoSans"
TITLE = "Rapport de réalisation\nPartie backend"
DATE = "16 novembre 2026"


def register_fonts():
    path = BACKEND / "common-library/src/main/resources/fonts/NotoSans-Regular.ttf"
    pdfmetrics.registerFont(TTFont(FONT, str(path)))
    pdfmetrics.registerFontFamily(FONT, normal=FONT, bold=FONT, italic=FONT, boldItalic=FONT)


def plain(value: str) -> str:
    value = re.sub(r"\[([^]]+)\]\([^)]+\)", r"\1", value)
    return re.sub(r"[*`]", "", value).strip()


def inline(value: str) -> str:
    value = html.escape(value)
    value = re.sub(r"`([^`]+)`", r'<font color="#234B35">\1</font>', value)
    value = re.sub(r"\*\*(.+?)\*\*", r"<b>\1</b>", value)
    value = re.sub(r"(?<!\*)\*([^*]+)\*(?!\*)", r"<i>\1</i>", value)
    value = re.sub(r"\[([^]]+)\]\((https?://[^)]+)\)", r'<link href="\2" color="#205D3D">\1</link>', value)
    value = re.sub(r"\[([^]]+)\]\([^)]+\)", r"\1", value)
    return value.replace("  ", " ")


def split_cells(line: str) -> list[str]:
    line = line.strip()
    if line.startswith("|"):
        line = line[1:]
    if line.endswith("|"):
        line = line[:-1]
    cells, current, code, escaped = [], [], False, False
    for char in line:
        if escaped:
            current.append(char)
            escaped = False
        elif char == "\\":
            escaped = True
        elif char == "`":
            code = not code
            current.append(char)
        elif char == "|" and not code:
            cells.append("".join(current).strip())
            current = []
        else:
            current.append(char)
    cells.append("".join(current).strip())
    return cells


def blocks(text: str):
    lines, index = text.splitlines(), 0
    while index < len(lines):
        line = lines[index].strip()
        if not line:
            index += 1
            continue
        if line.startswith("```"):
            language = line[3:].strip()
            content = []
            index += 1
            while index < len(lines) and not lines[index].strip().startswith("```"):
                content.append(lines[index])
                index += 1
            yield "diagram" if language == "mermaid" else "code", "\n".join(content)
            index += 1
            continue
        heading = re.match(r"^(#{1,6})\s+(.+)$", line)
        if heading:
            yield "heading", (len(heading.group(1)), heading.group(2))
            index += 1
            continue
        if line.startswith("|"):
            rows = []
            while index < len(lines) and lines[index].strip().startswith("|"):
                row = split_cells(lines[index])
                if not all(re.match(r"^:?-{2,}:?$", cell.replace(" ", "")) for cell in row):
                    rows.append(row)
                index += 1
            yield "table", rows
            continue
        if re.match(r"^(?:[-*+]\s+|\d+[.)]\s+)", line):
            bullet = re.sub(r"^(?:[-*+]\s+|\d+[.)]\s+)", "", line)
            index += 1
            while index < len(lines) and lines[index].startswith("  ") and lines[index].strip():
                bullet += " " + lines[index].strip()
                index += 1
            yield "bullet", bullet
            continue
        if re.match(r"^[-*_]{3,}$", line):
            yield "rule", None
            index += 1
            continue
        paragraph = [line]
        index += 1
        while index < len(lines) and lines[index].strip() and not re.match(r"^(#{1,6}\s|\||```|[-*+]\s|\d+[.)]\s)", lines[index].strip()):
            paragraph.append(lines[index].strip())
            index += 1
        yield "paragraph", " ".join(paragraph)


def architecture() -> Drawing:
    drawing = Drawing(480, 300)
    def box(x, y, width, height, labels, dark=False):
        drawing.add(Rect(x, y, width, height, fillColor=GREEN if dark else PALE, strokeColor=GREEN if dark else RULE, strokeWidth=0.8))
        for number, label in enumerate(labels):
            drawing.add(String(x + width / 2, y + height / 2 + (len(labels) - 1) * 6 - number * 12 - 3,
                               label, fontName=FONT, fontSize=9.2, textAnchor="middle", fillColor=colors.white if dark else TEXT))
    def arrow(x1, y1, x2, y2, dashed=False):
        drawing.add(Line(x1, y1, x2, y2, strokeColor=MUTED, strokeWidth=1, strokeDashArray=[4, 3] if dashed else None))
        if abs(x1 - x2) < 0.1:
            drawing.add(Polygon([x2 - 3, y2 + 5, x2 + 3, y2 + 5, x2, y2], fillColor=MUTED, strokeColor=MUTED))
        else:
            sign = 1 if x2 > x1 else -1
            drawing.add(Polygon([x2 - 5 * sign, y2 - 3, x2 - 5 * sign, y2 + 3, x2, y2], fillColor=MUTED, strokeColor=MUTED))
    box(90, 263, 300, 31, ["Clients Angular / Ionic", "Raccordement HTTP restant"])
    arrow(240, 263, 240, 239, True)
    box(140, 206, 200, 33, ["API Gateway", "JWT, routage, CORS, quotas"], True)
    box(366, 207, 108, 32, ["Keycloak", "OIDC / PKCE / TOTP"])
    arrow(366, 223, 340, 223)
    arrow(240, 206, 240, 188)
    drawing.add(Rect(0, 72, 480, 116, fillColor=None, strokeColor=RULE, strokeWidth=0.8))
    drawing.add(String(10, 175, "SEPT SERVICES MÉTIER", fontName=FONT, fontSize=8, fillColor=MUTED))
    entries = [
        (7, 122, "Academy", "joueurs inclus"), (127, 122, "Training / Match", "activité sportive"),
        (247, 122, "Medical", "dossiers et charge"), (367, 122, "Payment", "cotisations et reçus"),
        (67, 79, "Notification", "messages et canaux"), (187, 79, "Video", "ingestion et jobs"),
        (307, 79, "Analytics", "indicateurs et rapports"),
    ]
    for x, y, name, description in entries:
        box(x, y, 106, 36, [name, description])
    arrow(240, 72, 240, 54)
    box(7, 8, 147, 46, ["PostgreSQL", "une base par service"])
    box(167, 8, 147, 46, ["RabbitMQ / Redis", "outbox, files et cache"])
    box(327, 8, 147, 46, ["MinIO / ClamAV", "stockage privé et contrôle"])
    return drawing


def write_figure(output: Path):
    drawing = architecture()
    vector = output / "architecture_backend.pdf"
    renderPDF.drawToFile(drawing, str(vector))
    renderSVG.drawToFile(drawing, str(output / "architecture_backend.svg"))
    with fitz.open(vector) as pdf:
        pdf[0].get_pixmap(matrix=fitz.Matrix(2.5, 2.5), alpha=False).save(output / "architecture_backend.png")
    return drawing


def styles():
    result = getSampleStyleSheet()
    result.add(ParagraphStyle(name="BodyReport", fontName=FONT, fontSize=10.2, leading=14.4, textColor=TEXT, spaceAfter=8.5, allowWidows=0, allowOrphans=0))
    result.add(ParagraphStyle(name="ReportH1", parent=result["BodyReport"], fontSize=16, leading=20, textColor=GREEN, spaceBefore=17, spaceAfter=10, keepWithNext=True))
    result.add(ParagraphStyle(name="ReportH2", parent=result["BodyReport"], fontSize=12.1, leading=16, textColor=GREEN, spaceBefore=12, spaceAfter=6, keepWithNext=True))
    result.add(ParagraphStyle(name="ReportH3", parent=result["BodyReport"], fontSize=10.5, leading=14, textColor=GREEN, spaceBefore=9, spaceAfter=5, keepWithNext=True))
    result.add(ParagraphStyle(name="BulletReport", parent=result["BodyReport"], leftIndent=13, firstLineIndent=-10, spaceAfter=5))
    result.add(ParagraphStyle(name="TableReport", parent=result["BodyReport"], fontSize=8.5, leading=11.6, spaceAfter=0, wordWrap="CJK"))
    result.add(ParagraphStyle(name="TableHeadReport", parent=result["TableReport"], textColor=colors.white, fontSize=8.8))
    result.add(ParagraphStyle(name="CaptionReport", parent=result["BodyReport"], fontSize=8.5, leading=12, textColor=MUTED, alignment=TA_CENTER, spaceAfter=12))
    result.add(ParagraphStyle(name="CodeReport", parent=result["BodyReport"], fontSize=8.2, leading=11, backColor=PALE, borderPadding=8, wordWrap="CJK"))
    result.add(ParagraphStyle(name="CoverTitle", parent=result["BodyReport"], fontSize=30, leading=38, textColor=GREEN, spaceAfter=20))
    result.add(ParagraphStyle(name="CoverSubtitle", parent=result["BodyReport"], fontSize=16, leading=23, textColor=MUTED, spaceAfter=20))
    return result


class ReportDocument(SimpleDocTemplate):
    def afterFlowable(self, flowable):
        if isinstance(flowable, Paragraph) and flowable.style.name in ["ReportH1", "ReportH2"]:
            title = flowable.getPlainText()
            level = 0 if flowable.style.name == "ReportH1" else 1
            self._outline_number = getattr(self, "_outline_number", 0) + 1
            key = "section-" + str(self._outline_number)
            self.canv.bookmarkPage(key)
            self.canv.addOutlineEntry(title, key, level, False)


def page_footer(canvas, document):
    canvas.saveState()
    if document.page > 1:
        canvas.setStrokeColor(RULE)
        canvas.line(48, A4[1] - 36, A4[0] - 48, A4[1] - 36)
        canvas.setFont(FONT, 8)
        canvas.setFillColor(MUTED)
        canvas.drawString(48, A4[1] - 27, "SMART FOOTBALL ACADEMY · PARTIE BACKEND")
    canvas.setStrokeColor(RULE)
    canvas.line(48, 37, A4[0] - 48, 37)
    canvas.setFillColor(MUTED)
    canvas.setFont(FONT, 8)
    canvas.drawString(48, 24, DATE)
    canvas.drawRightString(A4[0] - 48, 24, str(document.page))
    canvas.restoreState()


def table_widths(count, available):
    weights = {2: [0.31, 0.69], 3: [0.23, 0.44, 0.33], 4: [0.19, 0.29, 0.30, 0.22], 5: [0.22, 0.19, 0.20, 0.19, 0.20]}.get(count, [1 / count] * count)
    return [available * weight for weight in weights]


def render_pdf(items, output, figure):
    s = styles()
    width = A4[0] - 96
    story = [Spacer(1, 87), Paragraph("SMART FOOTBALL ACADEMY", s["CoverSubtitle"]),
             Paragraph(TITLE.replace("\n", "<br/>"), s["CoverTitle"]),
             HRFlowable(width="100%", thickness=2, color=GREEN), Spacer(1, 23),
             Paragraph("Architecture, réalisation, sécurité et validation", s["CoverSubtitle"]),
             Paragraph("Projet collaboratif DevOps &amp; IA<br/>Équipe projet — volet backend", s["BodyReport"]),
             Spacer(1, 42), Paragraph(DATE, s["BodyReport"]),
             Paragraph("État de réalisation documenté à partir du dépôt et des vérifications exécutées.", s["CaptionReport"]), PageBreak()]
    main_headings = [plain(value[1]) for kind, value in items if kind == "heading" and value[0] == 2]
    if main_headings:
        story.append(Paragraph("Sommaire", s["ReportH1"]))
        story.extend(Paragraph(title, s["BodyReport"]) for title in main_headings)
        story.append(PageBreak())
    first_title = True
    diagrams = 0
    for kind, value in items:
        if kind == "heading":
            level, text = value
            if level == 1 and first_title:
                first_title = False
                continue
            first_title = False
            style = "ReportH1" if level <= 2 else "ReportH2" if level == 3 else "ReportH3"
            story.append(Paragraph(inline(text), s[style]))
        elif kind == "paragraph":
            story.append(Paragraph(inline(value), s["BodyReport"]))
        elif kind == "bullet":
            story.append(Paragraph("• " + inline(value), s["BulletReport"]))
        elif kind == "table" and value:
            count = max(map(len, value))
            values = [row + [""] * (count - len(row)) for row in value]
            rows = [[Paragraph(inline(cell), s["TableHeadReport"] if index == 0 else s["TableReport"]) for cell in row] for index, row in enumerate(values)]
            table = LongTable(rows, colWidths=table_widths(count, width), repeatRows=1, splitByRow=1, splitInRow=1, hAlign="LEFT")
            table.setStyle(TableStyle([("BACKGROUND", (0, 0), (-1, 0), GREEN), ("VALIGN", (0, 0), (-1, -1), "TOP"),
                ("LEFTPADDING", (0, 0), (-1, -1), 7), ("RIGHTPADDING", (0, 0), (-1, -1), 7), ("TOPPADDING", (0, 0), (-1, -1), 6),
                ("BOTTOMPADDING", (0, 0), (-1, -1), 6), ("LINEBELOW", (0, 0), (-1, 0), 0.5, GREEN),
                ("ROWBACKGROUNDS", (0, 1), (-1, -1), [colors.white, PALE]), ("LINEBELOW", (0, 1), (-1, -1), 0.35, RULE)]))
            story.extend([Spacer(1, 3), table, Spacer(1, 12)])
        elif kind == "diagram":
            diagrams += 1
            story.extend([Spacer(1, 8), figure, Paragraph(f"Figure {diagrams} — Architecture logique ; raccordement des clients restant à réaliser.", s["CaptionReport"])])
        elif kind == "code":
            # Paragraph wrapping preserves readable commands on A4 instead of clipping long paths.
            story.append(Paragraph("<br/>".join(html.escape(line).replace(" ", "&#160;") for line in value.splitlines()), s["CodeReport"]))
            story.append(Spacer(1, 8))
        elif kind == "rule":
            story.extend([Spacer(1, 5), HRFlowable(width="100%", thickness=0.5, color=RULE), Spacer(1, 7)])
    report = ReportDocument(str(output / "Rapport_Backend.pdf"), pagesize=A4, leftMargin=48, rightMargin=48, topMargin=53, bottomMargin=51,
                            title="Smart Football Academy — Rapport de réalisation backend", author="Équipe projet — volet backend")
    report.build(story, onFirstPage=page_footer, onLaterPages=page_footer)


def shade(cell, color):
    properties = cell._tc.get_or_add_tcPr()
    background = OxmlElement("w:shd")
    background.set(qn("w:fill"), color)
    properties.append(background)


def word_runs(paragraph, text):
    for segment in re.split(r"(\*\*.+?\*\*|`[^`]+`)", text):
        if not segment:
            continue
        if segment.startswith("**") and segment.endswith("**"):
            paragraph.add_run(segment[2:-2]).bold = True
        elif segment.startswith("`") and segment.endswith("`"):
            paragraph.add_run(segment[1:-1]).font.name = "Consolas"
        else:
            paragraph.add_run(plain(segment))


def render_word(items, output):
    document = Document()
    section = document.sections[0]
    section.page_width, section.page_height = Cm(21), Cm(29.7)
    section.top_margin, section.bottom_margin = Cm(2), Cm(1.8)
    section.left_margin = section.right_margin = Cm(1.8)
    normal = document.styles["Normal"]
    normal.font.name, normal.font.size = "Calibri", Pt(10.5)
    normal.paragraph_format.space_after = Pt(7)
    normal.paragraph_format.line_spacing = 1.15
    for name, size in [("Title", 29), ("Heading 1", 17), ("Heading 2", 13), ("Heading 3", 11)]:
        style = document.styles[name]
        style.font.name, style.font.size = "Calibri", Pt(size)
        style.font.color.rgb = RGBColor.from_string("153F2C")
        style.paragraph_format.keep_with_next = True
    section.header.paragraphs[0].text = "SMART FOOTBALL ACADEMY · PARTIE BACKEND"
    section.header.paragraphs[0].runs[0].font.size = Pt(8)
    footer = section.footer.paragraphs[0]
    footer.alignment = WD_ALIGN_PARAGRAPH.RIGHT
    footer.add_run(DATE + "  ·  Page ").font.size = Pt(8)
    field = OxmlElement("w:fldSimple")
    field.set(qn("w:instr"), "PAGE")
    footer._p.append(field)
    document.add_paragraph("SMART FOOTBALL ACADEMY", "Subtitle")
    document.add_paragraph(TITLE, "Title")
    document.add_paragraph("Architecture, réalisation, sécurité et validation", "Subtitle")
    document.add_paragraph("Projet collaboratif DevOps & IA\nÉquipe projet — volet backend")
    document.add_paragraph(DATE)
    document.add_paragraph("État de réalisation documenté à partir du dépôt et des vérifications exécutées.")
    document.add_page_break()
    headings = [plain(value[1]) for kind, value in items if kind == "heading" and value[0] == 2]
    if headings:
        document.add_heading("Sommaire", 1)
        for title in headings:
            document.add_paragraph(title)
        document.add_page_break()
    first_title, diagram_count = True, 0
    for kind, value in items:
        if kind == "heading":
            level, text = value
            if first_title and level == 1:
                first_title = False
                continue
            first_title = False
            document.add_heading(plain(text), max(1, min(3, level - 1)))
        elif kind == "paragraph":
            word_runs(document.add_paragraph(), value)
        elif kind == "bullet":
            word_runs(document.add_paragraph(style="List Bullet"), value)
        elif kind == "table" and value:
            count = max(map(len, value))
            table = document.add_table(rows=1, cols=count)
            table.style = "Table Grid"
            header = table.rows[0]
            repeat = OxmlElement("w:tblHeader")
            header._tr.get_or_add_trPr().append(repeat)
            for index, text in enumerate(value[0]):
                cell = header.cells[index]
                shade(cell, "153F2C")
                word_runs(cell.paragraphs[0], text)
                for run in cell.paragraphs[0].runs:
                    run.bold = True
                    run.font.color.rgb = RGBColor(255, 255, 255)
            for number, row in enumerate(value[1:]):
                cells = table.add_row().cells
                for index, cell in enumerate(cells):
                    word_runs(cell.paragraphs[0], row[index] if index < len(row) else "")
                    if number % 2:
                        shade(cell, "F2F6F3")
                    for paragraph in cell.paragraphs:
                        paragraph.paragraph_format.space_after = Pt(3)
                        for run in paragraph.runs:
                            run.font.size = Pt(9)
            document.add_paragraph()
        elif kind == "diagram":
            diagram_count += 1
            paragraph = document.add_paragraph()
            paragraph.alignment = WD_ALIGN_PARAGRAPH.CENTER
            paragraph.add_run().add_picture(str(output / "architecture_backend.png"), width=Cm(16.3))
            caption = document.add_paragraph(f"Figure {diagram_count} — Architecture logique ; raccordement des clients restant à réaliser.", "Caption")
            caption.alignment = WD_ALIGN_PARAGRAPH.CENTER
        elif kind == "code":
            paragraph = document.add_paragraph()
            run = paragraph.add_run(value)
            run.font.name, run.font.size = "Consolas", Pt(8.5)
        elif kind == "rule":
            document.add_paragraph()
    document.core_properties.title = "Smart Football Academy — Rapport de réalisation backend"
    document.core_properties.subject = "Architecture, réalisation et validation du backend"
    document.core_properties.author = "Équipe projet — volet backend"
    document.core_properties.keywords = "backend, Spring Boot, PostgreSQL, Keycloak, validation"
    document.save(output / "Rapport_Backend.docx")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source", type=Path, default=HERE / "Rapport_Backend.md")
    parser.add_argument("--output-dir", type=Path, default=HERE)
    parser.add_argument("--draft", action="store_true")
    args = parser.parse_args()
    text = args.source.read_text(encoding="utf-8")
    markers = re.findall(r"\[\[VALIDATION_[A-Z_]+\]\]", text)
    if markers and not args.draft:
        parser.error("Replace validation markers before final rendering: " + ", ".join(markers))
    if args.draft:
        text = re.sub(r"\[\[VALIDATION_[A-Z_]+\]\]", "Validation finale en cours — données à compléter.", text)
    args.output_dir.mkdir(parents=True, exist_ok=True)
    register_fonts()
    figure = write_figure(args.output_dir)
    content = list(blocks(text))
    render_pdf(content, args.output_dir, figure)
    render_word(content, args.output_dir)
    with fitz.open(args.output_dir / "Rapport_Backend.pdf") as pdf:
        print(f"PDF: {len(pdf)} pages")
        extracted = "\n".join(page.get_text() for page in pdf)
        if "[[VALIDATION_" in extracted:
            raise RuntimeError("Unresolved validation marker in rendered PDF.")
        if any(not page.get_text().strip() for page in pdf):
            raise RuntimeError("Unexpected blank page in rendered PDF.")
    print("Generated Rapport_Backend.pdf and Rapport_Backend.docx.")


if __name__ == "__main__":
    main()
