"""Clean .xlsx exporter with intra-workbook formulas and zero external links."""

from __future__ import annotations

import re
from io import BytesIO
from pathlib import Path
from typing import Dict, List, Optional, Set, Tuple

import openpyxl
from openpyxl.styles import Alignment, Border, Font, PatternFill, Side
from openpyxl.utils import get_column_letter

from excel_parser import load_rooms_catalog
from models import AssignedSlot, RoomItem, StaffMember, WorkloadItem

HEADER_FILL = PatternFill("solid", fgColor="1F4E78")
SUBHEADER_FILL = PatternFill("solid", fgColor="D9E1F2")
TOTAL_FILL = PatternFill("solid", fgColor="E2EFDA")
WARN_FILL = PatternFill("solid", fgColor="FCE4D6")

HEADER_FONT = Font(name="Calibri", size=11, bold=True, color="FFFFFF")
BOLD_FONT = Font(name="Calibri", size=11, bold=True)
REG_FONT = Font(name="Calibri", size=11)
TITLE_FONT = Font(name="Calibri", size=14, bold=True, color="1F4E78")

THIN_BORDER = Border(
    left=Side(style="thin", color="BFBFBF"),
    right=Side(style="thin", color="BFBFBF"),
    top=Side(style="thin", color="BFBFBF"),
    bottom=Side(style="thin", color="BFBFBF"),
)

DAYS_RU = {1: "Пн", 2: "Вт", 3: "Ср", 4: "Чт", 5: "Пт", 6: "Сб"}
SLOT_LABELS = {i: f"{7+i:02d}:00–{7+i:02d}:50" for i in range(1, 9)}
CAT_LABELS = {
    "main": "Основной штат",
    "internal_overtime": "Внутр. совм.",
    "external": "Внешн. / практик",
    "foreign": "Заруб. профессор",
    "unknown": "Прочие",
}


def _style_header_row(ws: openpyxl.worksheet.worksheet.Worksheet, row: int, max_col: int) -> None:
    ws.row_dimensions[row].height = 28
    for c in range(1, max_col + 1):
        cell = ws.cell(row, c)
        cell.fill = HEADER_FILL
        cell.font = HEADER_FONT
        cell.alignment = Alignment(horizontal="center", vertical="center", wrap_text=True)
        cell.border = THIN_BORDER


def _autofit_columns(ws: openpyxl.worksheet.worksheet.Worksheet, min_w: int = 10, max_w: int = 44) -> None:
    for col in ws.columns:
        col_letter = get_column_letter(col[0].column)
        longest = 0
        for cell in col:
            val = cell.value
            if val is None:
                continue
            s = str(val)
            if s.startswith("="):
                longest = max(longest, 12)
            else:
                lines = s.splitlines() or [""]
                longest = max(longest, max(len(line) for line in lines))
        ws.column_dimensions[col_letter].width = max(min_w, min(max_w, longest + 3))


def _sanitize_sheet_title(title: str, used: Set[str]) -> str:
    clean = re.sub(r"[\\/*?:\[\]]", "_", title).strip()
    if not clean:
        clean = "Преподаватель"
    base = clean[:27]
    cand = clean[:31]
    counter = 2
    while cand in used:
        suffix = f" ({counter})"
        cand = f"{base[: 31 - len(suffix)]}{suffix}"
        counter += 1
    used.add(cand)
    return cand


def _wb_to_bytes(wb: openpyxl.Workbook, output_path: Optional[Path] = None) -> bytes:
    buf = BytesIO()
    wb.save(buf)
    data = buf.getvalue()
    if output_path is not None:
        output_path.parent.mkdir(parents=True, exist_ok=True)
        output_path.write_bytes(data)
    return data


# ---------------------------------------------------------------------------
# 1. department_workload.xlsx
# ---------------------------------------------------------------------------

