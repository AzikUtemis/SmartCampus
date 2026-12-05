"""FastAPI microservice for SmartCampus workload automation & CP-SAT scheduling."""

from __future__ import annotations

from typing import List, Tuple
from urllib.parse import quote

from fastapi import FastAPI, File, HTTPException, UploadFile
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import Response

from credit_engine import recalculate_credits
from excel_exporter import (
    export_department_workload_xlsx,
    export_individual_loads_xlsx,
    export_schedule_assigned_xlsx,
)
from excel_parser import (
    DEFAULT_IMPORT_DIR,
    load_rooms_catalog,
    parse_local_directory,
    parse_workbooks_from_named_bytes,
)
from models import (
    CreditRecalcRequest,
    CreditRecalcResponse,
    ExportIndividualRequest,
    ExportScheduleRequest,
    ExportWorkloadRequest,
    ImportResponse,
    RoomItem,
    SolveRequest,
    SolveResponse,
)
from solver import solve_schedule

app = FastAPI(
    title="SmartCampus Scheduler & Workload API",
    version="1.0.0",
    description="Изолированный микросервис автоматизации педнагрузки кафедры и OR-Tools CP-SAT расписания.",
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=[
        "https://smart-campus-777.web.app",
        "https://smart-campus-777.firebaseapp.com",
        "http://localhost:5173",
        "http://127.0.0.1:5173",
    ],
    allow_origin_regex=r"http://(localhost|127\.0\.0\.1)(:\d+)?",
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)


def _xlsx_response(content: bytes, filename: str) -> Response:
    safe_ascii = "report.xlsx"
    encoded = quote(filename)
    return Response(
        content=content,
        media_type="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        headers={
            "Content-Disposition": f"attachment; filename=\"{safe_ascii}\"; filename*=UTF-8''{encoded}"
        },
    )


@app.get("/health")
def health() -> dict:
    rooms = load_rooms_catalog()
    return {
        "status": "ok",
        "service": "smartcampus-scheduler-api",
        "roomsCount": len(rooms),
    }


@app.get("/rooms", response_model=List[RoomItem])
def get_rooms() -> List[RoomItem]:
    return load_rooms_catalog()


@app.post("/import/local", response_model=ImportResponse)
def import_local() -> ImportResponse:
    if not DEFAULT_IMPORT_DIR.exists() or not DEFAULT_IMPORT_DIR.is_dir():
        raise HTTPException(
            status_code=400,
            detail="В облачном режиме используйте загрузку файлов (.xlsx)",
        )
    try:
        return parse_local_directory()
    except FileNotFoundError as exc:
        raise HTTPException(
            status_code=400,
            detail="В облачном режиме используйте загрузку файлов (.xlsx)",
        ) from exc
    except Exception as exc:
        raise HTTPException(status_code=500, detail=f"Import failed: {exc}") from exc


@app.post("/import/upload", response_model=ImportResponse)
async def import_upload(files: List[UploadFile] = File(...)) -> ImportResponse:
    if not files:
        raise HTTPException(status_code=400, detail="No Excel files uploaded")
    named_bytes: List[Tuple[str, bytes]] = []
    for f in files:
        data = await f.read()
        named_bytes.append((f.filename or "upload.xlsx", data))
    return parse_workbooks_from_named_bytes(named_bytes)


@app.post("/credits/recalculate", response_model=CreditRecalcResponse)
def credits_recalculate(payload: CreditRecalcRequest) -> CreditRecalcResponse:
    return recalculate_credits(payload)


@app.post("/schedule/solve", response_model=SolveResponse)
def schedule_solve(payload: SolveRequest) -> SolveResponse:
    return solve_schedule(payload)


@app.post("/export/workload")
def export_workload(payload: ExportWorkloadRequest) -> Response:
    data = export_department_workload_xlsx(payload.staff, payload.workload)
    return _xlsx_response(data, payload.filename)


@app.post("/export/individual")
def export_individual(payload: ExportIndividualRequest) -> Response:
    data = export_individual_loads_xlsx(payload.staff, payload.workload)
    return _xlsx_response(data, payload.filename)


@app.post("/export/schedule")
def export_schedule(payload: ExportScheduleRequest) -> Response:
    data = export_schedule_assigned_xlsx(
        semester=payload.semester,
        schedules=payload.schedules,
        rooms=payload.rooms,
    )
    return _xlsx_response(data, payload.filename)
