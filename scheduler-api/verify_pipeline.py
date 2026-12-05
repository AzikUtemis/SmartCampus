"""End-to-end verification pipeline for SmartCampus scheduler-api on real department Excel files."""

from __future__ import annotations

import json
import sys
from pathlib import Path
from typing import Dict, List, Set, Tuple

import openpyxl
from fastapi.testclient import TestClient

BASE_DIR = Path(__file__).resolve().parent
if str(BASE_DIR) not in sys.path:
    sys.path.insert(0, str(BASE_DIR))

from credit_engine import recalculate_credits
from excel_exporter import (
    export_department_workload_xlsx,
    export_individual_loads_xlsx,
    export_schedule_assigned_xlsx,
)
from excel_parser import load_rooms_catalog, parse_local_directory
from export_rooms import export_rooms_catalog
from main import app
from models import AssignedSlot, CreditItemInput, CreditRecalcRequest, CreditStaffInput, RoomItem, SolveRequest
from solver import DAY_NAMES, TOTAL_TIME_SLOTS, solve_schedule

ERROR_TOKENS = ("#REF!", "#VALUE!", "#NAME?", "#DIV/0!", "#N/A", "#NUM!", "#NULL!")


def validate_schedule_zero_conflicts(
    schedules: List[AssignedSlot],
    rooms: List[RoomItem],
) -> Dict[str, int]:
    """Independently assert 0 teacher, 0 group/subgroup, 0 room overlaps, and 100% constraints."""
    room_map = {r.id: r for r in rooms}

    teacher_slots: Set[Tuple[str, int, int]] = set()
    room_slots: Set[Tuple[str, int, int]] = set()
    group_max_sg: Dict[str, int] = {}
    for s in schedules:
        for g in s.groupTokens or [s.groupName]:
            group_max_sg[g] = max(group_max_sg.get(g, 1), s.subgroupIndex or 1)
    group_slots: Set[Tuple[str, int, int, int]] = set()

    teacher_conflicts = 0
    group_conflicts = 0
    room_conflicts = 0
    capacity_violations = 0
    lab_pc_violations = 0
    inactive_room_violations = 0

    for s in schedules:
        room = room_map.get(s.roomId)
        if not room or not room.isActive:
            inactive_room_violations += 1
            continue
        if room.capacity < s.effectiveStudents:
            capacity_violations += 1
        if s.sessionType == "lab" and room.pcsCount <= 0:
            lab_pc_violations += 1

        t_key = (s.teacher, s.dayOfWeek, s.slotIndex)
        if t_key in teacher_slots:
            teacher_conflicts += 1
        teacher_slots.add(t_key)

        r_key = (s.roomId, s.dayOfWeek, s.slotIndex)
        if r_key in room_slots:
            room_conflicts += 1
        room_slots.add(r_key)

        for g in s.groupTokens or [s.groupName]:
            tracks = (
                [s.subgroupIndex]
                if s.subgroupIndex is not None
                else list(range(1, group_max_sg[g] + 1))
            )
            for k in tracks:
                g_key = (g, k, s.dayOfWeek, s.slotIndex)
                if g_key in group_slots:
                    group_conflicts += 1
                group_slots.add(g_key)

    return {
        "teacherConflicts": teacher_conflicts,
        "groupConflicts": group_conflicts,
        "roomConflicts": room_conflicts,
        "capacityViolations": capacity_violations,
        "labPcViolations": lab_pc_violations,
        "inactiveRoomViolations": inactive_room_violations,
    }


