"""Pydantic schemas for scheduler-api."""

from __future__ import annotations

from typing import Dict, List, Literal, Optional
from pydantic import BaseModel, Field


class RoomItem(BaseModel):
    id: str
    building: str
    floor: int
    number: int
    capacity: int
    pcsCount: int
    hasProjector: bool = True
    type: str
    isActive: bool = True


class ValidationWarning(BaseModel):
    code: str
    severity: Literal["warning", "error", "info"] = "warning"
    source: str
    message: str
    rawValue: Optional[str] = None
    rowRef: Optional[str] = None


class SupervisionEntry(BaseModel):
    teacher: str
    rawTeacher: str
    position: Optional[str] = None
    degree: Optional[str] = None
    bachelor3: float = 0.0
    bachelor4: float = 0.0
    master1: float = 0.0
    master2: float = 0.0
    phd1: float = 0.0
    phd2: float = 0.0
    phd3: float = 0.0
    totalStudents: float = 0.0


class StaffMember(BaseModel):
    id: str
    fullName: str
    shortName: str
    position: str
    category: Literal["main", "internal_overtime", "external", "foreign", "unknown"] = "main"
    fte: float = 1.0
    fteNorm: float = 0.0
    autumnClassroom: float = 0.0
    autumnNonClassroom: float = 0.0
    autumnTotal: float = 0.0
    springClassroom: float = 0.0
    springNonClassroom: float = 0.0
    springTotal: float = 0.0
    totalCredits: float = 0.0
    effectiveFte: float = 0.0
    overtimeCredits: float = 0.0
    isOverloaded: bool = False
    supervision: Optional[SupervisionEntry] = None


class WorkloadItem(BaseModel):
    id: str
    semester: int
    level: Literal["bachelor", "master", "phd", "minor", "other"] = "bachelor"
    specialty: str = ""
    discipline: str
    groupName: str = ""
    students: int = 0
    streams: float = 0.0
    groups: float = 0.0
    subgroups: float = 0.0
    planLecture: float = 0.0
    planPractice: float = 0.0
    planLab: float = 0.0
    lectures: float = 0.0
    practices: float = 0.0
    labs: float = 0.0
    srop: float = 0.0
    exam: float = 0.0
    coursework: float = 0.0
    diploma: float = 0.0
    mgrw: float = 0.0
    dgrw: float = 0.0
    prodPractice: float = 0.0
    pedPractice: float = 0.0
    normControl: float = 0.0
    gac: float = 0.0
    classroomCredits: float = 0.0
    nonClassroomCredits: float = 0.0
    totalCredits: float = 0.0
    teacherAllocations: Dict[str, float] = Field(default_factory=dict)
    rawRowRef: Optional[str] = None


class ScheduleSession(BaseModel):
    id: str
    semester: int
    course: int = 1
    level: str = "bachelor"
    specialty: str = ""
    discipline: str
    sessionType: Literal["lecture", "practice", "lab"]
    groupName: str
    groupTokens: List[str] = Field(default_factory=list)
    subgroupIndex: Optional[int] = None
    subgroupsTotal: int = 1
    students: int = 0
    effectiveStudents: int = 0
    hoursPerWeek: int = 1
    hourIndex: int = 1
    teacher: str
    rawTeacher: str = ""
    preferredRoomNumbers: List[int] = Field(default_factory=list)
    preferredRooms: List[str] = Field(default_factory=list)
    isLocked: bool = False
    lockedDay: Optional[int] = None
    lockedSlot: Optional[int] = None
    lockedRoomId: Optional[str] = None
    sourceSheet: str = ""


class AssignedSlot(BaseModel):
    sessionId: str
    semester: int
    dayOfWeek: int
    dayName: str
    slotIndex: int
    startHour: int
    endHour: int
    startMinute: int
    endMinute: int
    timeLabel: str
    roomId: str
    building: str
    floor: int
    roomNumber: int
    roomCapacity: int
    roomPcsCount: int
    roomType: str
    discipline: str
    sessionType: Literal["lecture", "practice", "lab"]
    course: int
    level: str
    groupName: str
    groupTokens: List[str] = Field(default_factory=list)
    subgroupIndex: Optional[int] = None
    students: int
    effectiveStudents: int
    teacher: str
    isLocked: bool = False