def export_department_workload_xlsx(
    staff: List[StaffMember],
    workload: List[WorkloadItem],
    output_path: Optional[Path] = None,
) -> bytes:
    wb = openpyxl.Workbook()

    # Sheet 1: Сводка кафедры
    ws_sum = wb.active
    ws_sum.title = "Сводка кафедры"
    ws_sum["A1"] = "Сводка педагогической нагрузки кафедры «Технологии искусственного интеллекта»"
    ws_sum["A1"].font = TITLE_FONT

    ws_sum["A3"] = "Показатель"
    ws_sum["B3"] = "Значение"
    _style_header_row(ws_sum, 3, 2)

    staff_last_row = 3 + max(1, len(staff))
    wl_last_row = 3 + max(1, len(workload))

    summary_rows = [
        ("Численность ППС (записей)", f"=COUNTA('ППС и баланс ставок'!B4:B{staff_last_row})"),
        ("Суммарная ставка (FTE)", f"=SUM('ППС и баланс ставок'!E4:E{staff_last_row})"),
        ("Осенний семестр, кредиты", f"=SUM('ППС и баланс ставок'!I4:I{staff_last_row})"),
        ("Весенний семестр, кредиты", f"=SUM('ППС и баланс ставок'!L4:L{staff_last_row})"),
        ("Итого за учебный год (по ППС), кр.", f"=SUM('ППС и баланс ставок'!M4:M{staff_last_row})"),
        ("Сверхнормативные кредиты (переработка)", f"=SUM('ППС и баланс ставок'!O4:O{staff_last_row})"),
        ("Количество перегруженных ППС (> 1.5 ст.)", f"=COUNTIF('ППС и баланс ставок'!P4:P{staff_last_row}, \"ДА\")"),
        ("Количество строк нагрузки (ТИИ-1 + ТИИ-2)", f"=COUNTA('Нагрузка по дисциплинам'!E4:E{wl_last_row})"),
        ("Общий объём по дисциплинам (ТИИ-1 + ТИИ-2), кр.", f"=SUM('Нагрузка по дисциплинам'!Q4:Q{wl_last_row})"),
    ]
    for offset, (lbl, formula) in enumerate(summary_rows, start=4):
        c1 = ws_sum.cell(offset, 1, lbl)
        c2 = ws_sum.cell(offset, 2, formula)
        c1.font = REG_FONT
        c2.font = BOLD_FONT
        c1.border = THIN_BORDER
        c2.border = THIN_BORDER
        if offset >= 5:
            c2.number_format = "0.00"
    _autofit_columns(ws_sum, min_w=18, max_w=54)

    # Sheet 2: ППС и баланс ставок
    ws_staff = wb.create_sheet("ППС и баланс ставок")
    ws_staff["A1"] = "Распределение педнагрузки по ППС и баланс ставок"
    ws_staff["A1"].font = TITLE_FONT
    staff_headers = [
        "№",
        "ФИО преподавателя",
        "Должность",
        "Категория",
        "Ставка (FTE)",
        "Норма, кр.",
        "Осень (ауд.)",
        "Осень (внеауд.)",
        "Осень (всего)",
        "Весна (ауд.)",
        "Весна (внеауд.)",
        "Весна (всего)",
        "Год (всего)",
        "Факт. ставка",
        "Переработка, кр.",
        "Перегруз (>1.5)",
    ]
    for c, h in enumerate(staff_headers, start=1):
        ws_staff.cell(3, c, h)
    _style_header_row(ws_staff, 3, len(staff_headers))

    for idx, m in enumerate(staff, start=1):
        r = 3 + idx
        ws_staff.cell(r, 1, idx)
        ws_staff.cell(r, 2, m.fullName)
        ws_staff.cell(r, 3, m.position)
        ws_staff.cell(r, 4, CAT_LABELS.get(m.category, m.category))
        ws_staff.cell(r, 5, round(m.fte, 2))
        ws_staff.cell(r, 6, round(m.fteNorm, 3))
        ws_staff.cell(r, 7, round(m.autumnClassroom, 3))
        ws_staff.cell(r, 8, round(m.autumnNonClassroom, 3))
        ws_staff.cell(r, 9, f"=SUM(G{r}:H{r})")
        ws_staff.cell(r, 10, round(m.springClassroom, 3))
        ws_staff.cell(r, 11, round(m.springNonClassroom, 3))
        ws_staff.cell(r, 12, f"=SUM(J{r}:K{r})")
        ws_staff.cell(r, 13, f"=I{r}+L{r}")
        ws_staff.cell(r, 14, f"=IF(E{r}>0, M{r}/(F{r}/E{r}), 0)")
        ws_staff.cell(r, 15, f"=MAX(0, M{r}-F{r})")
        ws_staff.cell(r, 16, f"=IF(OR(E{r}>1.5, N{r}>1.5), \"ДА\", \"НЕТ\")")

        for c in range(1, len(staff_headers) + 1):
            cell = ws_staff.cell(r, c)
            cell.font = REG_FONT
            cell.border = THIN_BORDER
            if c >= 5 and c != 16:
                cell.number_format = "0.00"
            if m.isOverloaded:
                cell.fill = WARN_FILL

    tot_r = 4 + len(staff)
    ws_staff.cell(tot_r, 2, "ИТОГО по кафедре")
    for c in (5, 6, 7, 8, 9, 10, 11, 12, 13, 15):
        col_l = get_column_letter(c)
        end_r = max(4, tot_r - 1)
        ws_staff.cell(tot_r, c, f"=SUM({col_l}4:{col_l}{end_r})")
    for c in range(1, len(staff_headers) + 1):
        cell = ws_staff.cell(tot_r, c)
        cell.font = BOLD_FONT
        cell.fill = TOTAL_FILL
        cell.border = THIN_BORDER
        if c >= 5 and c != 16:
            cell.number_format = "0.00"
    _autofit_columns(ws_staff)

    # Sheet 3: Нагрузка по дисциплинам
    ws_wl = wb.create_sheet("Нагрузка по дисциплинам")
    ws_wl["A1"] = "Объём учебной нагрузки по дисциплинам и видам работ"
    ws_wl["A1"].font = TITLE_FONT
    wl_headers = [
        "№",
        "Семестр",
        "Уровень",
        "Специальность / ОП",
        "Дисциплина / вид работы",
        "Группа",
        "Студентов",
        "Лекции",
        "Практики",
        "Лаб.",
        "Ауд. итого",
        "СРОП",
        "Экзамен",
        "Курсовая",
        "Прочие / рук.",
        "Внеауд. итого",
        "Всего кр.",
    ]
    for c, h in enumerate(wl_headers, start=1):
        ws_wl.cell(3, c, h)
    _style_header_row(ws_wl, 3, len(wl_headers))

    for idx, item in enumerate(workload, start=1):
        r = 3 + idx
        other_nc = round(
            item.diploma + item.mgrw + item.dgrw + item.prodPractice + item.pedPractice + item.normControl + item.gac,
            4,
        )
        # Preserve exact parsed non-classroom remainder if categorized columns don't cover all
        rem_nc = max(other_nc, round(item.nonClassroomCredits - item.srop - item.exam - item.coursework, 4))
        ws_wl.cell(r, 1, idx)
        ws_wl.cell(r, 2, item.semester)
        ws_wl.cell(r, 3, item.level)
        ws_wl.cell(r, 4, item.specialty)
        ws_wl.cell(r, 5, item.discipline)
        ws_wl.cell(r, 6, item.groupName)
        ws_wl.cell(r, 7, item.students)
        ws_wl.cell(r, 8, round(item.lectures, 3))
        ws_wl.cell(r, 9, round(item.practices, 3))
        ws_wl.cell(r, 10, round(item.labs, 3))
        ws_wl.cell(r, 11, f"=SUM(H{r}:J{r})")
        ws_wl.cell(r, 12, round(item.srop, 3))
        ws_wl.cell(r, 13, round(item.exam, 3))
        ws_wl.cell(r, 14, round(item.coursework, 3))
        ws_wl.cell(r, 15, round(max(0.0, rem_nc), 3))
        ws_wl.cell(r, 16, f"=SUM(L{r}:O{r})")
        ws_wl.cell(r, 17, f"=K{r}+P{r}")
        for c in range(1, len(wl_headers) + 1):
            cell = ws_wl.cell(r, c)
            cell.font = REG_FONT
            cell.border = THIN_BORDER
            if c >= 8:
                cell.number_format = "0.000"

    wl_tot_r = 4 + len(workload)
    ws_wl.cell(wl_tot_r, 5, "ИТОГО по дисциплинам")
    for c in range(8, 18):
        col_l = get_column_letter(c)
        end_r = max(4, wl_tot_r - 1)
        ws_wl.cell(wl_tot_r, c, f"=SUM({col_l}4:{col_l}{end_r})")
    for c in range(1, len(wl_headers) + 1):
        cell = ws_wl.cell(wl_tot_r, c)
        cell.font = BOLD_FONT
        cell.fill = TOTAL_FILL
        cell.border = THIN_BORDER
        if c >= 8:
            cell.number_format = "0.000"
    _autofit_columns(ws_wl)

    return _wb_to_bytes(wb, output_path)