def audit_xlsx_file(path: Path) -> Dict[str, int]:
    """Scan every cell of every sheet in an .xlsx file for Excel errors and external links."""
    wb = openpyxl.load_workbook(path, data_only=False)
    formula_count = 0
    error_cells = 0
    external_links = len(getattr(wb, "_external_links", []))
    error_samples: List[str] = []

    for sname in wb.sheetnames:
        ws = wb[sname]
        for r in range(1, ws.max_row + 1):
            for c in range(1, ws.max_column + 1):
                v = ws.cell(r, c).value
                if v is None:
                    continue
                sv = str(v)
                if sv.startswith("="):
                    formula_count += 1
                if any(tok in sv for tok in ERROR_TOKENS):
                    error_cells += 1
                    error_samples.append(f"{sname}!R{r}C{c}={sv}")
                if "[" in sv and "]" in sv and (".xlsx" in sv.lower() or re.search(r"\[\d+\]", sv)):
                    external_links += 1

    return {
        "sheets": len(wb.sheetnames),
        "formulas": formula_count,
        "errorCells": error_cells,
        "externalLinks": external_links,
    }


import re
import time


def main() -> None:
    pipeline_start = time.perf_counter()
    print("=== 1. Export & Verify Rooms Catalog ===")
    rooms_raw = export_rooms_catalog()
    rooms = load_rooms_catalog()
    assert len(rooms_raw) == 150 and len(rooms) == 150, f"Expected 150 rooms, got {len(rooms)}"
    print(f"Rooms catalog verified: {len(rooms)} rooms")

    print("\n=== 2. Parse All 5 Real Excel Files ===")
    parsed = parse_local_directory()
    print("Import stats:", json.dumps(parsed.stats, ensure_ascii=False))
    print(f"Total warnings: {len(parsed.warnings)}")
    for w in parsed.warnings[:10]:
        print(f"  [{w.code}] {w.message}")

    print("\n=== 3. Verify Credit Engine Recalculation ===")
    recalc = recalculate_credits(
        CreditRecalcRequest(
            staff=[
                CreditStaffInput(fullName=m.fullName, position=m.position, fte=m.fte, category=m.category)
                for m in parsed.staff[:3]
            ],
            items=[
                CreditItemInput(
                    id="sample-1",
                    semester=1,
                    teacher=parsed.staff[0].fullName,
                    discipline="Test Course",
                    students=36,
                    streams=1,
                    groups=2,
                    subgroups=3,
                    planLecture=1,
                    planPractice=1,
                    planLab=2,
                    hasSrop=True,
                    hasExam=True,
                    diplomaStudents=4,
                )
            ],
        )
    )
    assert recalc.items[0].classroomCredits == 9.0
    assert recalc.items[0].totalCredits > 9.0
    print(f"Credit recalculation verified: sample totalCredits={recalc.items[0].totalCredits}")

    print("\n=== 4. Run CP-SAT Solver on Semester 1 & Semester 2 ===")
    sol1 = solve_schedule(SolveRequest(semester=1, sessions=parsed.sessions, rooms=rooms, maxTimeSeconds=10.0))
    sol2 = solve_schedule(SolveRequest(semester=2, sessions=parsed.sessions, rooms=rooms, maxTimeSeconds=8.0))

    for label, sol in (("Semester 1", sol1), ("Semester 2", sol2)):
        print(f"{label} status: {sol.status}, metrics: {sol.metrics.model_dump()}")
        assert sol.status in ("OPTIMAL", "FEASIBLE"), f"{label} failed: {sol.status} | {sol.diagnostics}"
        checks = validate_schedule_zero_conflicts(sol.permanent_schedules, rooms)
        print(f"{label} conflict validation: {checks}")
        assert all(v == 0 for v in checks.values()), f"{label} conflict detected: {checks}"

    print("\n=== 5. Generate & Audit Official Excel Exports ===")
    out_dir = BASE_DIR / "output"
    out_dir.mkdir(parents=True, exist_ok=True)
    p_wl = out_dir / "department_workload.xlsx"
    p_ind = out_dir / "individual_loads.xlsx"
    p_sch = out_dir / "schedule_assigned.xlsx"

    export_department_workload_xlsx(parsed.staff, parsed.workload, output_path=p_wl)
    export_individual_loads_xlsx(parsed.staff, parsed.workload, output_path=p_ind)
    export_schedule_assigned_xlsx(
        semester=1,
        schedules=sol1.permanent_schedules + sol2.permanent_schedules,
        rooms=rooms,
        output_path=p_sch,
    )

    for label, path in (
        ("department_workload.xlsx", p_wl),
        ("individual_loads.xlsx", p_ind),
        ("schedule_assigned.xlsx", p_sch),
    ):
        audit = audit_xlsx_file(path)
        print(f"Audit {label}: {audit}")
        assert audit["errorCells"] == 0, f"{label} has formula errors: {audit}"
        assert audit["externalLinks"] == 0, f"{label} has external links: {audit}"
        assert audit["formulas"] > 0, f"{label} has no formulas"

    print("\n=== 6. Smoke Test FastAPI REST Endpoints (in-process TestClient) ===")
    with TestClient(app) as client:
        r_health = client.get("/health")
        assert r_health.status_code == 200 and r_health.json()["roomsCount"] == 150

        r_rooms = client.get("/rooms")
        assert r_rooms.status_code == 200 and len(r_rooms.json()) == 150

        # Lightweight single-workbook upload check (avoids duplicate 5-workbook re-parsing)
        light_xlsx = next(
            p for p in sorted((BASE_DIR / "data_import").glob("*.xlsx"))
            if not p.name.startswith("~$") and p.stat().st_size < 40_000
        )
        r_up = client.post(
            "/import/upload",
            files=[("files", (light_xlsx.name, light_xlsx.read_bytes(), "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))],
        )
        assert r_up.status_code == 200 and r_up.json()["stats"]["filesParsed"] == 1

        r_recalc = client.post(
            "/credits/recalculate",
            json={
                "staff": [{"fullName": parsed.staff[0].fullName, "position": parsed.staff[0].position, "fte": parsed.staff[0].fte, "category": parsed.staff[0].category}],
                "items": [{"id": "c1", "semester": 1, "teacher": parsed.staff[0].fullName, "discipline": "AI", "students": 25, "streams": 1, "groups": 1, "subgroups": 2, "planLecture": 1, "planPractice": 1, "planLab": 2, "hasSrop": True, "hasExam": True}],
            },
        )
        assert r_recalc.status_code == 200 and r_recalc.json()["items"][0]["classroomCredits"] == 6.0

        sem2_sample = [s.model_dump() for s in parsed.sessions if s.semester == 2][:12]
        r_solve = client.post(
            "/schedule/solve",
            json={"semester": 2, "sessions": sem2_sample, "maxTimeSeconds": 3.0},
        )
        assert r_solve.status_code == 200 and r_solve.json()["status"] in ("OPTIMAL", "FEASIBLE")

        r_exp_wl = client.post(
            "/export/workload",
            json={"staff": [s.model_dump() for s in parsed.staff[:3]], "workload": [w.model_dump() for w in parsed.workload[:5]]},
        )
        assert r_exp_wl.status_code == 200 and len(r_exp_wl.content) > 3000

        r_exp_ind = client.post(
            "/export/individual",
            json={"staff": [s.model_dump() for s in parsed.staff[:3]], "workload": [w.model_dump() for w in parsed.workload[:5]]},
        )
        assert r_exp_ind.status_code == 200 and len(r_exp_ind.content) > 3000

        r_exp_sch = client.post(
            "/export/schedule",
            json={"semester": 2, "schedules": r_solve.json()["permanent_schedules"]},
        )
        assert r_exp_sch.status_code == 200 and len(r_exp_sch.content) > 3000

    total_sec = round(time.perf_counter() - pipeline_start, 2)
    print(f"All FastAPI endpoints passed HTTP 200 checks! Total pipeline runtime: {total_sec}s")
    assert total_sec < 60.0, f"Pipeline exceeded 60s limit: {total_sec}s"
    print("\nALL PIPELINE CHECKS PASSED SUCCESSFULLY!")


if __name__ == "__main__":
    main()
