"""Parser for all 5 ENU department Excel workbooks (local directory & HTTP upload)."""

from __future__ import annotations

import json
import math
import re
from io import BytesIO
from pathlib import Path
from typing import Any, Dict, List, Optional, Sequence, Tuple

import openpyxl

from credit_engine import compute_staff_fte_balance
from export_rooms import export_rooms_catalog
from models import (
    ImportResponse,
    RoomItem,
    ScheduleSession,
    StaffMember,
    SupervisionEntry,
    ValidationWarning,
    WorkloadItem,
)

BASE_DIR = Path(__file__).resolve().parent
ROOMS_CATALOG_PATH = BASE_DIR / "rooms_catalog.json"
DEFAULT_IMPORT_DIR = BASE_DIR / "data_import"

EXCEL_ERROR_TOKENS = {"#REF!", "#VALUE!", "#NAME?", "#DIV/0!", "#N/A", "#NUM!", "#NULL!"}

# Kazakh-to-Russian Cyrillic normalization table for fuzzy matching
KAZ_TO_RUS_MAP = str.maketrans(
    {
        "қ": "к",
        "ғ": "г",
        "ұ": "у",
        "ү": "у",
        "ә": "а",
        "ө": "о",
        "і": "и",
        "ң": "н",
        "һ": "х",
        "ё": "е",
        "й": "и",
    }
)

# Canonical full-name mapping for abbreviated names and known typos in Excel workbooks
TEACHER_ALIASES: Dict[str, str] = {
    "разахова": "Разахова Бибигул Шамшановна",
    "шәріпбай": "Шәріпбай Алтынбек Әмірұлы",
    "шарипбай": "Шәріпбай Алтынбек Әмірұлы",
    "маткаримов": "Маткаримов Бахыт Турганбаевич",
    "кинтонова": "Кинтонова Алия Жексембаевна",
    "кудубаева": "Кудубаева Сауле Альжановна",
    "қудубаева": "Кудубаева Сауле Альжановна",
    "ниязова": "Ниязова Розамгуль Сериковна",
    "турусбекова": "Турусбекова Умут Казезовна",
    "барлыбаев": "Барлыбаев Алибек Бактыбаевич",
    "жеткенбай": "Жеткенбай Лена",
    "назырова": "Назырова Айжан Есболовна",
    "максутова": "Максутова Кундыз Мухтаровна",
    "махсутова": "Максутова Кундыз Мухтаровна",
    "кадеркеева": "Кадеркеева Зульфия Кенесовна",
    "сауханова": "Сауханова Мағрипа Сергазиевна",
    "елибаева": "Елибаева Газиза Казбековна",
    "садвакасов р": "Садвакасов Рамазан Маратович",
    "құрманбай": "Құрманбай Әлішер Шерубайұлы",
    "курманбай": "Құрманбай Әлішер Шерубайұлы",
    "алишер курманбай": "Құрманбай Әлішер Шерубайұлы",
    "шынатай": "Шынатай Гүлнар",
    "бахадирова": "Бахадирова Гулназ Бекуалыкызы",
    "алимбекова": "Алимбекова Назым",
    "каманур": "Каманур Үнзила",
    "кусепова": "Кусепова Лаззат Тұңғышбайқызы",
    "амангелді": "Амангелді Нұрзада",
    "амангелди": "Амангелді Нұрзада",
    "сапарходжаев": "Сапарходжаев Нурбек Пажарбекович",
    "сапарходжаевт": "Сапарходжаев Нурбек Пажарбекович",
    "омарбекова": "Омарбекова Асель Сайлаубековна",
    "құрметқан": "Құрметқан Тұрдыбек",
    "курметкан": "Құрметқан Тұрдыбек",
    "тұрдыбек қ": "Құрметқан Тұрдыбек",
    "турдыбек к": "Құрметқан Тұрдыбек",
    "даркей": "Даркей Жанболат",
    "абишева": "Абишева Гульсипат Кайыргаликызы",
    "әлмахан": "Әлмахан Сымбат",
    "алмахан": "Әлмахан Сымбат",
    "куспанов": "Куспанов Ескендир Рустамович",
    "bijeesh": "Bijeesh Kozhikkodan Veettil",
    "yusuf marina": "Yusuf Marina",
    "yusoff marina": "Yusuf Marina",
    "martin strecker": "Martin Strecker",
    "заруб конс": "Шетелдік кеңесшілер (Докторантура)",
    "бекманова": "Бекманова Гулмира Тлеубердиевна",
    "турсынова": "Турсынова Н.А.",
    "ергеш": "Ергеш Бану",
    "жолдасова": "Жолдасова Ш.Ш.",
    "сабырова": "Сабырова Мөлдір Ерғазықызы",
    "орынбай": "Орынбай Л.",
    "садвакасова куралай": "Садвакасова Куралай Жанжигитовна",
    "әбдібаев": "Әбдібаев Жанұзақ Архабайұлы",
}


def load_rooms_catalog(path: Path = ROOMS_CATALOG_PATH) -> List[RoomItem]:
    """Load canonical 150-room catalog, generating it if absent."""
    if not path.exists():
        export_rooms_catalog(path)
    data = json.loads(path.read_text(encoding="utf-8"))
    return [RoomItem(**item) for item in data]


def _is_excel_error(val: Any) -> bool:
    if not isinstance(val, str):
        return False
    return val.strip().upper() in EXCEL_ERROR_TOKENS


def _to_float(val: Any, default: float = 0.0) -> float:
    if val is None or isinstance(val, bool):
        return default
    if isinstance(val, (int, float)):
        return float(val)
    text = str(val).strip().replace(",", ".")
    if not text or _is_excel_error(text):
        return default
    m = re.search(r"-?\d+(?:\.\d+)?", text)
    if not m:
        return default
    try:
        return float(m.group(0))
    except ValueError:
        return default


def _to_int(val: Any, default: int = 0) -> int:
    return int(round(_to_float(val, float(default))))


def _clean_str(val: Any) -> str:
    if val is None:
        return ""
    s = str(val).replace("\xa0", " ").strip()
    s = re.sub(r"\s+", " ", s)
    return s


