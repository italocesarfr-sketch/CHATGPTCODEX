package br.com.diariodeclasse.export

import java.io.*
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** OOXML SpreadsheetML mínimo, sem fórmulas, macros, dependências ou planilhas protegidas. */
object SpreadsheetWriter {
    fun plain(cell:ExportCell):String=cell.number?.let { if(cell.style==NumberStyle.DATE) java.time.LocalDate.ofEpochDay(it.toLong()-25569).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")) else ExportProjection.decimal(it) } ?: cell.text.orEmpty()
    fun delimited(rows:List<List<ExportCell>>,delimiter:Char):String=rows.joinToString("\r\n",postfix=if(rows.isEmpty())""else"\r\n"){row->
        if(row.size==1&&plain(row.single()).isEmpty())"\"\""else row.joinToString(delimiter.toString()){cell->val v=plain(cell);if(v.any{it==delimiter||it=='"'||it=='\r'||it=='\n'})"\"${v.replace("\"","\"\"")}\""else v}
    }
    fun csv(table:ExportTable,output:OutputStream) {output.write(byteArrayOf(0xEF.toByte(),0xBB.toByte(),0xBF.toByte()));output.write(delimited(table.rows(),';').toByteArray(Charsets.UTF_8))}
    fun clipboard(table:ExportTable,onlyGrades:Boolean=false,allGrades:Boolean=false)=delimited(table.rows(onlyGrades,allGrades),'\t')
    private fun xml(s:String):String=buildString {
        s.codePoints().forEach{cp->when(cp){13->append("&#13;");38->append("&amp;");60->append("&lt;");62->append("&gt;");34->append("&quot;");39->append("&apos;");
            else->{require(cp==9||cp==10||cp==13||cp in 32..0xD7FF||cp in 0xE000..0xFFFD||cp in 0x10000..0x10FFFF){"Texto contém um caractere incompatível com XML/Excel."};appendCodePoint(cp)}}}
    }
    private fun column(index:Int):String {var n=index+1;var s="";while(n>0){n--;s=('A'.code+n%26).toChar()+s;n/=26};return s}
    fun xlsx(table:ExportTable,output:OutputStream) {
        val sheets=AttendanceWorkbookSheets.build(table)
        require(sheets.map{it.name.lowercase(java.util.Locale.ROOT)}.distinct().size==sheets.size){"Nomes de abas duplicados."}
        sheets.forEach{s->
            require(s.name.isNotBlank()&&s.name.length<=31&&s.name.none{it in "[]:*?/\\"}&&!s.name.startsWith("'")&&!s.name.endsWith("'")){"Nome de aba inválido."}
            val rows=s.rows();val width=s.table.columns.size
            if(s.table.layout==SheetLayout.LESSON_PLANS)require(s.table.records.isNotEmpty()){"Nenhum plano de aula neste período."}
            require(width in 1..16384&&rows.size<=1048576){"A planilha excede os limites do Excel."}
            require(rows.all{r->r.size==width&&r.all{(it.text?.length?:0)<=32767}}){"Uma célula excede o limite de texto do Excel."}
        }
        val zip=ZipOutputStream(object:FilterOutputStream(output){override fun close(){flush()}})
        zip.use {
            fun part(name:String,body:String){zip.putNextEntry(ZipEntry(name));zip.write(body.toByteArray(Charsets.UTF_8));zip.closeEntry()}
            val ns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
            val overrides=sheets.indices.joinToString(""){"<Override PartName=\"/xl/worksheets/sheet${it+1}.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"}
            part("[Content_Types].xml","""<?xml version="1.0" encoding="UTF-8"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>$overrides<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/></Types>""")
            part("_rels/.rels","""<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
            val tabs=sheets.mapIndexed{i,s->"<sheet name=\"${xml(s.name)}\" sheetId=\"${i+1}\" r:id=\"rId${i+1}\"/>"}.joinToString("")
            val names=sheets.mapIndexed{i,s->
                if(!s.calendar)"" else {
                    val last=column(s.table.columns.lastIndex);val rows=s.rows().size.coerceAtLeast(1)
                    val title="'${s.name.replace("'","''")}'!"
                    val identity=if(s.table.columns.any{it.key=="number"})"B"else"A"
                    val repeat=(if(s.table.options.headers)title+"\$1:\$3,"else"")+title+"\$A:\$$identity"
                    "<definedName name=\"_xlnm.Print_Titles\" localSheetId=\"$i\">${xml(repeat)}</definedName>"+
                        "<definedName name=\"_xlnm.Print_Area\" localSheetId=\"$i\">${xml(title+"\$A\$1:\$$last\$$rows")}</definedName>"
                }
            }.joinToString("")
            part("xl/workbook.xml","""<?xml version="1.0" encoding="UTF-8"?><workbook xmlns="$ns" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>$tabs</sheets>${if(names.isEmpty())""else"<definedNames>$names</definedNames>"}</workbook>""")
            val rels=sheets.indices.joinToString(""){"<Relationship Id=\"rId${it+1}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet${it+1}.xml\"/>"}
            part("xl/_rels/workbook.xml.rels","""<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">$rels<Relationship Id="rId${sheets.size+1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/></Relationships>""")
            var styles="""<?xml version="1.0" encoding="UTF-8"?><styleSheet xmlns="$ns"><numFmts count="2"><numFmt numFmtId="165" formatCode="dd/mm/yyyy"/><numFmt numFmtId="164" formatCode="0.00&amp;quot;%&amp;quot;"/></numFmts><fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><sz val="11"/><name val="Calibri"/><b/><color rgb="FFFFFFFF"/></font></fonts><fills count="3"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill><fill><patternFill patternType="solid"><fgColor rgb="FF16324F"/><bgColor indexed="64"/></patternFill></fill></fills><borders count="1"><border/></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs><cellXfs count="6"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="2" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/><xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/><xf numFmtId="165" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1" applyAlignment="1"><alignment vertical="top" wrapText="1"/></xf><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0" applyAlignment="1"><alignment vertical="top" wrapText="1"/></xf><xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf></cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>""".replace("&amp;quot;","&quot;")
            if(sheets.any{it.calendar})styles=styles.replace("<borders count=\"1\"><border/></borders>","<borders count=\"2\"><border/><border><left style=\"thin\"/><right style=\"thin\"/><top style=\"thin\"/><bottom style=\"thin\"/></border></borders>")
                .replace("<cellXfs count=\"6\">","<cellXfs count=\"10\">")
                .replace("</cellXfs>","""<xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf><xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyAlignment="1"><alignment vertical="center" wrapText="1"/></xf><xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyAlignment="1"><alignment vertical="center" wrapText="1"/></xf><xf numFmtId="164" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf></cellXfs>""")
            part("xl/styles.xml",styles)
            sheets.forEachIndexed{i,s->
                zip.putNextEntry(ZipEntry("xl/worksheets/sheet${i+1}.xml"))
                writeSheet(OutputStreamWriter(zip,Charsets.UTF_8),s,ns)
                zip.closeEntry()
            }
            zip.finish();zip.flush()
        }
    }
    private fun writeSheet(w:Writer,s:SpreadsheetSheet,ns:String) {
        val table=s.table;val rows=s.rows();val width=table.columns.size;val plans=table.layout==SheetLayout.LESSON_PLANS
        val frozen=if(s.calendar&&table.options.headers)3 else if(plans)2 else 0
        val identity=if(s.calendar)table.columns.count{it.key in setOf("number","name")}else 0
        val views=when {
            s.calendar->"<sheetViews><sheetView workbookViewId=\"0\" showGridLines=\"0\"><pane xSplit=\"$identity\" ySplit=\"$frozen\" topLeftCell=\"${column(identity)}${frozen+1}\" activePane=\"${if(frozen>0)"bottomRight"else"topRight"}\" state=\"frozen\"/></sheetView></sheetViews>"
            plans->"<sheetViews><sheetView workbookViewId=\"0\" showGridLines=\"0\"><pane ySplit=\"2\" topLeftCell=\"A3\" activePane=\"bottomLeft\" state=\"frozen\"/></sheetView></sheetViews>"
            else->"<sheetViews><sheetView workbookViewId=\"0\"/></sheetViews>"
        }
        fun cellWidth(index:Int)=when(table.columns[index].key){"number"->7.0;"name"->36.0;else->if(s.summary)14.0 else 8.5}
        val columns=when {
            s.calendar->"<cols>"+table.columns.mapIndexed{i,_->"<col min=\"${i+1}\" max=\"${i+1}\" width=\"${cellWidth(i)}\" customWidth=\"1\"/>"}.joinToString("")+"</cols>"
            plans->"<cols><col min=\"1\" max=\"1\" width=\"14\" customWidth=\"1\"/><col min=\"2\" max=\"2\" width=\"40\" customWidth=\"1\"/><col min=\"3\" max=\"3\" width=\"90\" customWidth=\"1\"/></cols>"
            else->""
        }
        w.write("<?xml version=\"1.0\" encoding=\"UTF-8\"?><worksheet xmlns=\"$ns\">${if(s.calendar&&s.summary)"<sheetPr><pageSetUpPr fitToPage=\"1\"/></sheetPr>"else""}<dimension ref=\"A1:${column(width-1)}${rows.size.coerceAtLeast(1)}\"/>$views<sheetFormatPr defaultRowHeight=\"15\"/>$columns<sheetData>")
        rows.forEachIndexed{r,row->
            val height=when {
                s.calendar->{
                    val merged=table.options.headers&&r<2
                    val lines=row.mapIndexed{index,cell->
                        val available=((if(merged)table.columns.indices.sumOf{cellWidth(it)}else cellWidth(index)).toInt()-2).coerceAtLeast(1)
                        plain(cell).split('\n').sumOf{line->((line.length+available-1)/available).coerceAtLeast(1)}
                    }.maxOrNull()?:1
                    val minimum=if(table.options.headers&&r==2)60 else if(table.options.headers&&r==1)42 else 30
                    " ht=\"${(lines*15+10).coerceIn(minimum,409)}\" customHeight=\"1\""
                }
                plans->{val lines=if(r==0)2 else row.mapIndexed{c,cell->(cell.text?:plain(cell)).split('\n').sumOf{line->((line.length+(if(c==1)39 else 89))/(if(c==1)40 else 90)).coerceAtLeast(1)}}.maxOrNull()?:1;" ht=\"${(lines*15+10).coerceIn(30,409)}\" customHeight=\"1\""}
                else->""
            }
            w.write("<row r=\"${r+1}\"$height>")
            row.forEachIndexed{c,cell->
                val at="${column(c)}${r+1}"
                val style=if(s.calendar) when{table.options.headers&&r<2->8;table.options.headers&&r==2->5;cell.style==NumberStyle.PERCENT->9;table.columns[c].key=="name"->7;else->6}
                    else when(cell.style){NumberStyle.INTEGER->0;NumberStyle.DECIMAL->1;NumberStyle.PERCENT->2;NumberStyle.DATE->3}
                when {
                    cell.number!=null->w.write("<c r=\"$at\" s=\"$style\"><v>${java.math.BigDecimal.valueOf(cell.number).stripTrailingZeros().toPlainString()}</v></c>")
                    cell.text!=null->w.write("<c r=\"$at\" t=\"inlineStr\"${if(s.calendar)" s=\"$style\""else if(plans)" s=\"${if(r==1)5 else 4}\""else""}><is><t xml:space=\"preserve\">${xml(cell.text)}</t></is></c>")
                    else->w.write("<c r=\"$at\"${if(s.calendar)" s=\"$style\""else""}/>")
                }
            };w.write("</row>")
        }
        w.write("</sheetData>")
        if(s.calendar&&table.options.headers&&width>1)w.write("<mergeCells count=\"2\"><mergeCell ref=\"A1:${column(width-1)}1\"/><mergeCell ref=\"A2:${column(width-1)}2\"/></mergeCells>")
        else if(plans)w.write("<mergeCells count=\"1\"><mergeCell ref=\"A1:C1\"/></mergeCells>")
        if(s.calendar){
            w.write("<printOptions horizontalCentered=\"1\"/><pageMargins left=\"0.25\" right=\"0.25\" top=\"0.4\" bottom=\"0.4\" header=\"0.2\" footer=\"0.2\"/><pageSetup paperSize=\"9\" orientation=\"landscape\" ${if(s.summary)"fitToWidth=\"1\" fitToHeight=\"0\""else"scale=\"100\""}/>")
            val breaks=if(s.summary)emptyList()else (identity+10 until width step 10).toList()
            if(breaks.isNotEmpty())w.write("<colBreaks count=\"${breaks.size}\" manualBreakCount=\"${breaks.size}\">"+breaks.joinToString(""){"<brk id=\"$it\" max=\"1048575\" man=\"1\"/>"}+"</colBreaks>")
        }
        w.write("</worksheet>");w.flush()
    }
}
