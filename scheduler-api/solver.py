"""OR-Tools CP-SAT conflict-free timetable & campus room assignment solver (2-stage exact decomposition)."""

from __future__ import annotations

import os
import time
from typing import Dict, List, Set, Tuple

from ortools.sat.python import cp_model

from excel_parser import load_rooms_catalog
from models import (
    AssignedSlot,
    InfeasibilityDiagnostic,
    RoomItem,
    ScheduleSession,
    SolveMetrics,
    SolveRequest,
    SolveResponse,
)

NUM_DAYS = 6   # 1=Mon .. 6=Sat
NUM_SLOTS = 8  # 1..8 (08:00..15:50)
TOTAL_TIME_SLOTS = NUM_DAYS * NUM_SLOTS  # 48 weekly slots

DAY_NAMES = {
    1: "Пн",
    2: "Вт",
    3: "Ср",
    4: "Чт",
    5: "Пт",
    6: "Сб",
}

BUILDING_INDEX = {"MAIN": 0, "FIT": 1, "LIBRARY": 2}


def _resolve_ortools_workers() -> int:
    raw = os.environ.get("ORTOOLS_WORKERS")
    if raw is not None:
        try:
            return max(1, int(raw))
        except ValueError:
            pass
    return 2 if os.environ.get("RENDER") else 8


def slot_to_times(slot_index: int) -> Tuple[int, int, int, int, str]:
    """Convert 1-based slot (1..8) into SmartCampus-compatible hour/minute tuple."""
    start_hour = 7 + slot_index  # 8..15
    end_hour = 8 + slot_index    # 9..16
    start_minute = start_hour * 60
    end_minute = start_minute + 50
    label = f"{start_hour:02d}:00–{start_hour:02d}:50"
    return start_hour, end_hour, start_minute, end_minute, label


def _is_room_eligible(
    session: ScheduleSession,
    room: RoomItem,
    active_ids: Set[str],
    allow_non_lecture_fallback: bool = False,
) -> bool:
    if not room.isActive or room.id not in active_ids:
        return False
    if room.type in ("DEAN_OFFICE", "READING_HALL"):
        return False
    if room.capacity < session.effectiveStudents:
        return False

    if session.sessionType == "lab":
        return room.pcsCount > 0
    if session.sessionType == "lecture":
        if allow_non_lecture_fallback:
            return room.type in ("LECTURE", "COMPUTER_LAB", "LABORATORY")
        return room.type == "LECTURE"
    return room.type in ("LECTURE", "COMPUTER_LAB", "LABORATORY")