# ---------------------------------------------------------------------------
# 2. individual_loads.xlsx
# ---------------------------------------------------------------------------

def export_individual_loads_xlsx(
    staff: List[StaffMember],
    workload: List[WorkloadItem],
    output_path: Optional[Path] = None,
) -> bytes:
    wb = openpyxl.Workbook()
    ws_idx = wb.active
    ws_idx.title = "Оглавление"
    ws_idx["A1"] = "Индивидуальные нагрузки ППС — 2026–2027 учебный год"
    ws_idx["A1"].font = TITLE_FONT

    idx_headers = [
        "№",
        "ФИО ППС",
        "Должность",
        "Ставка",
        "Норма, кр.",
        "Осень, кр.",
        "Весна, кр.",
        "Всего, кр.",
        "Перегруз (>1.5)",
    ]
    for c, h in enumerate(idx_headers, start=1):
        ws_idx.cell(3, c, h)
    _style_header_row(ws_idx, 3, len(idx_headers))

    used_titles: Set[str] = {"Оглавление"}

    # Pre-index workload allocations by teacher
    wl_by_teacher: Dict[str, List[Tuple[WorkloadItem, float]]] = {}
    for w in workload:
        for t_name, cr in w.teacherAllocations.items():
            if cr > 0:
                wl_by_teacher.setdefault(t_name, []).append((w, cr))

    for i, m in enumerate(staff, start=1):
        r = 3 + i
        ws_idx.cell(r, 1, i)
        ws_idx.cell(r, 2, m.fullName)
        ws_idx.cell(r, 3, m.position)
        ws_idx.cell(r, 4, round(m.fte, 2))
        ws_idx.cell(r, 5, round(m.fteNorm, 2))
        ws_idx.cell(r, 6, round(m.autumnTotal, 3))
        ws_idx.cell(r, 7, round(m.springTotal, 3))
        ws_idx.cell(r, 8, f"=F{r}+G{r}")
        ws_idx.cell(r, 9, "ДА" if m.isOverloaded else "НЕТ")
        for c in range(1, len(idx_headers) + 1):
            cell = ws_idx.cell(r, c)
            cell.font = REG_FONT
            cell.border = THIN_BORDER
            if 4 <= c <= 8:
                cell.number_format = "0.00"

        # Create individual teacher sheet
        sheet_title = _sanitize_sheet_title(m.shortName or m.fullName, used_titles)
        ws_t = wb.create_sheet(sheet_title)
        ws_t["A1"] = "ЕНУ им. Л.Н. Гумилёва — Кафедра «Технологии искусственного интеллекта»"
        ws_t["A1"].font = BOLD_FONT
        ws_t["A2"] = f"Индивидуальная педагогическая нагрузка: {m.fullName}"
        ws_t["A2"].font = TITLE_FONT
        ws_t["A3"] = f"Должность: {m.position} | Категория: {CAT_LABELS.get(m.category, m.category)}"
        ws_t["A4"] = f"Ставка (FTE): {m.fte:.2f} | Норма: {m.fteNorm:.2f} кр."

        t_headers = [
            "№",
            "Семестр",
            "Уровень",
            "Дисциплина / вид работы",
            "Специальность / группа",
            "Студ.",
            "Ауд. (доля), кр.",
            "Внеауд. (доля), кр.",
            "Итого по строке, кр.",
        ]
        for c, h in enumerate(t_headers, start=1):
            ws_t.cell(6, c, h)
        _style_header_row(ws_t, 6, len(t_headers))

        t_items = wl_by_teacher.get(m.fullName, [])
        aut_items = [(w, cr) for w, cr in t_items if w.semester == 1]
        spr_items = [(w, cr) for w, cr in t_items if w.semester == 2]

        cur_r = 7
        row_seq = 1

        def write_sem_block(title: str, items: List[Tuple[WorkloadItem, float]], fallback_cl: float, fallback_nc: float) -> Tuple[int, int]:
            nonlocal cur_r, row_seq
            ws_t.cell(cur_r, 1, title).font = BOLD_FONT
            for c in range(1, len(t_headers) + 1):
                ws_t.cell(cur_r, c).fill = SUBHEADER_FILL
                ws_t.cell(cur_r, c).border = THIN_BORDER
            cur_r += 1
            start_r = cur_r
            if not items and (fallback_cl > 0 or fallback_nc > 0):
                ws_t.cell(cur_r, 1, row_seq)
                ws_t.cell(cur_r, 2, 1 if "Осен" in title else 2)
                ws_t.cell(cur_r, 3, "-")
                ws_t.cell(cur_r, 4, "Сводная нагрузка семестра (по штатному расписанию)")
                ws_t.cell(cur_r, 5, "-")
                ws_t.cell(cur_r, 6, 0)
                ws_t.cell(cur_r, 7, round(fallback_cl, 3))
                ws_t.cell(cur_r, 8, round(fallback_nc, 3))
                ws_t.cell(cur_r, 9, f"=G{cur_r}+H{cur_r}")
                for c in range(1, len(t_headers) + 1):
                    ws_t.cell(cur_r, c).border = THIN_BORDER
                    ws_t.cell(cur_r, c).font = REG_FONT
                cur_r += 1
                row_seq += 1
            else:
                for w_item, alloc_cr in items:
                    ratio = alloc_cr / w_item.totalCredits if w_item.totalCredits > 0 else 1.0
                    cl_share = round(w_item.classroomCredits * ratio, 4)
                    nc_share = round(alloc_cr - cl_share, 4)
                    ws_t.cell(cur_r, 1, row_seq)
                    ws_t.cell(cur_r, 2, w_item.semester)
                    ws_t.cell(cur_r, 3, w_item.level)
                    ws_t.cell(cur_r, 4, w_item.discipline)
                    ws_t.cell(cur_r, 5, w_item.groupName or w_item.specialty)
                    ws_t.cell(cur_r, 6, w_item.students)
                    ws_t.cell(cur_r, 7, round(cl_share, 3))
                    ws_t.cell(cur_r, 8, round(nc_share, 3))
                    ws_t.cell(cur_r, 9, f"=G{cur_r}+H{cur_r}")
                    for c in range(1, len(t_headers) + 1):
                        ws_t.cell(cur_r, c).border = THIN_BORDER
                        ws_t.cell(cur_r, c).font = REG_FONT
                        if c >= 7:
                            ws_t.cell(cur_r, c).number_format = "0.000"
                    cur_r += 1
                    row_seq += 1
            end_r = cur_r - 1
            sum_row = cur_r
            ws_t.cell(sum_row, 4, f"Итого: {title}")
            if end_r >= start_r:
                ws_t.cell(sum_row, 7, f"=SUM(G{start_r}:G{end_r})")
                ws_t.cell(sum_row, 8, f"=SUM(H{start_r}:H{end_r})")
                ws_t.cell(sum_row, 9, f"=SUM(I{start_r}:I{end_r})")
            else:
                ws_t.cell(sum_row, 7, 0.0)
                ws_t.cell(sum_row, 8, 0.0)
                ws_t.cell(sum_row, 9, f"=G{sum_row}+H{sum_row}")
            for c in range(1, len(t_headers) + 1):
                cell = ws_t.cell(sum_row, c)
                cell.font = BOLD_FONT
                cell.fill = TOTAL_FILL
                cell.border = THIN_BORDER
                if c >= 7:
                    cell.number_format = "0.000"
            cur_r += 1
            return start_r, sum_row

        _, aut_sum_r = write_sem_block(
            "Осенний семестр", aut_items, m.autumnClassroom, m.autumnNonClassroom
        )
        _, spr_sum_r = write_sem_block(
            "Весенний семестр", spr_items, m.springClassroom, m.springNonClassroom
        )

        # Year total & overtime summary
        yr_r = cur_r + 1
        ws_t.cell(yr_r, 4, "ВСЕГО ЗА УЧЕБНЫЙ ГОД (Осень + Весна)")
        ws_t.cell(yr_r, 7, f"=G{aut_sum_r}+G{spr_sum_r}")
        ws_t.cell(yr_r, 8, f"=H{aut_sum_r}+H{spr_sum_r}")
        ws_t.cell(yr_r, 9, f"=I{aut_sum_r}+I{spr_sum_r}")
        for c in range(1, len(t_headers) + 1):
            ws_t.cell(yr_r, c).font = BOLD_FONT
            ws_t.cell(yr_r, c).fill = SUBHEADER_FILL
            ws_t.cell(yr_r, c).border = THIN_BORDER
            if c >= 7:
                ws_t.cell(yr_r, c).number_format = "0.000"

        ov_r = yr_r + 1
        ws_t.cell(ov_r, 4, "Норма по ставке / Сверхнорма (доп. кр.)")
        ws_t.cell(ov_r, 7, round(m.fteNorm, 3))
        ws_t.cell(ov_r, 9, f"=MAX(0, I{yr_r}-G{ov_r})")
        for c in range(1, len(t_headers) + 1):
            ws_t.cell(ov_r, c).font = REG_FONT
            ws_t.cell(ov_r, c).border = THIN_BORDER
            if c >= 7:
                ws_t.cell(ov_r, c).number_format = "0.000"

        _autofit_columns(ws_t)

    tot_idx_r = 4 + len(staff)
    ws_idx.cell(tot_idx_r, 2, "ИТОГО")
    end_idx_r = max(4, tot_idx_r - 1)
    for c in (4, 5, 6, 7, 8):
        col_l = get_column_letter(c)
        ws_idx.cell(tot_idx_r, c, f"=SUM({col_l}4:{col_l}{end_idx_r})")
    for c in range(1, len(idx_headers) + 1):
        ws_idx.cell(tot_idx_r, c).font = BOLD_FONT
        ws_idx.cell(tot_idx_r, c).fill = TOTAL_FILL
        ws_idx.cell(tot_idx_r, c).border = THIN_BORDER
    _autofit_columns(ws_idx)

    return _wb_to_bytes(wb, output_path)