def _fold_text(text: str) -> str:
    s = text.lower().strip()
    s = re.sub(r"вакансия\s*\(([^)]+)\)", r"\1", s)
    s = re.sub(r"\([^)]*\)", " ", s)
    s = re.sub(r"\b(last|препод-исслед|профессор|доцент|ставка|\d+)\b", " ", s)
    s = s.replace(")", " ").replace("(", " ").replace(".", " ").replace(",", " ")
    s = s.translate(KAZ_TO_RUS_MAP)
    s = re.sub(r"\s+", " ", s).strip()
    return s


def _make_short_name(full_name: str) -> str:
    parts = full_name.strip().split()
    if len(parts) == 3 and not any(ord(c) < 128 for c in parts[0]):
        return f"{parts[0]} {parts[1][0]}.{parts[2][0]}."
    if len(parts) == 2 and not any(ord(c) < 128 for c in parts[0]):
        return f"{parts[0]} {parts[1][0]}."
    return full_name


class TeacherNormalizer:
    """Resolve abbreviated/variant teacher names to canonical roster full names."""

    def __init__(self) -> None:
        self.canonical_by_folded: Dict[str, str] = {}
        self.canonical_list: List[str] = []
        for canonical in set(TEACHER_ALIASES.values()):
            self.register(canonical)

    def register(self, full_name: str) -> str:
        clean = _clean_str(full_name)
        m_vac = re.match(r"^вакансия\s*\(([^)]+)\)$", clean, flags=re.IGNORECASE)
        if m_vac:
            inner = _clean_str(m_vac.group(1))
            if "докторантура" in inner.lower() or "грант" in inner.lower():
                clean = f"Вакансия ({inner})"
            else:
                clean = inner
        folded = _fold_text(clean)
        if folded and folded not in self.canonical_by_folded:
            self.canonical_by_folded[folded] = clean
        if clean and clean not in self.canonical_list:
            self.canonical_list.append(clean)
        return clean

    def normalize(self, raw_name: str) -> Tuple[str, bool]:
        """Return (canonical_name, was_matched)."""
        clean = _clean_str(raw_name)
        if not clean or clean == "-":
            return "", False

        m_vac = re.match(r"^вакансия\s*\(([^)]+)\)$", clean, flags=re.IGNORECASE)
        if m_vac:
            inner = _clean_str(m_vac.group(1))
            if "докторантура" in inner.lower() or "грант" in inner.lower():
                return f"Вакансия ({inner})", True
            clean = inner

        folded = _fold_text(clean)
        if not folded:
            return clean, False

        if folded in self.canonical_by_folded:
            return self.canonical_by_folded[folded], True

        # Check explicit alias table (longest prefix match first)
        for key, canonical in sorted(TEACHER_ALIASES.items(), key=lambda kv: -len(kv[0])):
            key_f = _fold_text(key)
            if key_f and (folded == key_f or folded.startswith(key_f) or key_f in folded):
                # Avoid colliding Садвакасов Р.М. vs Садвакасова Куралай
                if key_f == "садвакасов р" and "курала" in folded:
                    continue
                return canonical, True

        # Token/surname fallback against registered staff
        tokens = folded.split()
        if tokens:
            first_tok = tokens[0]
            if len(first_tok) >= 4:
                for cand in self.canonical_list:
                    cand_tokens = _fold_text(cand).split()
                    if not cand_tokens:
                        continue
                    if first_tok == cand_tokens[0] or (
                        len(tokens) >= 2 and tokens[1] == cand_tokens[0]
                    ):
                        # Disambiguate surnames with multiple staff if initials provided
                        if len(tokens) >= 2 and len(cand_tokens) >= 2:
                            if tokens[1][0] == cand_tokens[1][0] or tokens[0][0] == cand_tokens[1][0]:
                                return cand, True
                        else:
                            return cand, True

        return clean, False


def _normalize_group_token(token: str) -> str:
    """Normalize Cyrillic lookalikes in group codes (e.g., В057 -> B057, М094 -> M094)."""
    t = _clean_str(token)
    if not t:
        return ""
    # Replace leading Cyrillic B/M/D lookalikes with ASCII
    lookalikes = {"В": "B", "М": "M", "А": "A", "С": "C", "Е": "E", "К": "K", "О": "O", "Р": "P", "Т": "T", "Х": "X"}
    if t[0] in lookalikes:
        t = lookalikes[t[0]] + t[1:]
    return t


def parse_group_tokens(group_str: str) -> List[str]:
    """Split comma/newline-separated group strings into atomic group codes."""
    raw = _clean_str(group_str)
    if not raw:
        return ["DEFAULT-GROUP"]
    parts = [p.strip() for p in re.split(r"[,;\n]+", raw) if p.strip()]
    tokens: List[str] = []
    prefix = ""
    for part in parts:
        norm = _normalize_group_token(part)
        if re.match(r"^[A-Z]\d{3}-", norm):
            m = re.match(r"^([A-Z]\d{3}-\d{4}-)", norm)
            if m:
                prefix = m.group(1)
            tokens.append(norm)
        elif prefix and re.match(r"^\d{2}-\d{2}$", norm):
            tokens.append(f"{prefix}{norm}")
        else:
            tokens.append(norm)
    return tokens or [raw]


def resolve_room_numbers(
    raw_rooms: Any,
    room_lookup: Dict[int, List[RoomItem]],
    warnings: List[ValidationWarning],
    source: str,
    row_ref: str,
    seen_unmapped: set[str],
) -> Tuple[List[int], List[str]]:
    """Map room numbers like '103, 113, 404, 405, 407, 408, 414, 508' to catalog room IDs."""
    text = _clean_str(raw_rooms)
    if not text:
        return [], []
    if "лек" in text.lower():
        return [], []

    nums = [int(n) for n in re.findall(r"\b\d{3}\b", text)]
    room_ids: List[str] = []
    for num in nums:
        candidates = room_lookup.get(num)
        if not candidates:
            key = f"{source}:{num}"
            if key not in seen_unmapped:
                seen_unmapped.add(key)
                warnings.append(
                    ValidationWarning(
                        code="UNMAPPED_ROOM",
                        severity="warning",
                        source=source,
                        message=(
                            f"Кабинет {num} из Excel отсутствует в эталонном каталоге "
                            f"SampleData.kt (150 аудиторий) и пропущен в preferredRooms."
                        ),
                        rawValue=str(num),
                        rowRef=row_ref,
                    )
                )
            continue
        # Prefer FIT building for department lab/practice pools
        fit_match = [r for r in candidates if r.building == "FIT"]
        chosen = fit_match[0] if fit_match else candidates[0]
        if chosen.id not in room_ids:
            room_ids.append(chosen.id)
    return nums, room_ids


