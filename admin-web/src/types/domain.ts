export type UserRole = 'ADMIN' | 'TEACHER' | 'STUDENT';

export interface UserProfile {
  uid: string;
  email: string;
  name?: string;
  role: UserRole;
  isTeacher: boolean;
  teacherId?: string;
}

export interface RoomItem {
  id: string;
  building: string;
  floor: number;
  number: number;
  capacity: number;
  pcsCount: number;
  hasProjector: boolean;
  type: string;
  isActive: boolean;
}

export interface ValidationWarning {
  code: string;
  severity: 'warning' | 'error' | 'info';
  source: string;
  message: string;
  rawValue?: string | null;
  rowRef?: string | null;
}

export interface SupervisionEntry {
  teacher: string;
  rawTeacher: string;
  position?: string | null;
  degree?: string | null;
  bachelor3: number;
  bachelor4: number;
  master1: number;
  master2: number;
  phd1: number;
  phd2: number;
  phd3: number;
  totalStudents: number;
}

export interface StaffMember {
  id: string;
  fullName: string;
  shortName: string;
  position: string;
  category: 'main' | 'internal_overtime' | 'external' | 'foreign' | 'unknown';
  fte: number;
  fteNorm: number;
  autumnClassroom: number;
  autumnNonClassroom: number;
  autumnTotal: number;
  springClassroom: number;
  springNonClassroom: number;
  springTotal: number;
  totalCredits: number;
  effectiveFte: number;
  overtimeCredits: number;
  isOverloaded: boolean;
  email?: string;
  supervision?: SupervisionEntry | null;
}

export interface WorkloadItem {
  id: string;
  semester: number;
  level: 'bachelor' | 'master' | 'phd' | 'minor' | 'other';
  specialty: string;
  discipline: string;
  groupName: string;
  students: number;
  streams: number;
  groups: number;
  subgroups: number;
  planLecture: number;
  planPractice: number;
  planLab: number;
  lectures: number;
  practices: number;
  labs: number;
  srop: number;
  exam: number;
  coursework: number;
  diploma: number;
  mgrw: number;
  dgrw: number;
  prodPractice: number;
  pedPractice: number;
  normControl: number;
  gac: number;
  classroomCredits: number;
  nonClassroomCredits: number;
  totalCredits: number;
  teacherAllocations: Record<string, number>;
  rawRowRef?: string | null;
}

export interface ScheduleSession {
  id: string;
  semester: number;
  course: number;
  level: string;
  specialty: string;
  discipline: string;
  sessionType: 'lecture' | 'practice' | 'lab';
  groupName: string;
  groupTokens: string[];
  subgroupIndex?: number | null;
  subgroupsTotal: number;
  students: number;
  effectiveStudents: number;
  hoursPerWeek: number;
  hourIndex: number;
  teacher: string;
  rawTeacher: string;
  preferredRoomNumbers: number[];
  preferredRooms: string[];
  isLocked: boolean;
  lockedDay?: number | null;
  lockedSlot?: number | null;
  lockedRoomId?: string | null;
  sourceSheet: string;
}

export interface AssignedSlot {
  sessionId: string;
  semester: number;
  dayOfWeek: number;
  dayName: string;
  slotIndex: number;
  startHour: number;
  endHour: number;
  startMinute: number;
  endMinute: number;
  timeLabel: string;
  roomId: string;
  building: string;
  floor: number;
  roomNumber: number;
  roomCapacity: number;
  roomPcsCount: number;
  roomType: string;
  discipline: string;
  sessionType: 'lecture' | 'practice' | 'lab';
  course: number;
  level: string;
  groupName: string;
  groupTokens: string[];
  subgroupIndex?: number | null;
  students: number;
  effectiveStudents: number;
  teacher: string;
  isLocked: boolean;
}

export interface SolveMetrics {
  semester: number;
  status: string;
  solveTimeSeconds: number;
  totalSessions: number;
  assignedSessions: number;
  preferredRoomMatches: number;
  preferredRoomMatchRate: number;
  uniqueTeacherDisciplineRooms: number;
  teacherGaps: number;
  groupGaps: number;
  teacherBuildingSwitches: number;
  groupBuildingSwitches: number;
  objectiveValue: number;
}

export interface InfeasibilityDiagnostic {
  reasonCode: string;
  message: string;
  sessionId?: string | null;
  discipline?: string | null;
  teacher?: string | null;
  groupName?: string | null;
  requiredCapacity?: number | null;
  details?: string | null;
}

export interface SolveResponse {
  status: string;
  semester: number;
  permanent_schedules: AssignedSlot[];
  metrics: SolveMetrics;
  diagnostics: InfeasibilityDiagnostic[];
}

export interface ImportResponse {
  staff: StaffMember[];
  workload: WorkloadItem[];
  supervision: SupervisionEntry[];
  sessions: ScheduleSession[];
  warnings: ValidationWarning[];
  stats: Record<string, number | string>;
}

export interface TeacherInvite {
  email: string;
  teacherId: string;
  fullName: string;
  updatedAt: number;
  invitedBy: string;
}

export type AcknowledgmentStatus = 'PENDING' | 'CONFIRMED' | 'CHANGE_REQUESTED' | 'RESOLVED';

export interface WorkloadAcknowledgment {
  teacherId: string;
  teacherName: string;
  status: 'CONFIRMED' | 'CHANGE_REQUESTED' | 'RESOLVED';
  comment: string;
  updatedAt: number;
  updatedByUid: string;
  updatedByEmail: string;
}

export interface CreditRecalcRequest {
  staff: Array<{
    fullName: string;
    position: string;
    fte: number;
    category: StaffMember['category'];
  }>;
  items: Array<{
    id: string;
    semester: number;
    teacher: string;
    discipline: string;
    students: number;
    streams: number;
    groups: number;
    subgroups: number;
    planLecture: number;
    planPractice: number;
    planLab: number;
    hasSrop: boolean;
    hasExam: boolean;
    hasCoursework: boolean;
    diplomaStudents: number;
    mgrwStudents: number;
    dgrwStudents: number;
    dgrwForeignStudents: number;
    prodPracticeStudents: number;
    pedPracticeStudents: number;
    pedPracticeCredits: number;
    normControlStudents: number;
    gacStudents: number;
    gacCoeff: number;
  }>;
}

export interface CreditRecalcResponse {
  items: Array<{
    id: string;
    semester: number;
    teacher: string;
    discipline: string;
    lectures: number;
    practices: number;
    labs: number;
    classroomCredits: number;
    nonClassroomCredits: number;
    totalCredits: number;
  }>;
  staffBalance: StaffMember[];
  departmentTotalCredits: number;
  autumnTotalCredits: number;
  springTotalCredits: number;
}
