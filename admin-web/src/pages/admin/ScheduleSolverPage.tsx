import React, { useMemo, useState } from 'react';
import { AlertTriangle, CheckCircle2, Cpu, Send } from 'lucide-react';
import { WeeklyTimetableGrid } from '../../components/WeeklyTimetableGrid';
import { firestoreService } from '../../lib/firestoreService';
import { schedulerApi } from '../../lib/schedulerApi';
import type {
  AssignedSlot,
  InfeasibilityDiagnostic,
  RoomItem,
  ScheduleSession,
  SolveMetrics,
} from '../../types/domain';

interface ScheduleSolverPageProps {
  semester: 1 | 2;
  onChangeSemester: (sem: 1 | 2) => void;
  sessions: ScheduleSession[];
  rooms: RoomItem[];
  schedules: AssignedSlot[];
  onSchedulesUpdated: (semester: number, slots: AssignedSlot[]) => void;
}

export const ScheduleSolverPage: React.FC<ScheduleSolverPageProps> = ({
  semester,
  onChangeSemester,
  sessions,
  rooms,
  schedules,
  onSchedulesUpdated,
}) => {
  const [solving, setSolving] = useState(false);
  const [publishing, setPublishing] = useState(false);
  const [metrics, setMetrics] = useState<SolveMetrics | null>(null);
  const [diagnostics, setDiagnostics] = useState<InfeasibilityDiagnostic[]>([]);
  const [statusMsg, setStatusMsg] = useState<string | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const [teacherFilter, setTeacherFilter] = useState('');
  const [groupFilter, setGroupFilter] = useState('');
  const [roomFilter, setRoomFilter] = useState('');

  const semSlots = useMemo(
    () => schedules.filter((s) => s.semester === semester),
    [schedules, semester],
  );

  const teachersList = useMemo(
    () => Array.from(new Set(semSlots.map((s) => s.teacher))).sort(),
    [semSlots],
  );
  const groupsList = useMemo(
    () => Array.from(new Set(semSlots.flatMap((s) => s.groupTokens?.length ? s.groupTokens : [s.groupName]))).sort(),
    [semSlots],
  );
  const roomsList = useMemo(
    () => Array.from(new Set(semSlots.map((s) => s.roomId))).sort(),
    [semSlots],
  );

  const filteredSlots = useMemo(() => {
    return semSlots.filter((s) => {
      if (teacherFilter && s.teacher !== teacherFilter) return false;
      if (groupFilter) {
        const tokens = s.groupTokens?.length ? s.groupTokens : [s.groupName];
        if (!tokens.includes(groupFilter) && s.groupName !== groupFilter) return false;
      }
      if (roomFilter && s.roomId !== roomFilter) return false;
      return true;
    });
  }, [semSlots, teacherFilter, groupFilter, roomFilter]);

  const handleSolve = async () => {
    const semSessions = sessions.filter((s) => s.semester === semester);
    if (semSessions.length === 0) {
      setErrorMsg('Нет учебных занятий для выбранного семестра. Сначала импортируйте Excel кафедры.');
      return;
    }

    // Preserve any user-locked slots from the current schedule
    const lockedBySessionId = new Map(
      semSlots.filter((sl) => sl.isLocked).map((sl) => [sl.sessionId, sl]),
    );
    const enrichedSessions: ScheduleSession[] = semSessions.map((sess) => {
      const locked = lockedBySessionId.get(sess.id);
      if (!locked) return { ...sess, isLocked: false };
      return {
        ...sess,
        isLocked: true,
        lockedDay: locked.dayOfWeek,
        lockedSlot: locked.slotIndex,
        lockedRoomId: locked.roomId,
      };
    });

    const inactiveRoomIds = rooms.filter((r) => !r.isActive).map((r) => r.id);

    setSolving(true);
    setErrorMsg(null);
    setStatusMsg(null);
    setDiagnostics([]);
    try {
      const res = await schedulerApi.solveSchedule({
        semester,
        sessions: enrichedSessions,
        rooms,
        inactiveRoomIds,
        maxTimeSeconds: 15,
      });
      setMetrics(res.metrics);
      setDiagnostics(res.diagnostics || []);
      if (res.status === 'OPTIMAL' || res.status === 'FEASIBLE') {
        onSchedulesUpdated(semester, res.permanent_schedules);
        setStatusMsg(
          `Расписание (${semester} сем.) сгенерировано: ${res.status} за ${res.metrics.solveTimeSeconds.toFixed(2)} сек (${res.permanent_schedules.length} пар).`,
        );
      } else {
        setErrorMsg(`Солвер вернул статус ${res.status}. Проверьте диагностику ограничений ниже.`);
      }
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Ошибка вызова /schedule/solve');
    } finally {
      setSolving(false);
    }
  };

  const handleToggleLock = (target: AssignedSlot) => {
    const next = semSlots.map((sl) =>
      sl.sessionId === target.sessionId ? { ...sl, isLocked: !sl.isLocked } : sl,
    );
    onSchedulesUpdated(semester, next);
  };

  const handlePublish = async () => {
    if (semSlots.length === 0) return;
    setPublishing(true);
    setErrorMsg(null);
    setStatusMsg(null);
    try {
      await firestoreService.publishSemesterSchedule(semester, semSlots);
      setStatusMsg(
        `Опубликовано в SmartCampus Firestore (permanent_schedules): ${semSlots.length} занятий за ${semester} семестр.`,
      );
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Ошибка публикации в Firestore');
    } finally {
      setPublishing(false);
    }
  };

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-navy-900">Расписание и аудитории (OR-Tools CP-SAT)</h1>
          <p className="text-sm text-slate-500 mt-1">
            Бесконфликтное распределение по сетке Пн–Сб × 8 слотов с учётом ПК-классов и вместимости
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2.5">
          <div className="flex rounded-xl border border-slate-200 bg-white p-1">
            <button
              type="button"
              onClick={() => onChangeSemester(1)}
              className={`px-3 py-1.5 rounded-lg text-xs font-semibold ${
                semester === 1 ? 'bg-navy-900 text-white' : 'text-slate-600'
              }`}
            >
              1 семестр
            </button>
            <button
              type="button"
              onClick={() => onChangeSemester(2)}
              className={`px-3 py-1.5 rounded-lg text-xs font-semibold ${
                semester === 2 ? 'bg-navy-900 text-white' : 'text-slate-600'
              }`}
            >
              2 семестр
            </button>
          </div>

          <button
            type="button"
            disabled={solving}
            onClick={() => void handleSolve()}
            className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-navy-900 text-white text-sm font-semibold hover:bg-navy-800 disabled:opacity-50"
          >
            <Cpu className="w-4 h-4 text-gold-400" />
            {solving ? 'Оптимизация CP-SAT...' : 'Сгенерировать расписание (CP-SAT)'}
          </button>

          <button
            type="button"
            disabled={publishing || semSlots.length === 0}
            onClick={() => void handlePublish()}
            className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-gradient-to-r from-gold-300 via-gold-400 to-gold-500 text-navy-950 text-sm font-bold hover:brightness-105 disabled:opacity-50"
          >
            <Send className="w-4 h-4" />
            {publishing ? 'Публикация...' : 'Опубликовать расписание в SmartCampus'}
          </button>
        </div>
      </div>

      {metrics && (
        <div className="grid grid-cols-2 sm:grid-cols-5 gap-3">
          <div className="bg-white rounded-xl border border-slate-200 p-3">
            <div className="text-[11px] text-slate-500 uppercase">Статус</div>
            <div className="text-base font-bold text-navy-900">{metrics.status}</div>
          </div>
          <div className="bg-white rounded-xl border border-slate-200 p-3">
            <div className="text-[11px] text-slate-500 uppercase">Время</div>
            <div className="text-base font-bold text-navy-900 tabular-nums">{metrics.solveTimeSeconds.toFixed(2)} с</div>
          </div>
          <div className="bg-white rounded-xl border border-slate-200 p-3">
            <div className="text-[11px] text-slate-500 uppercase">Пул кафедры</div>
            <div className="text-base font-bold text-emerald-700 tabular-nums">{metrics.preferredRoomMatchRate}%</div>
          </div>
          <div className="bg-white rounded-xl border border-slate-200 p-3">
            <div className="text-[11px] text-slate-500 uppercase">Окна (ППС / Гр.)</div>
            <div className="text-base font-bold text-navy-900 tabular-nums">
              {metrics.teacherGaps} / {metrics.groupGaps}
            </div>
          </div>
          <div className="bg-white rounded-xl border border-slate-200 p-3">
            <div className="text-[11px] text-slate-500 uppercase">Переходы корпусов</div>
            <div className="text-base font-bold text-navy-900 tabular-nums">
              {metrics.teacherBuildingSwitches} / {metrics.groupBuildingSwitches}
            </div>
          </div>
        </div>
      )}

      {statusMsg && (
        <div className="p-3.5 rounded-xl bg-emerald-50 border border-emerald-200 text-emerald-800 text-sm flex items-center gap-2">
          <CheckCircle2 className="w-4 h-4 shrink-0 text-emerald-600" />
          {statusMsg}
        </div>
      )}
      {errorMsg && (
        <div className="p-3.5 rounded-xl bg-red-50 border border-red-200 text-red-700 text-sm">
          {errorMsg}
        </div>
      )}

      {diagnostics.length > 0 && (
        <div className="bg-red-50 border border-red-200 rounded-xl p-4 space-y-2">
          <div className="flex items-center gap-2 font-bold text-red-800 text-sm">
            <AlertTriangle className="w-4 h-4" />
            Диагностика конфликтов ({diagnostics.length})
          </div>
          {diagnostics.map((d, idx) => (
            <div key={idx} className="text-xs text-red-700">
              <span className="font-mono font-semibold mr-2">[{d.reasonCode}]</span>
              {d.message}
            </div>
          ))}
        </div>
      )}

      {/* Filters */}
      <div className="flex flex-wrap items-center gap-3 bg-white p-3.5 rounded-xl border border-slate-200">
        <select
          value={teacherFilter}
          onChange={(e) => setTeacherFilter(e.target.value)}
          className="rounded-lg border border-slate-300 px-3 py-1.5 text-xs min-w-[200px]"
        >
          <option value="">Все преподаватели ({teachersList.length})</option>
          {teachersList.map((t) => (
            <option key={t} value={t}>
              {t}
            </option>
          ))}
        </select>

        <select
          value={groupFilter}
          onChange={(e) => setGroupFilter(e.target.value)}
          className="rounded-lg border border-slate-300 px-3 py-1.5 text-xs min-w-[170px]"
        >
          <option value="">Все группы ({groupsList.length})</option>
          {groupsList.map((g) => (
            <option key={g} value={g}>
              {g}
            </option>
          ))}
        </select>

        <select
          value={roomFilter}
          onChange={(e) => setRoomFilter(e.target.value)}
          className="rounded-lg border border-slate-300 px-3 py-1.5 text-xs min-w-[150px]"
        >
          <option value="">Все аудитории ({roomsList.length})</option>
          {roomsList.map((r) => (
            <option key={r} value={r}>
              {r}
            </option>
          ))}
        </select>

        <span className="ml-auto text-xs text-slate-500">
          Показано занятий: <strong className="text-navy-900">{filteredSlots.length}</strong> из {semSlots.length}
        </span>
      </div>

      <WeeklyTimetableGrid slots={filteredSlots} onToggleLock={handleToggleLock} />
    </div>
  );
};