class InfeasibilityDiagnostic(BaseModel):
    reasonCode: str
    message: str
    sessionId: Optional[str] = None
    discipline: Optional[str] = None
    teacher: Optional[str] = None
    groupName: Optional[str] = None
    requiredCapacity: Optional[int] = None
    details: Optional[str] = None


class SolveMetrics(BaseModel):
    semester: int
    status: str
    solveTimeSeconds: float
    totalSessions: int
    assignedSessions: int
    preferredRoomMatches: int
    preferredRoomMatchRate: float
    uniqueTeacherDisciplineRooms: int
    teacherGaps: int
    groupGaps: int
    teacherBuildingSwitches: int
    groupBuildingSwitches: int
    objectiveValue: float = 0.0


class SolveRequest(BaseModel):
    semester: int = 1
    sessions: List[ScheduleSession]
    rooms: Optional[List[RoomItem]] = None
    inactiveRoomIds: List[str] = Field(default_factory=list)
    maxTimeSeconds: float = 15.0


class SolveResponse(BaseModel):
    status: str
    semester: int
    permanent_schedules: List[AssignedSlot] = Field(default_factory=list)
    metrics: SolveMetrics
    diagnostics: List[InfeasibilityDiagnostic] = Field(default_factory=list)


class CreditItemInput(BaseModel):
    id: str = "item"
    semester: int = 1
    teacher: str
    discipline: str = ""
    students: int = 0
    streams: float = 0.0
    groups: float = 0.0
    subgroups: float = 0.0
    planLecture: float = 0.0
    planPractice: float = 0.0
    planLab: float = 0.0
    hasSrop: bool = False
    hasExam: bool = False
    hasCoursework: bool = False
    diplomaStudents: float = 0.0
    mgrwStudents: float = 0.0
    dgrwStudents: float = 0.0
    dgrwForeignStudents: float = 0.0
    prodPracticeStudents: float = 0.0
    pedPracticeStudents: float = 0.0
    pedPracticeCredits: float = 1.0
    normControlStudents: float = 0.0
    gacStudents: float = 0.0
    gacCoeff: float = 0.08


class CreditStaffInput(BaseModel):
    fullName: str
    position: str = "Старший преподаватель"
    fte: float = 1.0
    category: Literal["main", "internal_overtime", "external", "foreign", "unknown"] = "main"


class CreditRecalcRequest(BaseModel):
    staff: List[CreditStaffInput] = Field(default_factory=list)
    items: List[CreditItemInput] = Field(default_factory=list)


class CreditItemOutput(BaseModel):
    id: str
    semester: int
    teacher: str
    discipline: str
    lectures: float
    practices: float
    labs: float
    srop: float
    exam: float
    coursework: float
    diploma: float
    mgrw: float
    dgrw: float
    prodPractice: float
    pedPractice: float
    normControl: float
    gac: float
    classroomCredits: float
    nonClassroomCredits: float
    totalCredits: float


class CreditRecalcResponse(BaseModel):
    items: List[CreditItemOutput]
    staffBalance: List[StaffMember]
    departmentTotalCredits: float
    autumnTotalCredits: float
    springTotalCredits: float


class ImportResponse(BaseModel):
    staff: List[StaffMember]
    workload: List[WorkloadItem]
    supervision: List[SupervisionEntry]
    sessions: List[ScheduleSession]
    warnings: List[ValidationWarning]
    stats: Dict[str, int | float | str] = Field(default_factory=dict)


class ExportWorkloadRequest(BaseModel):
    staff: List[StaffMember]
    workload: List[WorkloadItem] = Field(default_factory=list)
    filename: str = "department_workload.xlsx"


class ExportIndividualRequest(BaseModel):
    staff: List[StaffMember]
    workload: List[WorkloadItem] = Field(default_factory=list)
    filename: str = "individual_loads.xlsx"


class ExportScheduleRequest(BaseModel):
    semester: int = 1
    schedules: List[AssignedSlot]
    rooms: Optional[List[RoomItem]] = None
    filename: str = "schedule_assigned.xlsx"
