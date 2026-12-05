"""Deterministic ENU department credit & faculty FTE balance calculation engine."""

from __future__ import annotations

from typing import Dict, Iterable, List, Tuple

from models import (
    CreditItemInput,
    CreditItemOutput,
    CreditRecalcRequest,
    CreditRecalcResponse,
    StaffMember,
)

# Standard annual credit norms per 1.0 FTE at ENU FIT / TII department
# Confirmed from 'ппс 2024 (общ)' and 'заруб.проф':
#   - Head of department (зав. кафедрой / меңгерушісі): ~20 cr / 1.0 FTE
#   - Researcher-lecturer (оқытушы-зерттеуші / исследователь): ~18 cr / 1.0 FTE
#   - Invited/foreign professor: ~26 cr / 1.0 FTE (0.5 -> 12.928, 0.25 -> 6.44..6.52)
#   - Docent / Senior Lecturer / Lecturer: 30 cr / 1.0 FTE (1.0 -> 28..30.5, 0.5 -> ~15, 0.25 -> ~7.5..8.1)
POSITION_CREDIT_NORMS: List[Tuple[str, float]] = [
    ("меңгеруші", 20.0),
    ("зав", 20.0),
    ("зерттеуші", 18.0),
    ("исследоват", 18.0),
    ("профессор", 26.0),
    ("professor", 26.0),
    ("доцент", 30.0),
    ("аға оқытушы", 30.0),
    ("старш", 30.0),
    ("оқытушы", 30.0),
    ("преподаватель", 30.0),
]
DEFAULT_CREDIT_NORM_PER_FTE = 30.0


def get_position_norm_per_fte(position: str, category: str = "main") -> float:
    """Return annual credit norm for 1.0 FTE given position title."""
    pos_low = (position or "").lower()
    if category == "foreign":
        return 26.0
    for keyword, norm in POSITION_CREDIT_NORMS:
        if keyword in pos_low:
            return norm
    return DEFAULT_CREDIT_NORM_PER_FTE


# ---------------------------------------------------------------------------
# Pure deterministic classroom credit functions
# ---------------------------------------------------------------------------

def calc_lectures(plan_lec: float, streams: float) -> float:
    return round(max(0.0, plan_lec) * max(0.0, streams), 4)


def calc_practices(plan_prac: float, groups: float) -> float:
    return round(max(0.0, plan_prac) * max(0.0, groups), 4)


def calc_labs(plan_lab: float, subgroups: float) -> float:
    return round(max(0.0, plan_lab) * max(0.0, subgroups), 4)


# ---------------------------------------------------------------------------
# Pure deterministic non-classroom credit functions
# ---------------------------------------------------------------------------

def calc_srop(lectures: float) -> float:
    return round(0.06 * max(0.0, lectures), 4)


def calc_exam(students: float) -> float:
    return round(0.016 * max(0.0, students), 4)


def calc_coursework(students: float) -> float:
    return round(0.008 * max(0.0, students), 4)


def calc_diploma(students: float) -> float:
    return round(0.4 * max(0.0, students), 4)


def calc_mgrw(students: float) -> float:
    return round(0.75 * max(0.0, students), 4)


def calc_dgrw(students: float, is_foreign_consultant: bool = False) -> float:
    coeff = 0.5 if is_foreign_consultant else 1.5
    return round(coeff * max(0.0, students), 4)


def calc_prod_practice(students: float) -> float:
    return round(0.156 * max(0.0, students), 4)


def calc_ped_practice(students: float, practice_credits: float = 1.0) -> float:
    return round(0.03 * max(0.0, students) * max(0.0, practice_credits), 4)


def calc_norm_control(students: float) -> float:
    return round(0.005 * max(0.0, students), 4)


def calc_gac(students: float, coeff: float = 0.08) -> float:
    clamped_coeff = max(0.0, coeff)
    return round(clamped_coeff * max(0.0, students), 4)


def calculate_credit_item(item: CreditItemInput) -> CreditItemOutput:
    """Compute all classroom and non-classroom credit components for one workload row."""
    lectures = calc_lectures(item.planLecture, item.streams)
    practices = calc_practices(item.planPractice, item.groups)
    labs = calc_labs(item.planLab, item.subgroups)

    srop = calc_srop(lectures) if (item.hasSrop and lectures > 0) else 0.0
    exam = calc_exam(item.students) if item.hasExam else 0.0
    coursework = calc_coursework(item.students) if item.hasCoursework else 0.0
    diploma = calc_diploma(item.diplomaStudents)
    mgrw = calc_mgrw(item.mgrwStudents)
    dgrw = round(
        calc_dgrw(item.dgrwStudents, is_foreign_consultant=False)
        + calc_dgrw(item.dgrwForeignStudents, is_foreign_consultant=True),
        4,
    )
    prod_practice = calc_prod_practice(item.prodPracticeStudents)
    ped_practice = calc_ped_practice(item.pedPracticeStudents, item.pedPracticeCredits)
    norm_control = calc_norm_control(item.normControlStudents)
    gac = calc_gac(item.gacStudents, item.gacCoeff)

    classroom = round(lectures + practices + labs, 4)
    non_classroom = round(
        srop
        + exam
        + coursework
        + diploma
        + mgrw
        + dgrw
        + prod_practice
        + ped_practice
        + norm_control
        + gac,
        4,
    )
    total = round(classroom + non_classroom, 4)

    return CreditItemOutput(
        id=item.id,
        semester=item.semester,
        teacher=item.teacher,
        discipline=item.discipline,
        lectures=lectures,
        practices=practices,
        labs=labs,
        srop=srop,
        exam=exam,
        coursework=coursework,
        diploma=diploma,
        mgrw=mgrw,
        dgrw=dgrw,
        prodPractice=prod_practice,
        pedPractice=ped_practice,
        normControl=norm_control,
        gac=gac,
        classroomCredits=classroom,
        nonClassroomCredits=non_classroom,
        totalCredits=total,
    )


