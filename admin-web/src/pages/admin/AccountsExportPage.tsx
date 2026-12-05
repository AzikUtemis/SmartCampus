import React, { useMemo, useState } from 'react';
import { CheckCheck, CheckCircle2, Clock, Download, Filter, MailPlus, MessageSquareWarning } from 'lucide-react';
import { useAuth } from '../../context/AuthContext';
import { firestoreService } from '../../lib/firestoreService';
import { schedulerApi } from '../../lib/schedulerApi';
import type {
  AssignedSlot,
  RoomItem,
  StaffMember,
  TeacherInvite,
  WorkloadAcknowledgment,
  WorkloadItem,
} from '../../types/domain';

interface AccountsExportPageProps {
  staff: StaffMember[];
  workload: WorkloadItem[];
  schedules: AssignedSlot[];
  rooms: RoomItem[];
  semester: 1 | 2;
  invites: TeacherInvite[];
  acknowledgments: WorkloadAcknowledgment[];
  onInviteSaved: (inv: TeacherInvite) => void;
}

export const AccountsExportPage: React.FC<AccountsExportPageProps> = ({
  staff,
  workload,
  schedules,
  rooms,
  semester,
  invites,
  acknowledgments,
  onInviteSaved,
}) => {
  const { profile } = useAuth();
  const [emailInputs, setEmailInputs] = useState<Record<string, string>>({});
  const [savingId, setSavingId] = useState<string | null>(null);
  const [resolvingId, setResolvingId] = useState<string | null>(null);
  const [onlyChangeRequested, setOnlyChangeRequested] = useState(false);
  const [exporting, setExporting] = useState<string | null>(null);
  const [msg, setMsg] = useState<string | null>(null);
  const [errMsg, setErrMsg] = useState<string | null>(null);

  const inviteByTeacherId = useMemo(
    () => new Map(invites.map((i) => [i.teacherId, i])),
    [invites],
  );
  const ackByTeacherId = useMemo(
    () => new Map(acknowledgments.map((a) => [a.teacherId, a])),
    [acknowledgments],
  );

  const confirmedCount = acknowledgments.filter((a) => a.status === 'CONFIRMED').length;
  const changeCount = acknowledgments.filter((a) => a.status === 'CHANGE_REQUESTED').length;
  const resolvedCount = acknowledgments.filter((a) => a.status === 'RESOLVED').length;

  const displayedStaff = useMemo(() => {
    if (!onlyChangeRequested) return staff;
    return staff.filter((m) => ackByTeacherId.get(m.id)?.status === 'CHANGE_REQUESTED');
  }, [staff, onlyChangeRequested, ackByTeacherId]);

  const handleResolveAck = async (member: StaffMember, ack: WorkloadAcknowledgment) => {
    setResolvingId(member.id);
    setMsg(null);
    setErrMsg(null);
    try {
      await firestoreService.resolveAcknowledgment(
        ack,
        profile?.uid || 'admin',
        profile?.email || 'admin',
      );
      setMsg(`Обращение преподавателя ${member.fullName} отмечено как решённое.`);
    } catch (err) {
      setErrMsg(err instanceof Error ? err.message : 'Ошибка обновления статуса обращения');
    } finally {
      setResolvingId(null);
    }
  };

  const handleSaveInvite = async (member: StaffMember) => {
    const existing = inviteByTeacherId.get(member.id)?.email || member.email || '';
    const email = (emailInputs[member.id] ?? existing).trim().toLowerCase();
    if (!email || !email.includes('@')) {
      setErrMsg(`Укажите корректный email для ${member.fullName}`);
      return;
    }
    setSavingId(member.id);
    setMsg(null);
    setErrMsg(null);
    try {
      const saved = await firestoreService.assignTeacherInvite({
        teacherId: member.id,
        fullName: member.fullName,
        email,
        invitedBy: profile?.email || 'admin',
      });
      onInviteSaved(saved);
      setMsg(`Приглашение teacher_invites/${saved.email} привязано к ${member.fullName}.`);
    } catch (err) {
      setErrMsg(err instanceof Error ? err.message : 'Ошибка сохранения инвайта');
    } finally {
      setSavingId(null);
    }
  };

  const runExport = async (kind: 'workload' | 'individual' | 'schedule') => {
    setExporting(kind);
    setErrMsg(null);
    try {
      if (kind === 'workload') {
        await schedulerApi.downloadWorkloadXlsx(staff, workload);
      } else if (kind === 'individual') {
        await schedulerApi.downloadIndividualXlsx(staff, workload);
      } else {
        await schedulerApi.downloadScheduleXlsx(semester, schedules, rooms);
      }
    } catch (err) {
      setErrMsg(err instanceof Error ? err.message : 'Ошибка выгрузки .xlsx');
    } finally {
      setExporting(null);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-navy-900">Аккаунты ППС, согласование и Экспорт .xlsx</h1>
          <p className="text-sm text-slate-500 mt-1">
            Привязка @enu.kz для автоактивации роли TEACHER, живые статусы согласования и официальные отчёты
          </p>
        </div>

        <div className="flex flex-wrap gap-2.5">
          <button
            type="button"
            disabled={exporting !== null || staff.length === 0}
            onClick={() => void runExport('workload')}
            className="inline-flex items-center gap-2 px-3.5 py-2 rounded-xl bg-navy-900 text-white text-xs font-semibold hover:bg-navy-800 disabled:opacity-50"
          >
            <Download className="w-3.5 h-3.5 text-gold-400" />
            {exporting === 'workload' ? 'Генерация...' : 'department_workload.xlsx'}
          </button>
          <button
            type="button"
            disabled={exporting !== null || staff.length === 0}
            onClick={() => void runExport('individual')}
            className="inline-flex items-center gap-2 px-3.5 py-2 rounded-xl bg-navy-900 text-white text-xs font-semibold hover:bg-navy-800 disabled:opacity-50"
          >
            <Download className="w-3.5 h-3.5 text-gold-400" />
            {exporting === 'individual' ? 'Генерация...' : 'individual_loads.xlsx'}
          </button>
          <button
            type="button"
            disabled={exporting !== null || schedules.length === 0}
            onClick={() => void runExport('schedule')}
            className="inline-flex items-center gap-2 px-3.5 py-2 rounded-xl bg-gradient-to-r from-gold-300 via-gold-400 to-gold-500 text-navy-950 text-xs font-bold hover:brightness-105 disabled:opacity-50"
          >
            <Download className="w-3.5 h-3.5" />
            {exporting === 'schedule' ? 'Генерация...' : 'schedule_assigned.xlsx'}
          </button>
        </div>
      </div>

      <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
        <div className="bg-white rounded-xl border border-slate-200 p-4">
          <div className="text-xs text-slate-500 uppercase">Ознакомлен и согласен</div>
          <div className="text-2xl font-bold text-emerald-700 mt-1 tabular-nums">{confirmedCount}</div>
        </div>
        <div className="bg-white rounded-xl border border-slate-200 p-4">
          <div className="text-xs text-slate-500 uppercase">Запросы на правку</div>
          <div className="text-2xl font-bold text-amber-600 mt-1 tabular-nums">{changeCount}</div>
        </div>
        <div className="bg-white rounded-xl border border-slate-200 p-4">
          <div className="text-xs text-slate-500 uppercase">Ожидают ответа</div>
          <div className="text-2xl font-bold text-navy-900 mt-1 tabular-nums">
            {Math.max(0, staff.length - confirmedCount - changeCount - resolvedCount)}
          </div>
        </div>
      </div>

      <div className="flex flex-wrap items-center justify-between gap-3">
        <button
          type="button"
          onClick={() => setOnlyChangeRequested((prev) => !prev)}
          className={`inline-flex items-center gap-2 px-3.5 py-2 rounded-xl text-xs font-semibold border transition-colors ${
            onlyChangeRequested
              ? 'bg-amber-100 border-amber-400 text-amber-900'
              : 'bg-white border-slate-200 text-slate-700 hover:bg-slate-50'
          }`}
        >
          <Filter className="w-3.5 h-3.5" />
          Только запросы на правку ({changeCount})
        </button>
        {onlyChangeRequested && (
          <span className="text-xs text-slate-500">
            Показано обращений: {displayedStaff.length} из {staff.length}
          </span>
        )}
      </div>

      {msg && (
        <div className="p-3 rounded-xl bg-emerald-50 border border-emerald-200 text-emerald-800 text-sm">
          {msg}
        </div>
      )}
      {errMsg && (
        <div className="p-3 rounded-xl bg-red-50 border border-red-200 text-red-700 text-sm">
          {errMsg}
        </div>
      )}

      <div className="bg-white rounded-xl border border-slate-200 shadow-xs overflow-x-auto">
        <table className="w-full text-xs border-collapse">
          <thead>
            <tr className="bg-navy-900 text-white text-left">
              <th className="px-3 py-3">№</th>
              <th className="px-3 py-3">Преподаватель (staffId)</th>
              <th className="px-3 py-3">Корпоративный Email (@enu.kz)</th>
              <th className="px-3 py-3">Статус согласования</th>
              <th className="px-3 py-3">Комментарий ППС</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {displayedStaff.length === 0 ? (
              <tr>
                <td colSpan={5} className="px-4 py-8 text-center text-slate-400 text-xs">
                  {onlyChangeRequested
                    ? 'Нет активных запросов на правку от преподавателей.'
                    : 'Список ППС пуст. Загрузите Excel-данные на вкладке импорта.'}
                </td>
              </tr>
            ) : (
              displayedStaff.map((m, idx) => {
                const invEmail = inviteByTeacherId.get(m.id)?.email || m.email || '';
                const ack = ackByTeacherId.get(m.id);
                const val = emailInputs[m.id] ?? invEmail;
                return (
                  <tr key={m.id} className="hover:bg-slate-50">
                    <td className="px-3 py-2.5 text-slate-400 tabular-nums">{idx + 1}</td>
                    <td className="px-3 py-2.5">
                      <div className="font-semibold text-navy-900">{m.fullName}</div>
                      <div className="text-[10px] font-mono text-slate-400">{m.id} • {m.position}</div>
                    </td>
                    <td className="px-3 py-2.5">
                      <div className="flex items-center gap-2">
                        <input
                          type="email"
                          value={val}
                          onChange={(e) =>
                            setEmailInputs((prev) => ({ ...prev, [m.id]: e.target.value }))
                          }
                          placeholder="teacher@enu.kz"
                          className="rounded-lg border border-slate-300 px-2.5 py-1.5 text-xs w-52"
                        />
                        <button
                          type="button"
                          disabled={savingId === m.id}
                          onClick={() => void handleSaveInvite(m)}
                          className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg bg-navy-900 text-white text-[11px] font-semibold hover:bg-navy-800 disabled:opacity-50"
                        >
                          <MailPlus className="w-3 h-3 text-gold-400" />
                          Привязать
                        </button>
                      </div>
                    </td>
                    <td className="px-3 py-2.5">
                      <div className="flex flex-wrap items-center gap-2">
                        {ack?.status === 'CONFIRMED' ? (
                          <span className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full bg-emerald-100 text-emerald-800 font-semibold">
                            <CheckCircle2 className="w-3.5 h-3.5" />
                            Ознакомлен и согласен
                          </span>
                        ) : ack?.status === 'CHANGE_REQUESTED' ? (
                          <>
                            <span className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full bg-amber-100 text-amber-800 font-semibold">
                              <MessageSquareWarning className="w-3.5 h-3.5" />
                              Запрос на правку
                            </span>
                            <button
                              type="button"
                              disabled={resolvingId === m.id}
                              onClick={() => void handleResolveAck(m, ack)}
                              className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-emerald-600 text-white text-[11px] font-semibold hover:bg-emerald-700 disabled:opacity-50"
                            >
                              <CheckCheck className="w-3.5 h-3.5" />
                              {resolvingId === m.id ? 'Сохранение...' : 'Отметить решённым'}
                            </button>
                          </>
                        ) : ack?.status === 'RESOLVED' ? (
                          <span className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full bg-sky-100 text-sky-800 font-semibold">
                            <CheckCheck className="w-3.5 h-3.5" />
                            Решено методистом
                          </span>
                        ) : (
                          <span className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full bg-slate-100 text-slate-600">
                            <Clock className="w-3.5 h-3.5" />
                            Ожидает
                          </span>
                        )}
                      </div>
                    </td>
                    <td className="px-3 py-2.5 text-slate-700 max-w-xs">
                      {ack?.comment || <span className="text-slate-300">—</span>}
                    </td>
                  </tr>
                );
              })
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
};