def parse_teacher_allocations(
    raw_cell: Any,
    expected_subgroups: int,
    normalizer: TeacherNormalizer,
    warnings: List[ValidationWarning],
    source: str,
    row_ref: str,
) -> List[Tuple[str, str, int]]:
    """Parse cells like 'Жеткенбай Л. (1 подгр) Шынатай Г. (1 подгр)' into [(canonical, raw, count)]."""
    text = _clean_str(raw_cell)
    if not text:
        return []

    # Pattern: "<teacher name> (<count> подгр|гр|группа|поток)"
    pattern = re.compile(
        r"([^()]+?)\s*\(\s*(\d+)\s*(?:подгр\.?|группа|гр\.?|поток)\s*\)\)?",
        flags=re.IGNORECASE,
    )
    matches = list(pattern.finditer(text))
    results: List[Tuple[str, str, int]] = []
    if matches:
        for m in matches:
            raw_t = _clean_str(m.group(1)).strip(",;")
            cnt = max(1, int(m.group(2)))
            canon, matched = normalizer.normalize(raw_t)
            if canon and not matched:
                warnings.append(
                    ValidationWarning(
                        code="UNMAPPED_TEACHER",
                        severity="warning",
                        source=source,
                        message=f"Не найдено точное сопоставление для преподавателя '{raw_t}'.",
                        rawValue=raw_t,
                        rowRef=row_ref,
                    )
                )
            if canon:
                results.append((canon, raw_t, cnt))
        # Adjust if Excel annotated '(1 группа)' for multi-subgroup lab or minor typo
        total_cnt = sum(c for _, _, c in results)
        if expected_subgroups > total_cnt and len(results) == 1:
            t_canon, t_raw, _ = results[0]
            results = [(t_canon, t_raw, expected_subgroups)]
        return results

    # Fallback: single teacher string without count annotation
    raw_t = text.strip(",;")
    canon, matched = normalizer.normalize(raw_t)
    if canon and not matched:
        warnings.append(
            ValidationWarning(
                code="UNMAPPED_TEACHER",
                severity="warning",
                source=source,
                message=f"Не найдено точное сопоставление для преподавателя '{raw_t}'.",
                rawValue=raw_t,
                rowRef=row_ref,
            )
        )
    return [(canon, raw_t, max(1, expected_subgroups))] if canon else []