def compute_staff_fte_balance(
    full_name: str,
    position: str,
    fte: float,
    autumn_classroom: float,
    autumn_non_classroom: float,
    spring_classroom: float,
    spring_non_classroom: float,
    short_name: str = "",
    staff_id: str = "",
    category: str = "main",
    custom_fte_norm: float | None = None,
) -> StaffMember:
    """Calculate total credits, FTE norm, overtime credits, and >1.5 FTE overload flag."""
    aut_cl = round(autumn_classroom, 4)
    aut_nc = round(autumn_non_classroom, 4)
    aut_tot = round(aut_cl + aut_nc, 4)
    spr_cl = round(spring_classroom, 4)
    spr_nc = round(spring_non_classroom, 4)
    spr_tot = round(spr_cl + spr_nc, 4)
    total_credits = round(aut_tot + spr_tot, 4)

    norm_per_1 = get_position_norm_per_fte(position, category=category)
    fte_norm = round(
        custom_fte_norm if custom_fte_norm is not None else norm_per_1 * max(0.0, fte),
        4,
    )
    effective_fte = round(total_credits / norm_per_1, 4) if norm_per_1 > 0 else 0.0
    overtime_credits = round(max(0.0, total_credits - fte_norm), 4)
    is_overloaded = effective_fte > 1.5 or fte > 1.5

    return StaffMember(
        id=staff_id or full_name,
        fullName=full_name,
        shortName=short_name or full_name,
        position=position,
        category=category if category in ("main", "internal_overtime", "external", "foreign") else "unknown",
        fte=round(fte, 4),
        fteNorm=fte_norm,
        autumnClassroom=aut_cl,
        autumnNonClassroom=aut_nc,
        autumnTotal=aut_tot,
        springClassroom=spr_cl,
        springNonClassroom=spr_nc,
        springTotal=spr_tot,
        totalCredits=total_credits,
        effectiveFte=effective_fte,
        overtimeCredits=overtime_credits,
        isOverloaded=is_overloaded,
    )


def recalculate_credits(req: CreditRecalcRequest) -> CreditRecalcResponse:
    """Recalculate all items and aggregate per-teacher FTE balance across autumn & spring."""
    outputs: List[CreditItemOutput] = [calculate_credit_item(item) for item in req.items]

    by_teacher: Dict[str, Dict[str, float]] = {}
    for out in outputs:
        bucket = by_teacher.setdefault(
            out.teacher,
            {"aut_cl": 0.0, "aut_nc": 0.0, "spr_cl": 0.0, "spr_nc": 0.0},
        )
        if out.semester == 1:
            bucket["aut_cl"] += out.classroomCredits
            bucket["aut_nc"] += out.nonClassroomCredits
        else:
            bucket["spr_cl"] += out.classroomCredits
            bucket["spr_nc"] += out.nonClassroomCredits

    staff_meta: Dict[str, Tuple[str, float, str]] = {
        s.fullName: (s.position, s.fte, s.category) for s in req.staff
    }
    all_teachers = list(staff_meta.keys()) + [
        t for t in by_teacher.keys() if t not in staff_meta
    ]

    staff_balance: List[StaffMember] = []
    for idx, teacher in enumerate(all_teachers, start=1):
        pos, fte, cat = staff_meta.get(teacher, ("Преподаватель", 1.0, "unknown"))
        b = by_teacher.get(teacher, {"aut_cl": 0.0, "aut_nc": 0.0, "spr_cl": 0.0, "spr_nc": 0.0})
        staff_balance.append(
            compute_staff_fte_balance(
                full_name=teacher,
                short_name=teacher,
                staff_id=f"staff-{idx}",
                position=pos,
                fte=fte,
                category=cat,
                autumn_classroom=b["aut_cl"],
                autumn_non_classroom=b["aut_nc"],
                spring_classroom=b["spr_cl"],
                spring_non_classroom=b["spr_nc"],
            )
        )

    autumn_total = round(sum(s.autumnTotal for s in staff_balance), 4)
    spring_total = round(sum(s.springTotal for s in staff_balance), 4)
    dept_total = round(autumn_total + spring_total, 4)

    return CreditRecalcResponse(
        items=outputs,
        staffBalance=staff_balance,
        departmentTotalCredits=dept_total,
        autumnTotalCredits=autumn_total,
        springTotalCredits=spring_total,
    )
