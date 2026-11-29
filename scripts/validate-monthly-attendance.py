"""Independent openpyxl/ZIP/CSV checks with manually specified fictional attendance."""
import csv,json,math,sys,zipfile
from pathlib import Path
import openpyxl
if len(sys.argv)>1 and sys.argv[1]=='--android':
    book=openpyxl.load_workbook(sys.argv[2],data_only=False)
    assert book.sheetnames==['Out 2026','Nov 2026','Dez 2026','Resumo']
    assert all(s.max_row==39 and s.freeze_panes=='C4'for s in book)
    assert [book['Out 2026'].cell(4,c).value for c in (3,4)]==['P','F']
    assert [book['Nov 2026'].cell(4,c).value for c in (3,4)]==['FJ',None]
    assert book['Resumo'].cell(4,3).value==4
    assert book['Resumo'].cell(4,7).value==1
    assert all(book['Nov 2026'].cell(r,3).value is None for r in range(5,40))
    print('XLSX gerado no Android: 36 alunos, quatro abas, horários e códigos exatos, sem duplicação.')
    raise SystemExit(0)
root=Path(sys.argv[1]if len(sys.argv)>1 else'app/build/monthly-attendance-validation')
results=[]
names=['Áurea Fictícia','Bento Fictício','Caio Fictício']
for case in json.loads((root/'cases.json').read_text()):
    path=root/(case['name']+'.xlsx')
    with zipfile.ZipFile(path)as z:
        assert z.testzip()is None
        for p in ['[Content_Types].xml','xl/workbook.xml','xl/_rels/workbook.xml.rels']:
            import xml.etree.ElementTree as E
            E.fromstring(z.read(p))
        assert len([p for p in z.namelist()if p.startswith('xl/worksheets/sheet')and p.endswith('.xml')])==4
    book=openpyxl.load_workbook(path,data_only=False)
    assert book.sheetnames==['Out 2026','Nov 2026','Dez 2026','Resumo']
    expected_marks={'Out 2026':[['P','F'],[None,None],['P',None]],'Nov 2026':[['FJ',None,None],['F',None,None],[None,None,None]],'Dez 2026':[[],[],[]]}
    expected_headings={'Out 2026':['31/10 • 1º horário','31/10 • 2º horário'],'Nov 2026':['02/11 • 1º horário','02/11 • 2º horário','03/11 • 1º horário'],'Dez 2026':[]}
    start=4 if case['headers']else 1;identity=2 if case['number']else 1
    for s in book:
        assert len(s.title)<=31 and not any(c in s.title for c in '[]:*?/\\')
        assert s.freeze_panes==openpyxl.utils.get_column_letter(identity+1)+str(start)
        assert s.page_setup.orientation=='landscape'and s.page_setup.paperSize==9
        assert s.column_dimensions['B'if case['number']else'A'].width>=30
        assert not s.protection.sheet and not any(c.data_type=='f'for row in s for c in row)
        if case['headers']:
            assert 'Turma Fictícia 1º K [A/B]'in s['A1'].value and 'História'in s['A1'].value
            assert s.print_title_rows=='$1:$3'and s.print_title_cols==('$A:$B'if case['number']else'$A:$A')
        if s.title=='Resumo':continue
        assert s.max_column==identity+len(expected_headings[s.title])
        assert s.max_row==start+2
        if case['headers']:
            assert [s.cell(3,c).value for c in range(identity+1,s.max_column+1)]==expected_headings[s.title]
        for row,(name,marks)in enumerate(zip(names,expected_marks[s.title]),start):
            assert s.cell(row,identity).value==name
            if case['number']:assert s.cell(row,1).value==row-start+1
            assert [s.cell(row,c).value for c in range(identity+1,s.max_column+1)]==marks
    expected=[[5,3,1,1,1,2 if case['countJustified']else 1,2,100*(1 if case['countJustified']else 2)/3],[3,1,0,1,0,1,2,0],[2,1,1,0,0,0,1,100]]
    s=book['Resumo']
    for row,values in enumerate(expected,start):
        for col,v in enumerate(values,identity+1):
            assert math.isclose(s.cell(row,col).value,v,rel_tol=1e-12),(case,s.title,row,col)
        assert '%'in s.cell(row,s.max_column).number_format
    # CSV/TSV remain a single flat daily grid, without the XLSX legend or summary.
    for ext,delim in [('csv',';'),('tsv','\t')]:
        with(root/(case['name']+'.'+ext)).open(encoding='utf-8-sig',newline='')as f:rows=list(csv.reader(f,delimiter=delim))
        first=2 if case['headers']else 0
        assert len(rows)==first+3 and all(len(r)==identity+5 for r in rows)
        assert rows[first][identity:]==['P','F','FJ','','']
        assert rows[first+1][identity:]==['','','F','','']
        assert rows[first+2][identity:]==['P','','','','']
    results.append(dict(file=path.name,sheets=book.sheetnames,summary_matches_existing_rules=True,flat_csv_tsv_preserved=True))
dense=openpyxl.load_workbook(root/'chamada-mes-62-aulas.xlsx',data_only=False)
s=dense['Out 2026'];assert s.max_column==64 and s['BL3'].value=='31/10 • 2º horário'
assert [b.id for b in s.col_breaks.brk]==[12,22,32,42,52,62]
assert s.freeze_panes=='C4' and s.print_title_cols=='$A:$B'
assert all(s.cell(r,c).value is None for r in range(4,7)for c in range(3,65))
results.append(dict(file='chamada-mes-62-aulas.xlsx',sheets=dense.sheetnames,lessons=62,manual_column_breaks=6))
(root/'independent-reader-result.json').write_text(json.dumps(dict(reader='openpyxl '+openpyxl.__version__,passed=len(results),results=results),ensure_ascii=False,indent=2)+'\n')
print(f'{len(results)} XLSX mensais lidos independentemente: {len(results)*4} abas, códigos, horários, vazios, resumo, impressão e CSV/TSV íntegros.')