def _parse_staff_and_volume_wb(
    wb: openpyxl.Workbook,
    filename: str,
    normalizer: TeacherNormalizer,
    warnings: List[ValidationWarning],
) -> Tuple[List[StaffMember], List[WorkloadItem], Dict[str, int]]:
    """Parse 'ппс 2024 (общ)', 'заруб.проф', 'ТИИ-1', and 'ТИИ-2'."""
    staff_accum: Dict[str, Dict[str, Any]] = {}

    def ensure_staff(name: str, pos: str, cat: str) -> Dict[str, Any]:
        canon, matched = normalizer.normalize(name)
        if not canon:
            canon = _clean_str(name)
        canon = normalizer.register(canon)
        entry = staff_accum.get(canon)
        if entry is None:
            entry = {
                "fullName": canon,
                "position": pos or "Преподаватель",
                "category": cat,
                "fte": 0.0,
                "aut_cl": 0.0,
                "aut_nc": 0.0,
                "spr_cl": 0.0,
                "spr_nc": 0.0,
            }
            staff_accum[canon] = entry
        else:
            if cat == "main" and entry["category"] == "internal_overtime":
                entry["category"] = "main"
            if cat == "main" and pos:
                entry["position"] = pos
        if not matched and "вакансия" not in name.lower():
            pass
        return entry

    # 1) Parse 'ппс 2024 (общ)'
    if "ппс 2024 (общ)" in wb.sheetnames:
        ws = wb["ппс 2024 (общ)"]
        current_cat = "main"
        for r in range(1, ws.max_row + 1):
            a_val = _clean_str(ws.cell(r, 1).value)
            b_val = _clean_str(ws.cell(r, 2).value)
            b_low = b_val.lower()
            if "а) негізгі" in b_low or "а) негізгі" in a_val.lower():
                current_cat = "main"
                continue
            if "б) " in b_low and "ішкі" in b_low:
                current_cat = "internal_overtime"
                continue
            if "в) " in b_low and "сыртқы" in b_low:
                current_cat = "external"
                continue
            if not b_val or a_val.lower().startswith("барлығы") or a_val.startswith("№"):
                continue
            if not re.match(r"^\d+$", a_val):
                continue

            pos = _clean_str(ws.cell(r, 4).value) or "Преподаватель"
            fte = _to_float(ws.cell(r, 5).value, 0.0)
            aut_cl = _to_float(ws.cell(r, 6).value, 0.0)
            aut_nc = _to_float(ws.cell(r, 7).value, 0.0)
            spr_cl = _to_float(ws.cell(r, 8).value, 0.0)
            spr_nc = _to_float(ws.cell(r, 9).value, 0.0)
            # Only add if teacher has vacancy or real FTE/credits
            entry = ensure_staff(b_val, pos, current_cat)
            entry["fte"] += fte
            entry["aut_cl"] += aut_cl
            entry["aut_nc"] += aut_nc
            entry["spr_cl"] += spr_cl
            entry["spr_nc"] += spr_nc

    # 2) Parse 'заруб.проф'
    if "заруб.проф" in wb.sheetnames:
        ws = wb["заруб.проф"]
        for r in range(6, 15):
            a_val = _clean_str(ws.cell(r, 1).value)
            b_val = _clean_str(ws.cell(r, 2).value)
            if not re.match(r"^\d+$", a_val) or not b_val:
                continue
            if "барлығы" in a_val.lower():
                break
            pos = _clean_str(ws.cell(r, 5).value) or "профессор"
            fte = _to_float(ws.cell(r, 6).value, 0.0)
            aut_tot = _to_float(ws.cell(r, 7).value, 0.0)
            spr_tot = _to_float(ws.cell(r, 8).value, 0.0)
            entry = ensure_staff(b_val, pos, "foreign")
            entry["fte"] += fte
            entry["aut_cl"] += aut_tot
            entry["spr_cl"] += spr_tot

    staff_list: List[StaffMember] = []
    for idx, entry in enumerate(staff_accum.values(), start=1):
        staff_list.append(
            compute_staff_fte_balance(
                full_name=entry["fullName"],
                short_name=_make_short_name(entry["fullName"]),
                staff_id=f"p-{idx:02d}",
                position=entry["position"],
                fte=entry["fte"],
                category=entry["category"],
                autumn_classroom=entry["aut_cl"],
                autumn_non_classroom=entry["aut_nc"],
                spring_classroom=entry["spr_cl"],
                spring_non_classroom=entry["spr_nc"],
            )
        )

    # 3) Parse 'ТИИ-1' (sem 1) and 'ТИИ-2' (sem 2) workload items + extract student lookup for Minor
    workload_items: List[WorkloadItem] = []
    minor_students_by_disc: Dict[str, int] = {}

    for sheet_name, semester in (("ТИИ-1", 1), ("ТИИ-2", 2)):
        if sheet_name not in wb.sheetnames:
            continue
        ws = wb[sheet_name]
        shift = 1 if sheet_name == "ТИИ-2" else 0  # ТИИ-2 has extra column A='№'

        # Header row 3 contains teacher columns starting after 'Всего' (AB on ТИИ-1, AC on ТИИ-2)
        total_col = 28 + shift  # AB=28, AC=29
        teacher_cols: Dict[int, str] = {}
        err_cells = 0
        for c in range(total_col + 2, ws.max_column + 1):
            raw_hdr = ws.cell(3, c).value
            if _is_excel_error(raw_hdr):
                err_cells += 1
                continue
            hdr = _clean_str(raw_hdr)
            if not hdr or hdr.lower() in ("всего", "итого", "барлығы"):
                continue
            canon, _ = normalizer.normalize(hdr)
            teacher_cols[c] = canon or hdr

        if err_cells:
            warnings.append(
                ValidationWarning(
                    code="FORMULA_ERROR_VALUE",
                    severity="warning",
                    source=f"{filename}:{sheet_name}",
                    message=f"Обнаружено {err_cells} ячеек с ошибкой формул в шапке листа {sheet_name}.",
                )
            )

        current_level = "bachelor"
        for r in range(6, ws.max_row + 1):
            disc = _clean_str(ws.cell(r, 2 + shift).value)
            comp = _clean_str(ws.cell(r, 1 + shift).value)
            row_check = (comp + " " + disc).lower()

            if "магистратура" in row_check and not _to_float(ws.cell(r, 8 + shift).value):
                current_level = "master"
                continue
            if "докторантура" in row_check and not _to_float(ws.cell(r, 8 + shift).value):
                current_level = "phd"
                continue
            if "minor" in row_check:
                row_level = "minor"
            elif re.match(r"^\d+\s*курс$", disc.lower()):
                continue
            elif any(skip in row_check for skip in ("итого", "барлығы", "всего по", "олимпиада", "курс")):
                if not _to_float(ws.cell(r, total_col).value):
                    continue
                row_level = current_level
            else:
                row_level = current_level

            if not disc:
                continue

            students = _to_int(ws.cell(r, 8 + shift).value, 0)
            lectures = _to_float(ws.cell(r, 12 + shift).value, 0.0)
            practices = _to_float(ws.cell(r, 15 + shift).value, 0.0)
            labs = _to_float(ws.cell(r, 18 + shift).value, 0.0)
            studio = _to_float(ws.cell(r, 21 + shift).value, 0.0)
            srop = _to_float(ws.cell(r, 22 + shift).value, 0.0)
            ctrl = _to_float(ws.cell(r, 23 + shift).value, 0.0)
            rk = _to_float(ws.cell(r, 24 + shift).value, 0.0)
            exam = _to_float(ws.cell(r, 25 + shift).value, 0.0)
            coursework = _to_float(ws.cell(r, 26 + shift).value, 0.0)
            other_nc = _to_float(ws.cell(r, 27 + shift).value, 0.0)
            row_total = _to_float(ws.cell(r, total_col).value, 0.0)

            classroom = round(lectures + practices + labs + studio, 4)
            non_classroom = round(srop + ctrl + rk + exam + coursework + other_nc, 4)
            if row_total <= 0.0 and classroom <= 0.0 and non_classroom <= 0.0:
                continue

            if "minor" in disc.lower() and students > 0:
                minor_students_by_disc[_fold_text(disc)] = students

            allocs: Dict[str, float] = {}
            for c_idx, t_name in teacher_cols.items():
                val = _to_float(ws.cell(r, c_idx).value, 0.0)
                if val > 0:
                    allocs[t_name] = round(allocs.get(t_name, 0.0) + val, 4)

            workload_items.append(
                WorkloadItem(
                    id=f"wl-{sheet_name.lower()}-r{r}",
                    semester=semester,
                    level=row_level if row_level in ("bachelor", "master", "phd", "minor") else "other",
                    specialty=_clean_str(ws.cell(r, 4 + shift).value),
                    discipline=disc,
                    groupName=_clean_str(ws.cell(r, 3 + shift).value),
                    students=students,
                    streams=_to_float(ws.cell(r, 11 + shift).value, 0.0),
                    groups=_to_float(ws.cell(r, 14 + shift).value, 0.0),
                    subgroups=_to_float(ws.cell(r, 17 + shift).value, 0.0),
                    planLecture=_to_float(ws.cell(r, 10 + shift).value, 0.0),
                    planPractice=_to_float(ws.cell(r, 13 + shift).value, 0.0),
                    planLab=_to_float(ws.cell(r, 16 + shift).value, 0.0),
                    lectures=lectures,
                    practices=practices,
                    labs=labs,
                    srop=srop,
                    exam=exam,
                    coursework=coursework,
                    normControl=ctrl + rk,
                    diploma=other_nc if "диплом" in disc.lower() or "бітіру" in disc.lower() else 0.0,
                    mgrw=other_nc if "магистр" in disc.lower() or "мғзж" in disc.lower() else 0.0,
                    dgrw=other_nc if "доктор" in disc.lower() or "дғзж" in disc.lower() else 0.0,
                    prodPractice=other_nc if "өндіріс" in disc.lower() or "производ" in disc.lower() else 0.0,
                    pedPractice=other_nc if "педагог" in disc.lower() else 0.0,
                    gac=other_nc if "гак" in disc.lower() or "қорыт" in disc.lower() or "қа" in disc.lower() else 0.0,
                    classroomCredits=classroom,
                    nonClassroomCredits=non_classroom,
                    totalCredits=round(row_total if row_total > 0 else classroom + non_classroom, 4),
                    teacherAllocations=allocs,
                    rawRowRef=f"{sheet_name}!R{r}",
                )
            )

    return staff_list, workload_items, minor_students_by_disc


