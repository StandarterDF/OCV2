package pro.opencode.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pro.opencode.mobile.data.CsvTables
import pro.opencode.mobile.data.DocBlock
import pro.opencode.mobile.data.DocHtml
import pro.opencode.mobile.data.DocxParser
import pro.opencode.mobile.data.ExcelFmt
import pro.opencode.mobile.data.ExplorerFiles
import pro.opencode.mobile.data.ExplorerKind
import pro.opencode.mobile.data.OdsParser
import pro.opencode.mobile.data.OdtParser
import pro.opencode.mobile.data.PptxParser
import pro.opencode.mobile.data.RtfParser
import pro.opencode.mobile.data.SheetHtml
import pro.opencode.mobile.data.XlsxParser
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DocumentsTest {
    private fun zipOf(vararg entries: Pair<String, String>): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zos ->
            for ((name, content) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
        return bos.toByteArray()
    }

    private fun zipOfBytes(entries: List<Pair<String, ByteArray>>): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zos ->
            for ((name, content) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content)
                zos.closeEntry()
            }
        }
        return bos.toByteArray()
    }

    @Test
    fun explorerKindsCoverOfficeFormats() {
        assertEquals(ExplorerKind.PDF, ExplorerFiles.kindOf("docs/report.pdf"))
        assertEquals(ExplorerKind.DOCX, ExplorerFiles.kindOf("docs/plan.docx"))
        assertEquals(ExplorerKind.ODT, ExplorerFiles.kindOf("docs/plan.odt"))
        assertEquals(ExplorerKind.RTF, ExplorerFiles.kindOf("docs/plan.rtf"))
        assertEquals(ExplorerKind.XLSX, ExplorerFiles.kindOf("data/table.xlsx"))
        assertEquals(ExplorerKind.ODS, ExplorerFiles.kindOf("data/table.ods"))
        assertEquals(ExplorerKind.PPTX, ExplorerFiles.kindOf("slides/deck.pptx"))
        assertEquals(ExplorerKind.CSV, ExplorerFiles.kindOf("data/rows.csv"))
        assertEquals("application/pdf", ExplorerFiles.mimeForPath("a.pdf"))
        assertEquals(
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            ExplorerFiles.mimeForPath("a.docx"),
        )
        assertFalse(ExplorerFiles.isTextual(ExplorerKind.CSV))
    }

    @Test
    fun csvParsesQuotesDelimitersAndEncodings() {
        val semicolon = "name;note\n\"Smith; John\";\"line1\nline2\"\n\"He said \"\"hi\"\"\";x"
        assertEquals(';', CsvTables.detectDelimiter(semicolon))
        val (rows, truncated) = CsvTables.parseRows(semicolon, ';')
        assertFalse(truncated)
        assertEquals(3, rows.size)
        assertEquals("Smith; John", rows[1][0])
        assertEquals("line1\nline2", rows[1][1])
        assertEquals("He said \"hi\"", rows[2][0])
        val bomUtf8 = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "a,b\n1,2".toByteArray()
        assertEquals("a,b\n1,2", CsvTables.decode(bomUtf8))
        val cp1251 = byteArrayOf('t'.code.toByte(), ';'.code.toByte()) + byteArrayOf(0xCF.toByte(), 0xF0.toByte(), 0xE8.toByte(), 0xE2.toByte(), 0xE5.toByte(), 0xF2.toByte())
        assertEquals("t;Привет", CsvTables.decode(cp1251))
        val wb = CsvTables.toWorkbook("a,b\n1,2".toByteArray(), "test.csv")
        assertEquals(1, wb.sheets.size)
        assertEquals("a", wb.sheets[0].rows[0].cells[0].text)
        assertEquals(1, wb.sheets[0].frozenRows)
        assertTrue(SheetHtml.workbook(wb, dark = true).contains("test.csv"))
    }

    @Test
    fun rtfParsesFormattingListsAndTables() {
        val rtf = """{\rtf1\ansi\ansicpg1251\deff0{\fonttbl{\f0 Arial;}}{\colortbl;\red255\green0\blue0;}\pard \b Bold\b0  and {\cf1 red}\par \pard\li360 \'cf\'f0\'e8\'e2\'e5\'f2\par\pard \trowd\intbl\cellx1000\cellx2000 A1\cell B1\cell\row \pard end}"""
        val doc = RtfParser.parse(rtf.toByteArray(Charsets.ISO_8859_1))
        val paragraphs = doc.blocks.filterIsInstance<DocBlock.Paragraph>()
        assertTrue(paragraphs.isNotEmpty())
        val first = paragraphs.first()
        assertTrue(first.runs.any { it.style.bold && it.text.contains("Bold") })
        assertTrue(paragraphs.any { p -> p.runs.any { it.text.contains("Привет") } })
        val table = doc.blocks.filterIsInstance<DocBlock.Table>().firstOrNull()
        assertNotNull(table)
        assertEquals(2, table!!.rows.first().cells.size)
        assertEquals("A1", (table.rows.first().cells[0].blocks.first() as DocBlock.Paragraph).runs.joinToString("") { it.text })
        assertTrue(paragraphs.any { p -> p.runs.any { it.text.contains("red") && it.style.color == "#ff0000" } })
    }

    @Test
    fun docxParsesStylesListsTablesAndLinks() {
        val document = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
 <w:body>
  <w:p><w:pPr><w:pStyle w:val="Heading1"/></w:pPr><w:r><w:t>Заголовок</w:t></w:r></w:p>
  <w:p><w:pPr><w:numPr><w:ilvl w:val="0"/><w:numId w:val="1"/></w:numPr></w:pPr><w:r><w:rPr><w:b/></w:rPr><w:t>Пункт</w:t></w:r></w:p>
  <w:tbl>
   <w:tblGrid><w:gridCol w:w="3000"/><w:gridCol w:w="3000"/></w:tblGrid>
   <w:tr><w:tc><w:tcPr><w:gridSpan w:val="2"/></w:tcPr><w:p><w:r><w:t>Объединено</w:t></w:r></w:p></w:tc></w:tr>
   <w:tr><w:tc><w:p><w:r><w:t>A</w:t></w:r></w:p></w:tc><w:tc><w:p><w:r><w:t>B</w:t></w:r></w:p></w:tc></w:tr>
  </w:tbl>
  <w:p><w:hyperlink r:id="rId9"><w:r><w:t>Ссылка</w:t></w:r></w:hyperlink></w:p>
  <w:sectPr><w:pgSz w:w="11906" w:h="16838"/></w:sectPr>
 </w:body>
</w:document>"""
        val styles = """<?xml version="1.0" encoding="UTF-8"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
 <w:style w:type="paragraph" w:styleId="Heading1"><w:name w:val="heading 1"/><w:basedOn w:val="Normal"/><w:pPr><w:outlineLvl w:val="0"/></w:pPr><w:rPr><w:b/><w:sz w:val="32"/></w:rPr></w:style>
 <w:style w:type="paragraph" w:styleId="Normal"><w:name w:val="Normal"/></w:style>
</w:styles>"""
        val numbering = """<?xml version="1.0" encoding="UTF-8"?>
<w:numbering xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
 <w:abstractNum w:abstractNumId="0"><w:lvl w:ilvl="0"><w:start w:val="1"/><w:numFmt w:val="decimal"/><w:lvlText w:val="%1."/></w:lvl></w:abstractNum>
 <w:num w:numId="1"><w:abstractNumId w:val="0"/></w:num>
</w:numbering>"""
        val rels = """<?xml version="1.0" encoding="UTF-8"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
 <Relationship Id="rId9" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/hyperlink" Target="https://example.com" TargetMode="External"/>
</Relationships>"""
        val bytes = zipOf(
            "word/document.xml" to document,
            "word/styles.xml" to styles,
            "word/numbering.xml" to numbering,
            "word/_rels/document.xml.rels" to rels,
        )
        val doc = DocxParser.parse(bytes)
        val heading = doc.blocks.filterIsInstance<DocBlock.Heading>().first()
        assertEquals(1, heading.level)
        assertEquals("Заголовок", heading.runs.joinToString("") { it.text })
        val para = doc.blocks.filterIsInstance<DocBlock.Paragraph>()
        assertTrue(para.any { it.marker == "1." && it.runs.first().style.bold })
        assertTrue(para.any { p -> p.runs.any { it.style.link == "https://example.com" } })
        val table = doc.blocks.filterIsInstance<DocBlock.Table>().first()
        assertEquals(2, table.rows.first().cells.first().colSpan)
        assertEquals(3000f / 15f, table.columnWidths.first())
        assertNotNull(doc.pageWidthPx)
        val html = DocHtml.document(doc, dark = true)
        assertTrue(html.contains("Заголовок"))
        assertTrue(html.contains("colspan=\"2\""))
        assertTrue(html.contains("https://example.com"))
    }

    @Test
    fun xlsxParsesSharedStringsStylesMergesDatesAndFormats() {
        val workbook = """<?xml version="1.0" encoding="UTF-8"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
 <sheets><sheet name="Данные" sheetId="1" r:id="rId1"/></sheets>
</workbook>"""
        val wbRels = """<?xml version="1.0" encoding="UTF-8"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
 <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
</Relationships>"""
        val shared = """<?xml version="1.0" encoding="UTF-8"?>
<sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="1" uniqueCount="1"><si><t>Имя</t></si></sst>"""
        val styles = """<?xml version="1.0" encoding="UTF-8"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
 <fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><color rgb="FFFF0000"/><sz val="12"/></font></fonts>
 <fills count="3"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill><fill><patternFill patternType="solid"><fgColor rgb="FFFFFF00"/></patternFill></fill></fills>
 <borders count="1"><border><left/><right/><top/><bottom/></border></borders>
 <cellXfs count="3">
  <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
  <xf numFmtId="14" fontId="0" fillId="0" borderId="0"/>
  <xf numFmtId="0" fontId="1" fillId="2" borderId="0" applyAlignment="1"><alignment horizontal="center" wrapText="1"/></xf>
 </cellXfs>
</styleSheet>"""
        val sheet = """<?xml version="1.0" encoding="UTF-8"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
 <cols><col min="1" max="1" width="20" customWidth="1"/></cols>
 <sheetData>
  <row r="1"><c r="A1" t="s" s="2"><v>0</v></c><c r="B1" s="2"><v>42.5</v></c></row>
  <row r="2"><c r="A2" s="1"><v>44197</v></c></row>
 </sheetData>
 <mergeCells count="1"><mergeCell ref="A2:B2"/></mergeCells>
</worksheet>"""
        val bytes = zipOf(
            "xl/workbook.xml" to workbook,
            "xl/_rels/workbook.xml.rels" to wbRels,
            "xl/sharedStrings.xml" to shared,
            "xl/styles.xml" to styles,
            "xl/worksheets/sheet1.xml" to sheet,
        )
        val wb = XlsxParser.parse(bytes)
        assertEquals(1, wb.sheets.size)
        val tab = wb.sheets[0]
        assertEquals("Данные", tab.name)
        val a1 = tab.rows[0].cells[0]
        assertEquals("Имя", a1.text)
        assertTrue(a1.bold)
        assertEquals("#ffff00", a1.background)
        assertEquals("#ff0000", a1.color)
        assertEquals(20f * 7f + 5f, tab.columnWidthsPx[0])
        assertEquals("1/1/21", tab.rows[1].cells[0].text)
        assertEquals(2, tab.rows[1].cells[0].colSpan)
        val html = SheetHtml.workbook(wb, dark = false)
        assertTrue(html.contains("Данные"))
        assertTrue(html.contains("colspan=\"2\""))
        assertTrue(html.contains("Имя"))
    }

    @Test
    fun excelFormatEngineHandlesNumbersAndDates() {
        assertEquals("1,234.50", ExcelFmt.formatNumber(1234.5, "#,##0.00"))
        assertEquals("25.6%", ExcelFmt.formatNumber(0.256, "0.0%"))
        assertEquals("1,235", ExcelFmt.formatNumber(1234.5, "#,##0"))
        assertEquals("1234.5", ExcelFmt.formatNumber(1234.5, "General"))
        assertTrue(ExcelFmt.isDate("m/d/yy h:mm"))
        assertFalse(ExcelFmt.isDate("0.00"))
        assertEquals("01.01.2021", ExcelFmt.formatDate(44197.0, "dd.mm.yyyy", date1904 = false))
        assertEquals("12:30", ExcelFmt.formatDate(0.5208333333, "hh:mm", date1904 = false))
    }

    @Test
    fun odtParsesHeadingsListsTablesAndMeta() {
        val content = """<?xml version="1.0" encoding="UTF-8"?>
<office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0"
 xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0"
 xmlns:table="urn:oasis:names:tc:opendocument:xmlns:table:1.0"
 xmlns:style="urn:oasis:names:tc:opendocument:xmlns:style:1.0"
 xmlns:fo="urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0"
 xmlns:xlink="http://www.w3.org/1999/xlink">
 <office:body><office:text>
  <text:h text:outline-level="1" text:style-name="Heading1">Заголовок</text:h>
  <text:p text:style-name="P1">Обычный <text:span text:style-name="T1">жирный</text:span> текст</text:p>
  <text:list text:style-name="L1">
   <text:list-item><text:p>Раз</text:p></text:list-item>
   <text:list-item><text:p>Два</text:p></text:list-item>
  </text:list>
  <table:table table:name="T">
   <table:table-column table:style-name="C1"/>
   <table:table-row>
    <table:table-cell table:style-name="ce1" office:value-type="float" office:value="3.5"><text:p>3.5</text:p></table:table-cell>
    <table:table-cell table:number-columns-spanned="2"><text:p>span</text:p></table:table-cell>
    <table:covered-table-cell/>
   </table:table-row>
  </table:table>
 </office:text></office:body>
</office:document-content>"""
        val styles = """<?xml version="1.0" encoding="UTF-8"?>
<office:document-styles xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0"
 xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0"
 xmlns:style="urn:oasis:names:tc:opendocument:xmlns:style:1.0"
 xmlns:fo="urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0">
 <office:styles>
  <style:style style:name="T1" style:family="text"><style:text-properties fo:font-weight="bold" fo:color="#ff0000"/></style:style>
  <text:list-style style:name="L1">
   <text:list-level-style-number text:level="1" style:num-format="1" style:num-suffix="."/>
  </text:list-style>
 </office:styles>
 <office:automatic-styles>
  <style:style style:name="C1" style:family="table-column"><style:table-column-properties style:column-width="4cm"/></style:style>
  <style:style style:name="ce1" style:family="table-cell"><style:table-cell-properties fo:background-color="#eeeeee"/></style:style>
 </office:automatic-styles>
</office:document-styles>"""
        val bytes = zipOf("content.xml" to content, "styles.xml" to styles)
        val doc = OdtParser.parse(bytes)
        val heading = doc.blocks.filterIsInstance<DocBlock.Heading>().first()
        assertEquals(1, heading.level)
        val paragraphs = doc.blocks.filterIsInstance<DocBlock.Paragraph>()
        val normal = paragraphs.first { it.marker == null && it.runs.any { r -> r.text == "жирный" } }
        val boldRun = normal.runs.first { it.text == "жирный" }
        assertTrue(boldRun.style.bold)
        assertEquals("#ff0000", boldRun.style.color)
        assertTrue(paragraphs.any { it.marker == "1." })
        assertTrue(paragraphs.any { it.marker == "2." })
        val table = doc.blocks.filterIsInstance<DocBlock.Table>().first()
        assertEquals(1, table.rows.first().cells[0].colSpan)
        assertEquals(2, table.rows.first().cells[1].colSpan)
        assertNotNull(table.columnWidths.first())
        assertTrue(DocHtml.document(doc, dark = false).contains("Заголовок"))
    }

    @Test
    fun odsParsesCellsRepeatsAndRowSpans() {
        val content = """<?xml version="1.0" encoding="UTF-8"?>
<office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0"
 xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0"
 xmlns:table="urn:oasis:names:tc:opendocument:xmlns:table:1.0"
 xmlns:style="urn:oasis:names:tc:opendocument:xmlns:style:1.0"
 xmlns:fo="urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0">
 <office:automatic-styles>
  <style:style style:name="ce1" style:family="table-cell"><style:table-cell-properties fo:background-color="#ffeecc"/></style:style>
 </office:automatic-styles>
 <office:body><office:spreadsheet>
  <table:table table:name="Лист1">
   <table:table-row>
    <table:table-cell table:style-name="ce1" office:value-type="string"><text:p>Имя</text:p></table:table-cell>
    <table:table-cell office:value-type="float" office:value="12.5"><text:p>12.5</text:p></table:table-cell>
    <table:table-cell table:number-columns-repeated="2" office:value-type="string"><text:p>x</text:p></table:table-cell>
   </table:table-row>
   <table:table-row>
    <table:table-cell table:number-rows-spanned="2" office:value-type="string"><text:p>merged</text:p></table:table-cell>
    <table:table-cell office:value-type="date" office:date-value="2021-01-02"><text:p>01/02/21</text:p></table:table-cell>
   </table:table-row>
   <table:table-row>
    <table:covered-table-cell/>
    <table:table-cell office:value-type="percentage" office:value="0.25"><text:p>25%</text:p></table:table-cell>
   </table:table-row>
  </table:table>
 </office:spreadsheet></office:body>
</office:document-content>"""
        val bytes = zipOf("content.xml" to content)
        val wb = OdsParser.parse(bytes)
        val sheet = wb.sheets.first()
        assertEquals("Лист1", sheet.name)
        val first = sheet.rows[0]
        assertEquals("Имя", first.cells[0].text)
        assertEquals("#ffeecc", first.cells[0].background)
        assertEquals("12.5", first.cells[1].text)
        assertEquals("x", first.cells[2].text)
        assertEquals("x", first.cells[3].text)
        assertEquals("merged", sheet.rows[1].cells[0].text)
        assertEquals(2, sheet.rows[1].cells[0].rowSpan)
        assertEquals("02.01.2021", sheet.rows[1].cells[1].text)
        assertEquals("25%", sheet.rows[2].cells[0].text)
    }

    @Test
    fun pptxParsesSlidesShapesAndText() {
        val pres = """<?xml version="1.0" encoding="UTF-8"?>
<p:presentation xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
 xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
 xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
 <p:sldSz cx="12192000" cy="6858000"/>
 <p:sldIdLst><p:sldId id="256" r:id="rId1"/></p:sldIdLst>
</p:presentation>"""
        val rels = """<?xml version="1.0" encoding="UTF-8"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
 <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide1.xml"/>
</Relationships>"""
        val slide = """<?xml version="1.0" encoding="UTF-8"?>
<p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
 xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
 <p:cSld><p:spTree>
  <p:sp>
   <p:nvSpPr><p:cNvPr id="2" name="Title"/><p:cNvSpPr/><p:nvPr><p:ph type="title"/></p:nvPr></p:nvSpPr>
   <p:spPr><a:xfrm><a:off x="952500" y="476250"/><a:ext cx="7620000" cy="952500"/></a:xfrm></p:spPr>
   <p:txBody><a:bodyPr/><a:p><a:r><a:rPr sz="3200" b="1"/><a:t>Привет слайд</a:t></a:r></a:p></p:txBody>
  </p:sp>
  <p:sp>
   <p:nvSpPr><p:cNvPr id="3" name="Body"/><p:cNvSpPr/><p:nvPr><p:ph idx="1"/></p:nvPr></p:nvSpPr>
   <p:spPr><a:xfrm><a:off x="952500" y="1905000"/><a:ext cx="7620000" cy="2857500"/></a:xfrm></p:spPr>
   <p:txBody><a:bodyPr/><a:p><a:pPr><a:buChar char="•"/></a:pPr><a:r><a:t>Пункт один</a:t></a:r></a:p></p:txBody>
  </p:sp>
 </p:spTree></p:cSld>
</p:sld>"""
        val bytes = zipOf(
            "ppt/presentation.xml" to pres,
            "ppt/_rels/presentation.xml.rels" to rels,
            "ppt/slides/slide1.xml" to slide,
        )
        val deck = PptxParser.parse(bytes)
        assertEquals(1, deck.slides.size)
        assertEquals(1280f, deck.widthPx)
        assertEquals(720f, deck.heightPx)
        val html = PptxParser.deckHtml(deck, dark = true)
        assertTrue(html.contains("Привет слайд"))
        assertTrue(html.contains("Пункт один"))
        assertTrue(html.contains("font-size:42.67px"))
        assertTrue(html.contains("class=\"li\""))
    }
}