def _compute_room_penalty(session: ScheduleSession, room: RoomItem) -> int:
    """Lower penalty = better room match."""
    penalty = 0
    pref_set = set(session.preferredRooms)
    if pref_set:
        if room.id in pref_set:
            penalty += 0
        elif room.building == "FIT" and session.sessionType in ("lab", "practice"):
            penalty += 12
        else:
            penalty += 30
    else:
        if session.sessionType == "lecture" and room.type == "LECTURE":
            penalty += 0
        elif session.sessionType == "lab" and room.building == "FIT":
            penalty += 2
        else:
            penalty += 6

    slack = max(0, room.capacity - session.effectiveStudents)
    penalty += min(10, slack // 10)
    return penalty


def _diagnose_pre_solve(
    sessions: List[ScheduleSession],
    rooms: List[RoomItem],
    active_ids: Set[str],
    eligible_per_session: List[List[int]],
) -> List[InfeasibilityDiagnostic]:
    """Identify hard resource bottlenecks before solving."""
    diagnostics: List[InfeasibilityDiagnostic] = []
    max_cap = max((r.capacity for r in rooms if r.id in active_ids), default=0)
    max_pc_cap = max(
        (r.capacity for r in rooms if r.id in active_ids and r.pcsCount > 0), default=0
    )

    locked_room_slots: Dict[Tuple[str, int, int], str] = {}
    for idx, sess in enumerate(sessions):
        if sess.isLocked:
            if sess.lockedRoomId and sess.lockedRoomId not in active_ids:
                diagnostics.append(
                    InfeasibilityDiagnostic(
                        reasonCode="LOCKED_ROOM_INACTIVE",
                        message=f"Закреплённая аудитория '{sess.lockedRoomId}' неактивна или отсутствует.",
                        sessionId=sess.id,
                        discipline=sess.discipline,
                        teacher=sess.teacher,
                        groupName=sess.groupName,
                    )
                )
            if sess.lockedRoomId and sess.lockedDay and sess.lockedSlot:
                key = (sess.lockedRoomId, sess.lockedDay, sess.lockedSlot)
                if key in locked_room_slots:
                    diagnostics.append(
                        InfeasibilityDiagnostic(
                            reasonCode="LOCKED_SLOT_CONFLICT",
                            message=(
                                f"Два закреплённых занятия конфликтуют в {sess.lockedRoomId} "
                                f"(день {sess.lockedDay}, слот {sess.lockedSlot})."
                            ),
                            sessionId=sess.id,
                            discipline=sess.discipline,
                            teacher=sess.teacher,
                            groupName=sess.groupName,
                        )
                    )
                locked_room_slots[key] = sess.id

        if not eligible_per_session[idx]:
            if sess.sessionType == "lab" and sess.effectiveStudents > max_pc_cap:
                reason = "PC_ROOM_CAPACITY_EXCEEDED"
                msg = (
                    f"Нехватка ПК-аудиторий нужной вместимости для лаб. занятия '{sess.discipline}' "
                    f"({sess.effectiveStudents} студ. > макс. ПК-аудитории {max_pc_cap})."
                )
            elif sess.effectiveStudents > max_cap:
                reason = "CAPACITY_EXCEEDED"
                msg = (
                    f"Численность '{sess.discipline}' ({sess.effectiveStudents}) превышает "
                    f"максимальную вместимость активных аудиторий ({max_cap})."
                )
            else:
                reason = "NO_ELIGIBLE_ROOM"
                msg = f"Нет доступной аудитории типа '{sess.sessionType}' для '{sess.discipline}'."
            diagnostics.append(
                InfeasibilityDiagnostic(
                    reasonCode=reason,
                    message=msg,
                    sessionId=sess.id,
                    discipline=sess.discipline,
                    teacher=sess.teacher,
                    groupName=sess.groupName,
                    requiredCapacity=sess.effectiveStudents,
                )
            )

    by_teacher: Dict[str, List[ScheduleSession]] = {}
    for s in sessions:
        by_teacher.setdefault(s.teacher, []).append(s)
    for teacher, t_sess in by_teacher.items():
        if len(t_sess) > TOTAL_TIME_SLOTS:
            diagnostics.append(
                InfeasibilityDiagnostic(
                    reasonCode="TEACHER_OVERLOAD",
                    message=(
                        f"Преподаватель '{teacher}' имеет {len(t_sess)} пар/неделю "
                        f"(максимум сетки {TOTAL_TIME_SLOTS})."
                    ),
                    teacher=teacher,
                )
            )

    group_max_sg: Dict[str, int] = {}
    for s in sessions:
        for g in s.groupTokens or [s.groupName]:
            group_max_sg[g] = max(group_max_sg.get(g, 1), s.subgroupIndex or 1)
    track_counts: Dict[Tuple[str, int], int] = {}
    for s in sessions:
        for g in s.groupTokens or [s.groupName]:
            tracks = (
                [s.subgroupIndex]
                if s.subgroupIndex is not None
                else list(range(1, group_max_sg[g] + 1))
            )
            for k in tracks:
                track_counts[(g, k)] = track_counts.get((g, k), 0) + 1
    for (g, k), cnt in track_counts.items():
        if cnt > TOTAL_TIME_SLOTS:
            diagnostics.append(
                InfeasibilityDiagnostic(
                    reasonCode="GROUP_OVERLOAD",
                    message=f"Группа {g} (подгр. {k}) имеет {cnt} пар/неделю (> {TOTAL_TIME_SLOTS}).",
                    groupName=g,
                )
            )

    pc_rooms = [
        r for r in rooms
        if r.id in active_ids and r.pcsCount > 0 and r.type not in ("DEAN_OFFICE", "READING_HALL")
    ]
    lab_count = sum(1 for s in sessions if s.sessionType == "lab")
    if lab_count > len(pc_rooms) * TOTAL_TIME_SLOTS:
        diagnostics.append(
            InfeasibilityDiagnostic(
                reasonCode="PC_ROOM_SHORTAGE",
                message=(
                    f"Суммарный объём лаб ({lab_count} пар) превышает фонд ПК-аудиторий "
                    f"({len(pc_rooms) * TOTAL_TIME_SLOTS} слотов)."
                ),
            )
        )

    return diagnostics


def _build_integer_time_model(
    sem_sessions: List[ScheduleSession],
    all_rooms: List[RoomItem],
    active_ids: Set[str],
    teacher_sessions: Dict[str, List[int]],
    group_track_sessions: Dict[Tuple[str, int], List[int]],
    add_day_slot_vars: bool = True,
) -> Tuple[
    cp_model.CpModel,
    List[cp_model.IntVar],
    List[cp_model.IntVar],
    List[cp_model.IntVar],
    List[List[cp_model.IntVar]],
]:
    """Fast integer-domain timetable model using AddAllDifferent + Hall bounds only on tight pools."""
    model = cp_model.CpModel()
    n = len(sem_sessions)
    t_var = [model.NewIntVar(0, TOTAL_TIME_SLOTS - 1, f"t_{i}") for i in range(n)]
    day_var: List[cp_model.IntVar] = []
    slot_var: List[cp_model.IntVar] = []
    day_act: List[List[cp_model.IntVar]] = []

    if add_day_slot_vars:
        day_var = [model.NewIntVar(1, NUM_DAYS, f"d_{i}") for i in range(n)]
        slot_var = [model.NewIntVar(1, NUM_SLOTS, f"s_{i}") for i in range(n)]
        for i in range(n):
            model.Add(t_var[i] == (day_var[i] - 1) * NUM_SLOTS + (slot_var[i] - 1))
            acts = []
            for d in range(1, NUM_DAYS + 1):
                b = model.NewBoolVar(f"da_{i}_{d}")
                model.Add(day_var[i] == d).OnlyEnforceIf(b)
                model.Add(day_var[i] != d).OnlyEnforceIf(b.Not())
                acts.append(b)
            model.AddExactlyOne(acts)
            day_act.append(acts)

    for i, sess in enumerate(sem_sessions):
        if sess.isLocked:
            if sess.lockedDay is not None and sess.lockedSlot is not None:
                model.Add(t_var[i] == (sess.lockedDay - 1) * NUM_SLOTS + (sess.lockedSlot - 1))
            elif add_day_slot_vars:
                if sess.lockedDay is not None:
                    model.Add(day_var[i] == sess.lockedDay)
                if sess.lockedSlot is not None:
                    model.Add(slot_var[i] == sess.lockedSlot)

    for idxs in teacher_sessions.values():
        if len(idxs) > 1:
            model.AddAllDifferent([t_var[i] for i in idxs])

    for idxs in group_track_sessions.values():
        if len(idxs) > 1:
            model.AddAllDifferent([t_var[i] for i in idxs])

    # Hall room-pool bounds ONLY when demand count in a restricted pool exceeds pool capacity
    # (e.g., max_sessions_in_pool > rooms_in_pool — typically only large lectures >= 50/60 or global limits)
    teaching_rooms = [
        r for r in all_rooms if r.id in active_ids and r.type not in ("DEAN_OFFICE", "READING_HALL")
    ]
    pc_rooms = [r for r in teaching_rooms if r.pcsCount > 0]
    lec_rooms = [r for r in teaching_rooms if r.type == "LECTURE"]

    # A slot can hold at most len(teacher_sessions) concurrent sessions anyway (since each teacher
    # teaches <= 1 class per slot), so Hall pool bounds are only binding when cap_limit < num_teachers.
    num_teachers = max(1, len(teacher_sessions))
    pool_checks: List[Tuple[str, List[int], int]] = []
    lab_indices = [i for i, s in enumerate(sem_sessions) if s.sessionType == "lab"]
    lec_indices = [i for i, s in enumerate(sem_sessions) if s.sessionType == "lecture"]

    for cap in sorted({sem_sessions[i].effectiveStudents for i in lec_indices}, reverse=True):
        need = [i for i in lec_indices if sem_sessions[i].effectiveStudents >= cap]
        avail = sum(1 for r in lec_rooms if r.capacity >= cap) or sum(
            1 for r in teaching_rooms if r.capacity >= cap
        )
        if avail < num_teachers and len(need) > avail:
            pool_checks.append((f"lec_{cap}", need, avail))

    for cap in sorted({sem_sessions[i].effectiveStudents for i in lab_indices}, reverse=True):
        need = [i for i in lab_indices if sem_sessions[i].effectiveStudents >= cap]
        avail = sum(1 for r in pc_rooms if r.capacity >= cap)
        if avail < num_teachers and len(need) > avail:
            pool_checks.append((f"lab_{cap}", need, avail))

    if len(teaching_rooms) < num_teachers and len(sem_sessions) > len(teaching_rooms):
        pool_checks.append(("all", list(range(n)), len(teaching_rooms)))

    # Add lightweight reservoir/slot caps ONLY for the tight subsets (usually just 10-20 large lectures)
    for tag, need_idxs, cap_limit in pool_checks:
        if cap_limit == 1 and len(need_idxs) > 1:
            model.AddAllDifferent([t_var[i] for i in need_idxs])
        else:
            # Boolean indicator per slot ONLY for these tight-pool sessions
            for t in range(TOTAL_TIME_SLOTS):
                slot_bools = []
                for idx in need_idxs:
                    b = model.NewBoolVar(f"p_{tag}_{idx}_{t}")
                    model.Add(t_var[idx] == t).OnlyEnforceIf(b)
                    model.Add(t_var[idx] != t).OnlyEnforceIf(b.Not())
                    slot_bools.append(b)
                model.Add(sum(slot_bools) <= cap_limit)

    return model, t_var, day_var, slot_var, day_act


def solve_schedule(request: SolveRequest) -> SolveResponse:
    """Solve single-semester timetable & room assignment via 2-stage OR-Tools CP-SAT."""
    t_start = time.perf_counter()

    all_rooms: List[RoomItem] = request.rooms if request.rooms else load_rooms_catalog()
    inactive_set = set(request.inactiveRoomIds)
    active_ids = {r.id for r in all_rooms if r.isActive and r.id not in inactive_set}
    room_by_id = {r.id: r for r in all_rooms}
    room_idx_by_id = {r.id: idx for idx, r in enumerate(all_rooms)}

    sem_sessions = [s for s in request.sessions if s.semester == request.semester]
    if not sem_sessions:
        return SolveResponse(
            status="OPTIMAL",
            semester=request.semester,
            permanent_schedules=[],
            metrics=SolveMetrics(
                semester=request.semester,
                status="OPTIMAL",
                solveTimeSeconds=round(time.perf_counter() - t_start, 4),
                totalSessions=0,
                assignedSessions=0,
                preferredRoomMatches=0,
                preferredRoomMatchRate=100.0,
                uniqueTeacherDisciplineRooms=0,
                teacherGaps=0,
                groupGaps=0,
                teacherBuildingSwitches=0,
                groupBuildingSwitches=0,
                objectiveValue=0.0,
            ),
            diagnostics=[],
        )

    eligible_per_session: List[List[int]] = []
    for sess in sem_sessions:
        if sess.isLocked and sess.lockedRoomId:
            if sess.lockedRoomId in active_ids:
                r_obj = room_by_id[sess.lockedRoomId]
                if r_obj.capacity >= sess.effectiveStudents and (
                    sess.sessionType != "lab" or r_obj.pcsCount > 0
                ):
                    eligible_per_session.append([room_idx_by_id[sess.lockedRoomId]])
                    continue
            eligible_per_session.append([])
            continue

        elig = [
            idx
            for idx, r in enumerate(all_rooms)
            if _is_room_eligible(sess, r, active_ids, allow_non_lecture_fallback=False)
        ]
        if not elig and sess.sessionType == "lecture":
            elig = [
                idx
                for idx, r in enumerate(all_rooms)
                if _is_room_eligible(sess, r, active_ids, allow_non_lecture_fallback=True)
            ]
        eligible_per_session.append(elig)

    pre_diags = _diagnose_pre_solve(sem_sessions, all_rooms, active_ids, eligible_per_session)
    if pre_diags:
        return SolveResponse(
            status="INFEASIBLE",
            semester=request.semester,
            permanent_schedules=[],
            metrics=SolveMetrics(
                semester=request.semester,
                status="INFEASIBLE",
                solveTimeSeconds=round(time.perf_counter() - t_start, 4),
                totalSessions=len(sem_sessions),
                assignedSessions=0,
                preferredRoomMatches=0,
                preferredRoomMatchRate=0.0,
                uniqueTeacherDisciplineRooms=0,
                teacherGaps=0,
                groupGaps=0,
                teacherBuildingSwitches=0,
                groupBuildingSwitches=0,
            ),
            diagnostics=pre_diags,
        )

    n = len(sem_sessions)

    group_max_sg: Dict[str, int] = {}
    for sess in sem_sessions:
        for g in sess.groupTokens or [sess.groupName]:
            group_max_sg[g] = max(group_max_sg.get(g, 1), sess.subgroupIndex or 1)

    teacher_sessions: Dict[str, List[int]] = {}
    group_track_sessions: Dict[Tuple[str, int], List[int]] = {}
    base_group_sessions: Dict[str, List[int]] = {}

    for i, sess in enumerate(sem_sessions):
        teacher_sessions.setdefault(sess.teacher, []).append(i)
        for g in sess.groupTokens or [sess.groupName]:
            tracks = (
                [sess.subgroupIndex]
                if sess.subgroupIndex is not None
                else list(range(1, group_max_sg[g] + 1))
            )
            for k in tracks:
                group_track_sessions.setdefault((g, k), []).append(i)
            if sess.subgroupIndex is None or sess.subgroupIndex == 1:
                base_group_sessions.setdefault(g, []).append(i)

    # ------------------------------------------------------------------
    # STAGE A.1: Instant Feasibility Seed (zero-objective integer AddAllDifferent)
    # ------------------------------------------------------------------
    m_seed, t_seed, _, _, _ = _build_integer_time_model(
        sem_sessions,
        all_rooms,
        active_ids,
        teacher_sessions,
        group_track_sessions,
        add_day_slot_vars=False,
    )
    workers = _resolve_ortools_workers()
    seed_solver = cp_model.CpSolver()
    seed_solver.parameters.max_time_in_seconds = max(2.0, min(5.0, float(request.maxTimeSeconds) * 0.3))
    seed_solver.parameters.num_search_workers = workers
    seed_status = seed_solver.Solve(m_seed)

    if seed_status not in (cp_model.OPTIMAL, cp_model.FEASIBLE):
        status_name = seed_solver.StatusName(seed_status)
        return SolveResponse(
            status=status_name,
            semester=request.semester,
            permanent_schedules=[],
            metrics=SolveMetrics(
                semester=request.semester,
                status=status_name,
                solveTimeSeconds=round(time.perf_counter() - t_start, 4),
                totalSessions=n,
                assignedSessions=0,
                preferredRoomMatches=0,
                preferredRoomMatchRate=0.0,
                uniqueTeacherDisciplineRooms=0,
                teacherGaps=0,
                groupGaps=0,
                teacherBuildingSwitches=0,
                groupBuildingSwitches=0,
            ),
            diagnostics=[
                InfeasibilityDiagnostic(
                    reasonCode="TIMETABLE_INFEASIBLE",
                    message=(
                        f"Стадия первичного составления расписания завершилась со статусом {status_name}. "
                        "Проверьте перегрузку аудиторий/преподавателей или закреплённые слоты."
                    ),
                )
            ],
        )

    seed_t = [int(seed_solver.Value(t_seed[i])) for i in range(n)]

    # ------------------------------------------------------------------
    # STAGE A.2: Gap Minimization Polish (warm-started via AddHint from A.1!)
    # ------------------------------------------------------------------
    m_time, t_var, day_var, slot_var, day_act = _build_integer_time_model(
        sem_sessions,
        all_rooms,
        active_ids,
        teacher_sessions,
        group_track_sessions,
        add_day_slot_vars=True,
    )
    for i in range(n):
        m_time.AddHint(t_var[i], seed_t[i])
        m_time.AddHint(day_var[i], (seed_t[i] // NUM_SLOTS) + 1)
        m_time.AddHint(slot_var[i], (seed_t[i] % NUM_SLOTS) + 1)

    stage_a_obj: List[cp_model.LinearExpr] = []

    def add_gap_penalty(prefix: str, idxs: List[int], weight: int) -> None:
        uniq = list(dict.fromkeys(idxs))
        if len(uniq) <= 1:
            return
        for d_idx in range(NUM_DAYS):
            cnt_d = m_time.NewIntVar(0, len(uniq), f"cnt_{prefix}_{d_idx}")
            m_time.Add(cnt_d == sum(day_act[i][d_idx] for i in uniq))
            any_d = m_time.NewBoolVar(f"any_{prefix}_{d_idx}")
            m_time.Add(cnt_d >= 1).OnlyEnforceIf(any_d)
            m_time.Add(cnt_d == 0).OnlyEnforceIf(any_d.Not())

            min_s = m_time.NewIntVar(1, NUM_SLOTS, f"mins_{prefix}_{d_idx}")
            max_s = m_time.NewIntVar(0, NUM_SLOTS, f"maxs_{prefix}_{d_idx}")
            m_time.Add(min_s == 1).OnlyEnforceIf(any_d.Not())
            m_time.Add(max_s == 0).OnlyEnforceIf(any_d.Not())
            for i in uniq:
                m_time.Add(min_s <= slot_var[i]).OnlyEnforceIf(day_act[i][d_idx])
                m_time.Add(max_s >= slot_var[i]).OnlyEnforceIf(day_act[i][d_idx])

            gap_d = m_time.NewIntVar(0, NUM_SLOTS, f"gap_{prefix}_{d_idx}")
            m_time.Add(gap_d >= max_s - min_s + 1 - cnt_d)
            stage_a_obj.append(gap_d * weight)

    for t_i, idxs in enumerate(teacher_sessions.values()):
        add_gap_penalty(f"t{t_i}", idxs, weight=6)
    for g_i, idxs in enumerate(base_group_sessions.values()):
        add_gap_penalty(f"g{g_i}", idxs, weight=4)

    if stage_a_obj:
        m_time.Minimize(sum(stage_a_obj))

    solver_a = cp_model.CpSolver()
    solver_a.parameters.max_time_in_seconds = max(2.0, min(6.0, float(request.maxTimeSeconds) * 0.4))
    solver_a.parameters.num_search_workers = workers
    status_a = solver_a.Solve(m_time)

    if status_a in (cp_model.OPTIMAL, cp_model.FEASIBLE):
        final_t = [int(solver_a.Value(t_var[i])) for i in range(n)]
        a_obj_val = float(solver_a.ObjectiveValue())
    else:
        status_a = cp_model.FEASIBLE
        final_t = seed_t
        a_obj_val = 0.0

    assigned_day: List[int] = [(t // NUM_SLOTS) + 1 for t in final_t]
    assigned_slot: List[int] = [(t % NUM_SLOTS) + 1 for t in final_t]
    sessions_at_t: Dict[int, List[int]] = {}
    for i, chosen_t in enumerate(final_t):
        sessions_at_t.setdefault(chosen_t, []).append(i)

    # ------------------------------------------------------------------
    # STAGE B.1: Fast Exact Per-Slot Bipartite Room Assignment
    # ------------------------------------------------------------------
    b1_rooms: List[int] = [0] * n

    for t_val, t_idxs in sessions_at_t.items():
        if len(t_idxs) == 1:
            si = t_idxs[0]
            b1_rooms[si] = min(
                eligible_per_session[si],
                key=lambda r_idx: _compute_room_penalty(sem_sessions[si], all_rooms[r_idx]),
            )
            continue

        m_slot = cp_model.CpModel()
        sr_vars = []
        sr_pens = []
        for si in t_idxs:
            rv = m_slot.NewIntVarFromDomain(
                cp_model.Domain.FromValues(eligible_per_session[si]), f"sr_{si}"
            )
            pv = m_slot.NewIntVar(0, 50, f"sp_{si}")
            tuples = [
                (r_idx, _compute_room_penalty(sem_sessions[si], all_rooms[r_idx]))
                for r_idx in eligible_per_session[si]
            ]
            m_slot.AddAllowedAssignments([rv, pv], tuples)
            sr_vars.append(rv)
            sr_pens.append(pv)
        m_slot.AddAllDifferent(sr_vars)
        m_slot.Minimize(sum(sr_pens))

        s_slot = cp_model.CpSolver()
        s_slot.parameters.max_time_in_seconds = 1.0
        st_slot = s_slot.Solve(m_slot)
        if st_slot not in (cp_model.OPTIMAL, cp_model.FEASIBLE):
            status_name = s_slot.StatusName(st_slot)
            return SolveResponse(
                status=status_name,
                semester=request.semester,
                permanent_schedules=[],
                metrics=SolveMetrics(
                    semester=request.semester,
                    status=status_name,
                    solveTimeSeconds=round(time.perf_counter() - t_start, 4),
                    totalSessions=n,
                    assignedSessions=0,
                    preferredRoomMatches=0,
                    preferredRoomMatchRate=0.0,
                    uniqueTeacherDisciplineRooms=0,
                    teacherGaps=0,
                    groupGaps=0,
                    teacherBuildingSwitches=0,
                    groupBuildingSwitches=0,
                ),
                diagnostics=[
                    InfeasibilityDiagnostic(
                        reasonCode="ROOM_MATCHING_INFEASIBLE",
                        message=(
                            f"Слот {t_val} не удалось обеспечить аудиториями ({status_name}). "
                            "Возможен дефицит специализированных кабинетов."
                        ),
                    )
                ],
            )
        for pos, si in enumerate(t_idxs):
            b1_rooms[si] = int(s_slot.Value(sr_vars[pos]))

    # ------------------------------------------------------------------
    # STAGE B.2: Global Room Affinity + Same-Day Building Switch Polish
    # ------------------------------------------------------------------
    m_room = cp_model.CpModel()
    bldg_map = [BUILDING_INDEX.get(r.building, 0) for r in all_rooms]

    r_var = []
    rp_var = []
    bldg_var = []
    for i in range(n):
        rv = m_room.NewIntVarFromDomain(
            cp_model.Domain.FromValues(eligible_per_session[i]), f"r_{i}"
        )
        pv = m_room.NewIntVar(0, 50, f"rp_{i}")
        bv = m_room.NewIntVar(0, 2, f"b_{i}")
        tuples = [
            (r_idx, _compute_room_penalty(sem_sessions[i], all_rooms[r_idx]), bldg_map[r_idx])
            for r_idx in eligible_per_session[i]
        ]
        m_room.AddAllowedAssignments([rv, pv, bv], tuples)
        m_room.AddHint(rv, b1_rooms[i])
        r_var.append(rv)
        rp_var.append(pv)
        bldg_var.append(bv)

    for idxs in sessions_at_t.values():
        if len(idxs) > 1:
            m_room.AddAllDifferent([r_var[i] for i in idxs])

    stage_b_obj: List[cp_model.LinearExpr] = [pv * 10 for pv in rp_var]

    td_groups: Dict[Tuple[str, str, str], List[int]] = {}
    for i, sess in enumerate(sem_sessions):
        td_groups.setdefault((sess.teacher, sess.discipline, sess.sessionType), []).append(i)
    for idxs in td_groups.values():
        if len(idxs) >= 2:
            first_i = idxs[0]
            for other_i in idxs[1:]:
                diff_r = m_room.NewBoolVar(f"diff_r_{first_i}_{other_i}")
                m_room.Add(r_var[first_i] != r_var[other_i]).OnlyEnforceIf(diff_r)
                m_room.Add(r_var[first_i] == r_var[other_i]).OnlyEnforceIf(diff_r.Not())
                stage_b_obj.append(diff_r * 15)

    def add_bldg_switch_penalty(prefix: str, idxs: List[int], weight: int) -> None:
        by_day: Dict[int, List[int]] = {}
        for i in dict.fromkeys(idxs):
            by_day.setdefault(assigned_day[i], []).append(i)
        for d, d_idxs in by_day.items():
            if len(d_idxs) <= 1:
                continue
            min_b = m_room.NewIntVar(0, 2, f"minb_{prefix}_{d}")
            max_b = m_room.NewIntVar(0, 2, f"maxb_{prefix}_{d}")
            for i in d_idxs:
                m_room.Add(min_b <= bldg_var[i])
                m_room.Add(max_b >= bldg_var[i])
            b_span = m_room.NewIntVar(0, 2, f"bspan_{prefix}_{d}")
            m_room.Add(b_span == max_b - min_b)
            stage_b_obj.append(b_span * weight)

    for t_i, idxs in enumerate(teacher_sessions.values()):
        add_bldg_switch_penalty(f"t{t_i}", idxs, weight=12)
    for g_i, idxs in enumerate(base_group_sessions.values()):
        add_bldg_switch_penalty(f"g{g_i}", idxs, weight=10)

    m_room.Minimize(sum(stage_b_obj))

    solver_b = cp_model.CpSolver()
    remaining = max(2.0, float(request.maxTimeSeconds) - (time.perf_counter() - t_start))
    solver_b.parameters.max_time_in_seconds = remaining
    solver_b.parameters.num_search_workers = workers
    status_b = solver_b.Solve(m_room)
    elapsed = round(time.perf_counter() - t_start, 4)

    if status_b in (cp_model.OPTIMAL, cp_model.FEASIBLE):
        final_rooms = [int(solver_b.Value(r_var[i])) for i in range(n)]
        final_status = (
            "OPTIMAL"
            if (status_a == cp_model.OPTIMAL and status_b == cp_model.OPTIMAL)
            else "FEASIBLE"
        )
        obj_val = float(a_obj_val + solver_b.ObjectiveValue())
    else:
        final_rooms = b1_rooms
        final_status = "FEASIBLE"
        obj_val = float(a_obj_val)

    assigned: List[AssignedSlot] = []
    pref_matches = 0
    td_rooms: Dict[Tuple[str, str], Set[str]] = {}

    for i, sess in enumerate(sem_sessions):
        d = assigned_day[i]
        sl = assigned_slot[i]
        room = all_rooms[final_rooms[i]]
        sh, eh, sm, em, t_lbl = slot_to_times(sl)

        if sess.preferredRooms and room.id in sess.preferredRooms:
            pref_matches += 1
        elif not sess.preferredRooms and sess.sessionType == "lecture" and room.type == "LECTURE":
            pref_matches += 1

        td_rooms.setdefault((sess.teacher, sess.discipline), set()).add(room.id)
        assigned.append(
            AssignedSlot(
                sessionId=sess.id,
                semester=sess.semester,
                dayOfWeek=d,
                dayName=DAY_NAMES[d],
                slotIndex=sl,
                startHour=sh,
                endHour=eh,
                startMinute=sm,
                endMinute=em,
                timeLabel=t_lbl,
                roomId=room.id,
                building=room.building,
                floor=room.floor,
                roomNumber=room.number,
                roomCapacity=room.capacity,
                roomPcsCount=room.pcsCount,
                roomType=room.type,
                discipline=sess.discipline,
                sessionType=sess.sessionType,
                course=sess.course,
                level=sess.level,
                groupName=sess.groupName,
                groupTokens=sess.groupTokens,
                subgroupIndex=sess.subgroupIndex,
                students=sess.students,
                effectiveStudents=sess.effectiveStudents,
                teacher=sess.teacher,
                isLocked=sess.isLocked,
            )
        )

    def count_gaps_and_switches(buckets: Dict[str, List[AssignedSlot]]) -> Tuple[int, int]:
        total_gaps = 0
        total_switches = 0
        for items in buckets.values():
            by_day: Dict[int, List[AssignedSlot]] = {}
            for it in items:
                by_day.setdefault(it.dayOfWeek, []).append(it)
            for d_items in by_day.values():
                if len(d_items) > 1:
                    slots = sorted(x.slotIndex for x in d_items)
                    total_gaps += max(0, (slots[-1] - slots[0] + 1) - len(slots))
                    bldgs = {x.building for x in d_items}
                    total_switches += max(0, len(bldgs) - 1)
        return total_gaps, total_switches

    t_buckets: Dict[str, List[AssignedSlot]] = {}
    for a in assigned:
        t_buckets.setdefault(a.teacher, []).append(a)
    teacher_gaps, teacher_switches = count_gaps_and_switches(t_buckets)

    g_buckets: Dict[str, List[AssignedSlot]] = {}
    for a in assigned:
        for g in a.groupTokens or [a.groupName]:
            tracks = (
                [a.subgroupIndex]
                if a.subgroupIndex is not None
                else list(range(1, group_max_sg[g] + 1))
            )
            for k in tracks:
                g_buckets.setdefault(f"{g}#{k}", []).append(a)
    group_gaps, group_switches = count_gaps_and_switches(g_buckets)

    assigned.sort(key=lambda a: (a.dayOfWeek, a.slotIndex, a.building, a.roomNumber))

    metrics = SolveMetrics(
        semester=request.semester,
        status=final_status,
        solveTimeSeconds=elapsed,
        totalSessions=n,
        assignedSessions=len(assigned),
        preferredRoomMatches=pref_matches,
        preferredRoomMatchRate=round((pref_matches / n) * 100.0, 2) if n else 100.0,
        uniqueTeacherDisciplineRooms=sum(len(v) for v in td_rooms.values()),
        teacherGaps=teacher_gaps,
        groupGaps=group_gaps,
        teacherBuildingSwitches=teacher_switches,
        groupBuildingSwitches=group_switches,
        objectiveValue=obj_val,
    )

    return SolveResponse(
        status=final_status,
        semester=request.semester,
        permanent_schedules=assigned,
        metrics=metrics,
        diagnostics=[],
    )