def _parse_supervision_wb(
    wb: openpyxl.Workbook,
    normalizer: TeacherNormalizer,
    warnings: List[ValidationWarning],
) -> List[SupervisionEntry]:
    """Parse 'Жетекшілер 2026-2026.xlsx' ('Жетекшілік')."""
    sheet_name = "Жетекшілік" if "Жетекшілік" in wb.sheetnames else wb.sheetnames[0]
    ws = wb[sheet_name]
    entries: List[SupervisionEntry] = []
    for r in range(5, ws.max_row + 1):
        a_val = _clean_str(ws.cell(r, 1).value)
        raw_name = _clean_str(ws.cell(r, 2).value)
        if not raw_name or "барлығы" in a_val.lower() or "барлығы" in raw_name.lower():
            continue
        if not re.match(r"^\d+$", a_val):
            continue

        canon, matched = normalizer.normalize(raw_name)
        if not matched:
            warnings.append(
                ValidationWarning(
                    code="UNMAPPED_TEACHER",
                    severity="warning",
                    source=f"Жетекшілер:{sheet_name}",
                    message=f"Не сопоставлен руководитель '{raw_name}'.",
                    rawValue=raw_name,
                    rowRef=f"{sheet_name}!R{r}",
                )
            )
        bac3 = _to_float(ws.cell(r, 5).value) + _to_float(ws.cell(r, 6).value)
        bac4 = (
            _to_float(ws.cell(r, 7).value)
            + _to_float(ws.cell(r, 8).value)
            + _to_float(ws.cell(r, 9).value)
            + _to_float(ws.cell(r, 10).value)
        )
        mas1 = _to_float(ws.cell(r, 11).value)
        mas2 = _to_float(ws.cell(r, 12).value)
        phd1 = _to_float(ws.cell(r, 13).value)
        phd2 = _to_float(ws.cell(r, 14).value) + _to_float(ws.cell(r, 15).value)
        phd3 = _to_float(ws.cell(r, 16).value) + _to_float(ws.cell(r, 17).value)
        total = round(bac3 + bac4 + mas1 + mas2 + phd1 + phd2 + phd3, 2)
        entries.append(
            SupervisionEntry(
                teacher=canon or raw_name,
                rawTeacher=raw_name,
                degree=_clean_str(ws.cell(r, 3).value) or None,
                position=_clean_str(ws.cell(r, 4).value) or None,
                bachelor3=bac3,
                bachelor4=bac4,
                master1=mas1,
                master2=mas2,
                phd1=phd1,
                phd2=phd2,
                phd3=phd3,
                totalStudents=total,
            )
        )
    return entries


def _validate_individual_loads_wb(
    wb: openpyxl.Workbook,
    filename: str,
    normalizer: TeacherNormalizer,
    warnings: List[ValidationWarning],
) -> int:
    """Validate all teacher tabs in individual workloads workbook without crashing on #REF!/external links."""
    broken_sheets: List[str] = []
    for sheet_name in wb.sheetnames:
        ws = wb[sheet_name]
        normalizer.normalize(sheet_name)
        err_count = 0
        for r in range(1, min(ws.max_row, 80) + 1):
            for c in range(1, min(ws.max_column, 35) + 1):
                if _is_excel_error(ws.cell(r, c).value):
                    err_count += 1
        if err_count > 0:
            broken_sheets.append(f"{sheet_name} ({err_count})")

    if broken_sheets:
        warnings.append(
            ValidationWarning(
                code="INDIVIDUAL_WB_FORMULA_ERRORS",
                severity="warning",
                source=filename,
                message=(
                    f"В книге индивидуальных нагрузок ({len(wb.sheetnames)} листов) найдены кэшированные ошибки формул "
                    f"(#REF!/#NAME?) на {len(broken_sheets)} листах: {', '.join(broken_sheets[:8])}"
                    + ("..." if len(broken_sheets) > 8 else "")
                ),
            )
        )
    return len(wb.sheetnames)


def _infer_section_context(
    divider_text: str,
    sheet_name: str,
    cur_sem: int,
    cur_course: int,
    cur_level: str,
) -> Tuple[int, int, str]:
    txt = divider_text.lower()
    level = cur_level
    if "магистр" in sheet_name.lower() or "7м" in txt or "7m" in txt:
        level = "master"
    elif "доктор" in sheet_name.lower() or "8d" in txt or "8д" in txt:
        level = "phd"
    elif "minor" in txt or "биотех" in txt:
        level = "minor"
    elif "6в" in txt or "6b" in txt:
        level = "bachelor"

    course = cur_course
    m_course = re.search(r"(\d)\s*курс", txt)
    if m_course:
        course = int(m_course.group(1))

    sem = cur_sem
    m_sem = re.search(r"(\d)\s*семестр", txt)
    if m_sem:
        sem_num = int(m_sem.group(1))
        sem = 1 if sem_num % 2 == 1 else 2

    return sem, course, level


