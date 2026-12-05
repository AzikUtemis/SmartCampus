import type {
  AssignedSlot,
  CreditRecalcRequest,
  CreditRecalcResponse,
  ImportResponse,
  RoomItem,
  ScheduleSession,
  SolveResponse,
  StaffMember,
  WorkloadItem,
} from '../types/domain';

const API_BASE = (
  (import.meta.env.VITE_SCHEDULER_API_URL as string | undefined) || 'http://127.0.0.1:8000'
).replace(/\/+$/, '');

export interface HealthStatus {
  status: string;
  service: string;
  roomsCount: number;
}

async function handleJson<T>(res: Response): Promise<T> {
  if (!res.ok) {
    const text = await res.text().catch(() => res.statusText);
    throw new Error(`Ошибка API (${res.status}): ${text}`);
  }
  return (await res.json()) as T;
}

async function triggerDownload(res: Response, fallbackName: string): Promise<void> {
  if (!res.ok) {
    const text = await res.text().catch(() => res.statusText);
    throw new Error(`Ошибка экспорта (${res.status}): ${text}`);
  }
  const blob = await res.blob();
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = fallbackName;
  document.body.appendChild(a);
  a.click();
  a.remove();
  URL.revokeObjectURL(url);
}

export const schedulerApi = {
  baseUrl: API_BASE,

  async getHealth(timeoutMs = 60_000): Promise<HealthStatus> {
    const controller = new AbortController();
    const timer = window.setTimeout(() => controller.abort(), timeoutMs);
    try {
      const res = await fetch(`${API_BASE}/health`, { signal: controller.signal });
      return handleJson<HealthStatus>(res);
    } finally {
      window.clearTimeout(timer);
    }
  },

  async getRooms(): Promise<RoomItem[]> {
    const res = await fetch(`${API_BASE}/rooms`);
    return handleJson<RoomItem[]>(res);
  },

  async importLocal(): Promise<ImportResponse> {
    const res = await fetch(`${API_BASE}/import/local`, { method: 'POST' });
    return handleJson<ImportResponse>(res);
  },

  async importUpload(files: File[]): Promise<ImportResponse> {
    const formData = new FormData();
    files.forEach((f) => formData.append('files', f));
    const res = await fetch(`${API_BASE}/import/upload`, {
      method: 'POST',
      body: formData,
    });
    return handleJson<ImportResponse>(res);
  },

  async recalculateCredits(payload: CreditRecalcRequest): Promise<CreditRecalcResponse> {
    const res = await fetch(`${API_BASE}/credits/recalculate`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    });
    return handleJson<CreditRecalcResponse>(res);
  },

  async solveSchedule(params: {
    semester: number;
    sessions: ScheduleSession[];
    rooms?: RoomItem[];
    inactiveRoomIds?: string[];
    maxTimeSeconds?: number;
  }): Promise<SolveResponse> {
    const res = await fetch(`${API_BASE}/schedule/solve`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        semester: params.semester,
        sessions: params.sessions,
        rooms: params.rooms,
        inactiveRoomIds: params.inactiveRoomIds ?? [],
        maxTimeSeconds: params.maxTimeSeconds ?? 15,
      }),
    });
    return handleJson<SolveResponse>(res);
  },

  async downloadWorkloadXlsx(staff: StaffMember[], workload: WorkloadItem[]): Promise<void> {
    const res = await fetch(`${API_BASE}/export/workload`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ staff, workload, filename: 'department_workload.xlsx' }),
    });
    await triggerDownload(res, 'department_workload.xlsx');
  },

  async downloadIndividualXlsx(
    staff: StaffMember[],
    workload: WorkloadItem[],
    filename = 'individual_loads.xlsx',
  ): Promise<void> {
    const res = await fetch(`${API_BASE}/export/individual`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ staff, workload, filename }),
    });
    await triggerDownload(res, filename);
  },

  async downloadScheduleXlsx(
    semester: number,
    schedules: AssignedSlot[],
    rooms?: RoomItem[],
  ): Promise<void> {
    const res = await fetch(`${API_BASE}/export/schedule`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        semester,
        schedules,
        rooms,
        filename: 'schedule_assigned.xlsx',
      }),
    });
    await triggerDownload(res, 'schedule_assigned.xlsx');
  },
};