# ---------------------------------------------------------------------------
# 3. schedule_assigned.xlsx
# ---------------------------------------------------------------------------

def export_schedule_assigned_xlsx(
    semester: int,
    schedules: List[AssignedSlot],
    rooms: Optional[List[RoomItem]] = None,
    output_path: Optional[Path] = None,
) -> bytes:
    if rooms is None:
        rooms = load_rooms_catalog()

    wb = openpyxl.Workbook()

    # Sheet 1: Расписание (Итог)
    ws_main = wb.active
    ws_main.title = "Расписание (Итог)"
    ws_main["A1"] = f"Итоговое бесконфликтное расписание занятий — {semester} семестр"
    ws_main["A1"].font = TITLE_FONT

    headers = [
        "№",
        "Семестр",
        "День",
        "Слот",
        "Время",
        "Корпус",
        "Этаж",
        "RoomID",
        "Кабинет",
        "Мест",
        "ПК",
        "Тип ауд.",
        "Курс",
        "Уровень",
        "Группа",
        "Подгр.",
        "Студентов",
        "Дисциплина",
        "Тип занятия",
        "Преподаватель",
        "Закреплено",
    ]
    for c, h in enumerate(headers, start=1):
        ws_main.cell(3, c, h)
    _style_header_row(ws_main, 3, len(headers))

    type_ru = {"lecture": "Лекция", "practice": "Практика", "lab": "Лабораторная"}
    sorted_slots = sorted(
        schedules,
        key=lambda s: (s.semester, s.dayOfWeek, s.slotIndex, s.building, s.roomNumber, s.groupName),
    )

    for idx, slot in enumerate(sorted_slots, start=1):
        r = 3 + idx
        ws_main.cell(r, 1, idx)
        ws_main.cell(r, 2, slot.semester)
        ws_main.cell(r, 3, slot.dayName or DAYS_RU.get(slot.dayOfWeek, str(slot.dayOfWeek)))
        ws_main.cell(r, 4, slot.slotIndex)
        ws_main.cell(r, 5, slot.timeLabel)
        ws_main.cell(r, 6, slot.building)
        ws_main.cell(r, 7, slot.floor)
        ws_main.cell(r, 8, slot.roomId)
        ws_main.cell(r, 9, slot.roomNumber)
        ws_main.cell(r, 10, slot.roomCapacity)
        ws_main.cell(r, 11, slot.roomPcsCount)
        ws_main.cell(r, 12, slot.roomType)
        ws_main.cell(r, 13, slot.course)
        ws_main.cell(r, 14, slot.level)
        ws_main.cell(r, 15, slot.groupName)
        ws_main.cell(r, 16, slot.subgroupIndex if slot.subgroupIndex is not None else "-")
        ws_main.cell(r, 17, slot.effectiveStudents)
        ws_main.cell(r, 18, slot.discipline)
        ws_main.cell(r, 19, type_ru.get(slot.sessionType, slot.sessionType))
        ws_main.cell(r, 20, slot.teacher)
        ws_main.cell(r, 21, "Да" if slot.isLocked else "Нет")
        for c in range(1, len(headers) + 1):
            ws_main.cell(r, c).font = REG_FONT
            ws_main.cell(r, c).border = THIN_BORDER
    _autofit_columns(ws_main, min_w=8, max_w=42)

    # Sheet 2: Сводка по аудиториям (with live COUNTIF formula referencing 'Расписание (Итог)'!H:H)
    ws_rooms = wb.create_sheet("Сводка по аудиториям")
    ws_rooms["A1"] = "Загрузка аудиторного фонда кампуса (SmartCampus RoomID)"
    ws_rooms["A1"].font = TITLE_FONT
    r_headers = [
        "RoomID",
        "Корпус",
        "Этаж",
        "Номер",
        "Тип",
        "Мест",
        "ПК",
        "Назначено пар/нед.",
        "Загрузка (% от 48)",
    ]
    for c, h in enumerate(r_headers, start=1):
        ws_rooms.cell(3, c, h)
    _style_header_row(ws_rooms, 3, len(r_headers))

    last_sched_row = max(4, 3 + len(sorted_slots))
    for idx, rm in enumerate(rooms, start=1):
        r = 3 + idx
        ws_rooms.cell(r, 1, rm.id)
        ws_rooms.cell(r, 2, rm.building)
        ws_rooms.cell(r, 3, rm.floor)
        ws_rooms.cell(r, 4, rm.number)
        ws_rooms.cell(r, 5, rm.type)
        ws_rooms.cell(r, 6, rm.capacity)
        ws_rooms.cell(r, 7, rm.pcsCount)
        ws_rooms.cell(r, 8, f"=COUNTIF('Расписание (Итог)'!$H$4:$H${last_sched_row}, A{r})")
        ws_rooms.cell(r, 9, f"=ROUND(H{r}/48*100, 1)")
        for c in range(1, len(r_headers) + 1):
            ws_rooms.cell(r, c).font = REG_FONT
            ws_rooms.cell(r, c).border = THIN_BORDER

    rm_tot_r = 4 + len(rooms)
    ws_rooms.cell(rm_tot_r, 1, "ИТОГО назначений")
    ws_rooms.cell(rm_tot_r, 8, f"=SUM(H4:H{max(4, rm_tot_r-1)})")
    for c in range(1, len(r_headers) + 1):
        ws_rooms.cell(rm_tot_r, c).font = BOLD_FONT
        ws_rooms.cell(rm_tot_r, c).fill = TOTAL_FILL
        ws_rooms.cell(rm_tot_r, c).border = THIN_BORDER
    _autofit_columns(ws_rooms)

    # Sheet 3: Сетка по дням
    ws_grid = wb.create_sheet("Сетка по дням")
    ws_grid["A1"] = f"Шахматка расписания по дням недели — {semester} семестр"
    ws_grid["A1"].font = TITLE_FONT
    g_headers = ["День", "Слот / Время"] + [f"Занятие {i}" for i in range(1, 2)]
    # Structured grid: rows = (day, slot), columns = distinct base groups
    groups = sorted({g for s in sorted_slots for g in (s.groupTokens or [s.groupName])})
    grid_headers = ["День", "Слот", "Время"] + groups
    for c, h in enumerate(grid_headers, start=1):
        ws_grid.cell(3, c, h)
    _style_header_row(ws_grid, 3, len(grid_headers))

    cell_entries: Dict[Tuple[int, int, str], List[str]] = {}
    for s in sorted_slots:
        for g in s.groupTokens or [s.groupName]:
            sg_tag = f" [подгр.{s.subgroupIndex}]" if s.subgroupIndex else ""
            txt = f"{s.discipline[:28]} ({type_ru.get(s.sessionType, s.sessionType)}{sg_tag})\n{s.roomId} | {s.teacher}"
            cell_entries.setdefault((s.dayOfWeek, s.slotIndex, g), []).append(txt)

    gr = 4
    for d in range(1, 7):
        for sl in range(1, 9):
            ws_grid.cell(gr, 1, DAYS_RU[d])
            ws_grid.cell(gr, 2, sl)
            ws_grid.cell(gr, 3, SLOT_LABELS[sl])
            for c_off, grp in enumerate(groups, start=4):
                items = cell_entries.get((d, sl, grp))
                if items:
                    ws_grid.cell(gr, c_off, "\n---\n".join(items))
            for c in range(1, len(grid_headers) + 1):
                cell = ws_grid.cell(gr, c)
                cell.font = Font(name="Calibri", size=9)
                cell.alignment = Alignment(vertical="top", wrap_text=True)
                cell.border = THIN_BORDER
            ws_grid.row_dimensions[gr].height = 36
            gr += 1
    _autofit_columns(ws_grid, min_w=12, max_w=34)

    return _wb_to_bytes(wb, output_path)