def _parse_schedule_wb(
    wb: openpyxl.Workbook,
    filename: str,
    room_lookup: Dict[int, List[RoomItem]],
    max_lecture_capacity: int,
    normalizer: TeacherNormalizer,
    minor_students_by_disc: Dict[str, int],
    warnings: List[ValidationWarning],
) -> List[ScheduleSession]:
    """Parse График workbook into atomic 1-hour schedulable ScheduleSession items."""
    sessions: List[ScheduleSession] = []
    seen_unmapped_rooms: set[str] = set()

    for sheet_name in wb.sheetnames:
        ws = wb[sheet_name]
        sh_low = sheet_name.lower()
        default_level = "master" if "магистр" in sh_low else ("phd" if "доктор" in sh_low else "bachelor")
        cur_sem = 1
        cur_course = 2 if ("2 курс" in sh_low or "2-3-4" in filename) else 1
        cur_level = default_level

        has_labs = default_level in ("bachelor", "minor")

        for r in range(11, ws.max_row + 1):
            a_val = _clean_str(ws.cell(r, 1).value)
            b_val = _clean_str(ws.cell(r, 2).value)
            d_val = _clean_str(ws.cell(r, 4).value)

            # Stop before footer signatures
            f_val = _clean_str(ws.cell(r, 6).value).lower()
            if "декан" in f_val or "зав. кафедр" in f_val or "м.п." in d_val.lower():
                break

            # Detect section divider row (non-empty col A containing 'курс' / 'семестр' / cipher and empty col B)
            if a_val and not b_val and (
                "курс" in a_val.lower() or "семестр" in a_val.lower() or "8d" in a_val.lower()
            ):
                cur_sem, cur_course, cur_level = _infer_section_context(
                    a_val, sheet_name, cur_sem, cur_course, default_level
                )
                continue

            if not b_val:
                continue

            row_ref = f"{sheet_name}!R{r}"
            row_level = "minor" if "minor" in b_val.lower() else cur_level
            raw_group = _clean_str(ws.cell(r, 7).value) or d_val
            group_tokens = parse_group_tokens(raw_group)

            raw_students = ws.cell(r, 8).value
            students = _to_int(raw_students, 0)
            if students <= 0:
                students = minor_students_by_disc.get(_fold_text(b_val), 10)
                warnings.append(
                    ValidationWarning(
                        code="MISSING_STUDENT_COUNT",
                        severity="warning",
                        source=f"{filename}:{sheet_name}",
                        message=(
                            f"Пустое поле 'Кол-во человек' для '{b_val}' ({raw_group}); "
                            f"использовано значение {students}."
                        ),
                        rawValue=str(raw_students),
                        rowRef=row_ref,
                    )
                )

            lec_hrs = _to_int(ws.cell(r, 9).value, 0)
            lec_teacher_raw = _clean_str(ws.cell(r, 10).value)
            lec_rooms_raw = _clean_str(ws.cell(r, 12).value)

            prac_hrs = _to_int(ws.cell(r, 13).value, 0)
            prac_teacher_raw = _clean_str(ws.cell(r, 14).value)
            prac_rooms_raw = _clean_str(ws.cell(r, 15).value)

            lab_subgroups = _to_int(ws.cell(r, 16).value, 0) if has_labs else 0
            lab_hrs = _to_int(ws.cell(r, 17).value, 0) if has_labs else 0
            lab_teacher_raw = _clean_str(ws.cell(r, 18).value) if has_labs else ""
            lab_rooms_raw = _clean_str(ws.cell(r, 19).value) if has_labs else ""

            # Warn if teacher given without hours (e.g., Minor rows may omit or keep 0)
            if lec_teacher_raw and lec_hrs == 0 and prac_hrs == 0 and lab_hrs == 0:
                warnings.append(
                    ValidationWarning(
                        code="ZERO_HOURS_WITH_TEACHER",
                        severity="warning",
                        source=f"{filename}:{sheet_name}",
                        message=f"Указан преподаватель '{lec_teacher_raw}' без часов для '{b_val}'.",
                        rawValue=lec_teacher_raw,
                        rowRef=row_ref,
                    )
                )

            # 1) LECTURES (with safe stream splitting if students > max campus lecture capacity 70)
            if lec_hrs > 0 and lec_teacher_raw:
                t_allocs = parse_teacher_allocations(
                    lec_teacher_raw, 1, normalizer, warnings, f"{filename}:{sheet_name}", row_ref
                )
                lec_nums, lec_room_ids = resolve_room_numbers(
                    lec_rooms_raw, room_lookup, warnings, f"{filename}:{sheet_name}", row_ref, seen_unmapped_rooms
                )
                lec_teacher = t_allocs[0][0] if t_allocs else lec_teacher_raw

                # Split stream lectures exceeding max room capacity (e.g. 74 > 70) proportionally across group tokens
                if students > max_lecture_capacity:
                    n_splits = math.ceil(students / max_lecture_capacity)
                    warnings.append(
                        ValidationWarning(
                            code="STREAM_SPLIT_CAPACITY",
                            severity="info",
                            source=f"{filename}:{sheet_name}",
                            message=(
                                f"Поточная лекция '{b_val}' ({students} студ. > макс. вместимости "
                                f"{max_lecture_capacity}) разделена на {n_splits} подпотока для соблюдения capacity >= students."
                            ),
                            rawValue=str(students),
                            rowRef=row_ref,
                        )
                    )
                    base_per_split = students // n_splits
                    rem = students % n_splits
                    for s_idx in range(n_splits):
                        sub_students = base_per_split + (1 if s_idx < rem else 0)
                        if len(group_tokens) >= n_splits:
                            chunk_size = math.ceil(len(group_tokens) / n_splits)
                            sub_groups = group_tokens[s_idx * chunk_size : (s_idx + 1) * chunk_size]
                        else:
                            sub_groups = group_tokens
                        for h_idx in range(1, lec_hrs + 1):
                            sessions.append(
                                ScheduleSession(
                                    id=f"s{cur_sem}-{len(sessions)+1:04d}-lec-p{s_idx+1}-h{h_idx}",
                                    semester=cur_sem,
                                    course=cur_course,
                                    level=row_level,
                                    specialty=d_val,
                                    discipline=b_val,
                                    sessionType="lecture",
                                    groupName=", ".join(sub_groups),
                                    groupTokens=sub_groups,
                                    subgroupIndex=None,
                                    subgroupsTotal=1,
                                    students=students,
                                    effectiveStudents=sub_students,
                                    hoursPerWeek=lec_hrs,
                                    hourIndex=h_idx,
                                    teacher=lec_teacher,
                                    rawTeacher=lec_teacher_raw,
                                    preferredRoomNumbers=lec_nums,
                                    preferredRooms=lec_room_ids,
                                    sourceSheet=f"{filename}:{sheet_name}:R{r}",
                                )
                            )
                else:
                    for h_idx in range(1, lec_hrs + 1):
                        sessions.append(
                            ScheduleSession(
                                id=f"s{cur_sem}-{len(sessions)+1:04d}-lec-h{h_idx}",
                                semester=cur_sem,
                                course=cur_course,
                                level=row_level,
                                specialty=d_val,
                                discipline=b_val,
                                sessionType="lecture",
                                groupName=", ".join(group_tokens),
                                groupTokens=group_tokens,
                                subgroupIndex=None,
                                subgroupsTotal=1,
                                students=students,
                                effectiveStudents=students,
                                hoursPerWeek=lec_hrs,
                                hourIndex=h_idx,
                                teacher=lec_teacher,
                                rawTeacher=lec_teacher_raw,
                                preferredRoomNumbers=lec_nums,
                                preferredRooms=lec_room_ids,
                                sourceSheet=f"{filename}:{sheet_name}:R{r}",
                            )
                        )

            # 2) PRACTICES (split across multi-teacher assignments or multi-groups if needed)
            if prac_hrs > 0 and prac_teacher_raw:
                prac_nums, prac_room_ids = resolve_room_numbers(
                    prac_rooms_raw, room_lookup, warnings, f"{filename}:{sheet_name}", row_ref, seen_unmapped_rooms
                )
                t_allocs = parse_teacher_allocations(
                    prac_teacher_raw, 1, normalizer, warnings, f"{filename}:{sheet_name}", row_ref
                )
                n_units = len(t_allocs) if len(t_allocs) > 1 else 1
                if len(t_allocs) == 1 and len(group_tokens) > 1 and students > max_lecture_capacity:
                    # Large multi-group practice like 74 students -> run per group if capacity needs it
                    n_units = len(group_tokens)
                unit_students = max(1, math.ceil(students / n_units))
                expanded_teachers: List[Tuple[str, str]] = []
                for canon, raw_t, cnt in t_allocs:
                    expanded_teachers.extend([(canon, raw_t)] * cnt)
                if len(expanded_teachers) < n_units:
                    expanded_teachers.extend([expanded_teachers[0]] * (n_units - len(expanded_teachers)))

                for u_idx in range(n_units):
                    t_canon, t_raw = expanded_teachers[u_idx]
                    u_groups = (
                        [group_tokens[u_idx % len(group_tokens)]]
                        if n_units > 1 and len(group_tokens) >= n_units
                        else group_tokens
                    )
                    for h_idx in range(1, prac_hrs + 1):
                        sessions.append(
                            ScheduleSession(
                                id=f"s{cur_sem}-{len(sessions)+1:04d}-prac-g{u_idx+1}-h{h_idx}",
                                semester=cur_sem,
                                course=cur_course,
                                level=row_level,
                                specialty=d_val,
                                discipline=b_val,
                                sessionType="practice",
                                groupName=", ".join(u_groups),
                                groupTokens=u_groups,
                                subgroupIndex=(u_idx + 1) if n_units > 1 else None,
                                subgroupsTotal=n_units,
                                students=students,
                                effectiveStudents=unit_students,
                                hoursPerWeek=prac_hrs,
                                hourIndex=h_idx,
                                teacher=t_canon,
                                rawTeacher=t_raw,
                                preferredRoomNumbers=prac_nums,
                                preferredRooms=prac_room_ids,
                                sourceSheet=f"{filename}:{sheet_name}:R{r}",
                            )
                        )

            # 3) LABS (split strictly into sub-groups with subgroup_students = ceil(students / subgroups))
            if lab_hrs > 0 and lab_teacher_raw:
                total_subgroups = max(1, lab_subgroups)
                lab_nums, lab_room_ids = resolve_room_numbers(
                    lab_rooms_raw, room_lookup, warnings, f"{filename}:{sheet_name}", row_ref, seen_unmapped_rooms
                )
                t_allocs = parse_teacher_allocations(
                    lab_teacher_raw, total_subgroups, normalizer, warnings, f"{filename}:{sheet_name}", row_ref
                )
                expanded_teachers = []
                for canon, raw_t, cnt in t_allocs:
                    expanded_teachers.extend([(canon, raw_t)] * cnt)
                if not expanded_teachers:
                    expanded_teachers = [(lab_teacher_raw, lab_teacher_raw)] * total_subgroups
                while len(expanded_teachers) < total_subgroups:
                    expanded_teachers.append(expanded_teachers[-1])
                expanded_teachers = expanded_teachers[:total_subgroups]

                sg_students = max(1, math.ceil(students / total_subgroups))

                # Assign each subgroup to its parent academic group token round-robin
                for sg_idx in range(total_subgroups):
                    t_canon, t_raw = expanded_teachers[sg_idx]
                    parent_group = group_tokens[sg_idx % len(group_tokens)]
                    # Subgroup index local to its parent academic group (1 or 2 usually)
                    local_sg = (sg_idx // len(group_tokens)) + 1
                    for h_idx in range(1, lab_hrs + 1):
                        sessions.append(
                            ScheduleSession(
                                id=f"s{cur_sem}-{len(sessions)+1:04d}-lab-sg{sg_idx+1}-h{h_idx}",
                                semester=cur_sem,
                                course=cur_course,
                                level=row_level,
                                specialty=d_val,
                                discipline=b_val,
                                sessionType="lab",
                                groupName=f"{parent_group} (подгр. {local_sg})",
                                groupTokens=[parent_group],
                                subgroupIndex=local_sg,
                                subgroupsTotal=total_subgroups,
                                students=students,
                                effectiveStudents=sg_students,
                                hoursPerWeek=lab_hrs,
                                hourIndex=h_idx,
                                teacher=t_canon,
                                rawTeacher=t_raw,
                                preferredRoomNumbers=lab_nums,
                                preferredRooms=lab_room_ids,
                                sourceSheet=f"{filename}:{sheet_name}:R{r}",
                            )
                        )

    return sessions


def _identify_workbook_role(filename: str, sheetnames: Sequence[str]) -> str:
    sheets_low = {s.lower() for s in sheetnames}
    fname_low = filename.lower()
    if "жетекшілік" in sheets_low or "жетекші" in fname_low:
        return "supervision"
    if "тии-1" in sheets_low or "ппс 2024 (общ)" in sheets_low or "педнагруз" in fname_low or "объем" in fname_low:
        return "volume"
    if any("бакалавр" in s or "магистр" in s or "доктор" in s for s in sheets_low) or "график" in fname_low:
        return "schedule"
    if len(sheetnames) >= 10 or "инд" in fname_low:
        return "individual"
    return "unknown"


def parse_workbooks_from_named_bytes(
    files: List[Tuple[str, bytes]],
    rooms: Optional[List[RoomItem]] = None,
) -> ImportResponse:
    """Parse any set of uploaded/local Excel workbooks into structured staff, workload, supervision, and sessions."""
    if rooms is None:
        rooms = load_rooms_catalog()

    room_lookup: Dict[int, List[RoomItem]] = {}
    for room in rooms:
        room_lookup.setdefault(room.number, []).append(room)

    lecture_caps = [r.capacity for r in rooms if r.isActive and r.type == "LECTURE"]
    max_lecture_capacity = max(lecture_caps) if lecture_caps else 70

    normalizer = TeacherNormalizer()
    warnings: List[ValidationWarning] = []

    volume_wbs: List[Tuple[str, openpyxl.Workbook]] = []
    supervision_wbs: List[Tuple[str, openpyxl.Workbook]] = []
    schedule_wbs: List[Tuple[str, openpyxl.Workbook]] = []
    individual_wbs: List[Tuple[str, openpyxl.Workbook]] = []

    for filename, raw_bytes in files:
        if filename.startswith("~$") or not filename.lower().endswith(".xlsx"):
            continue
        wb = openpyxl.load_workbook(BytesIO(raw_bytes), data_only=True)
        role = _identify_workbook_role(filename, wb.sheetnames)
        if role == "volume":
            volume_wbs.append((filename, wb))
        elif role == "supervision":
            supervision_wbs.append((filename, wb))
        elif role == "schedule":
            schedule_wbs.append((filename, wb))
        elif role == "individual":
            individual_wbs.append((filename, wb))
        else:
            warnings.append(
                ValidationWarning(
                    code="UNKNOWN_WORKBOOK",
                    severity="warning",
                    source=filename,
                    message=f"Файл '{filename}' не распознан по структуре листов: {wb.sheetnames[:5]}",
                )
            )

    staff: List[StaffMember] = []
    workload: List[WorkloadItem] = []
    minor_students_by_disc: Dict[str, int] = {}

    # 1. Volume / staffing first so normalizer has full canonical roster
    for fname, wb in volume_wbs:
        st, wl, minors = _parse_staff_and_volume_wb(wb, fname, normalizer, warnings)
        staff.extend(st)
        workload.extend(wl)
        minor_students_by_disc.update(minors)

    # 2. Supervision matrix
    supervision: List[SupervisionEntry] = []
    for _, wb in supervision_wbs:
        supervision.extend(_parse_supervision_wb(wb, normalizer, warnings))

    sup_by_teacher = {s.teacher: s for s in supervision}
    for member in staff:
        if member.fullName in sup_by_teacher:
            member.supervision = sup_by_teacher[member.fullName]

    # 3. Validate individual teacher workbook
    individual_sheets_count = 0
    for fname, wb in individual_wbs:
        individual_sheets_count += _validate_individual_loads_wb(wb, fname, normalizer, warnings)

    # 4. Schedule workbooks
    sessions: List[ScheduleSession] = []
    for fname, wb in schedule_wbs:
        sessions.extend(
            _parse_schedule_wb(
                wb=wb,
                filename=fname,
                room_lookup=room_lookup,
                max_lecture_capacity=max_lecture_capacity,
                normalizer=normalizer,
                minor_students_by_disc=minor_students_by_disc,
                warnings=warnings,
            )
        )

    sem1_count = sum(1 for s in sessions if s.semester == 1)
    sem2_count = sum(1 for s in sessions if s.semester == 2)
    stats: Dict[str, int | float | str] = {
        "filesParsed": len(files),
        "staffCount": len(staff),
        "overloadedStaffCount": sum(1 for s in staff if s.isOverloaded),
        "workloadRowsCount": len(workload),
        "supervisionCount": len(supervision),
        "individualSheetsValidated": individual_sheets_count,
        "totalSessions": len(sessions),
        "semester1Sessions": sem1_count,
        "semester2Sessions": sem2_count,
        "warningsCount": len(warnings),
    }

    return ImportResponse(
        staff=staff,
        workload=workload,
        supervision=supervision,
        sessions=sessions,
        warnings=warnings,
        stats=stats,
    )


def parse_local_directory(
    import_dir: Path = DEFAULT_IMPORT_DIR,
    rooms: Optional[List[RoomItem]] = None,
) -> ImportResponse:
    """Parse all .xlsx files located in scheduler-api/data_import/."""
    if not import_dir.exists():
        raise FileNotFoundError(f"Import directory does not exist: {import_dir}")
    xlsx_files = sorted(
        [p for p in import_dir.iterdir() if p.is_file() and p.suffix.lower() == ".xlsx" and not p.name.startswith("~$")]
    )
    if not xlsx_files:
        raise FileNotFoundError(f"No .xlsx files found in {import_dir}")
    named_bytes = [(p.name, p.read_bytes()) for p in xlsx_files]
    return parse_workbooks_from_named_bytes(named_bytes, rooms=rooms)
