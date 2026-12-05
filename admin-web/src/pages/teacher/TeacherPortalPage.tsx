import React, { useMemo, useState } from 'react';
import {
  ArrowLeft,
  BookOpen,
  CalendarClock,
  CheckCircle2,
  Clock,
  Download,
  GraduationCap,
  LogOut,
  MessageSquareWarning,
  Users,
} from 'lucide-react';
import { WeeklyTimetableGrid } from '../../components/WeeklyTimetableGrid';
import { useAuth } from '../../context/AuthContext';
import { firestoreService } from '../../lib/firestoreService';
import { schedulerApi } from '../../lib/schedulerApi';
import type {
  AssignedSlot,
  StaffMember,
  WorkloadAcknowledgment,
  WorkloadItem,
} from '../../types/domain';

interface TeacherPortalPageProps {
  member: StaffMember | null;
  workload: WorkloadItem[];
  schedules: AssignedSlot[];
  acknowledgment: WorkloadAcknowledgment | null;
  onAcknowledgmentSaved: (ack: WorkloadAcknowledgment) => void;
  isAdminPreview?: boolean;
  onExitPreview?: () => void;
}

function buildFormulaBreakdown(w: WorkloadItem): string {
  const parts: string[] = [];
  if (w.lectures > 0) parts.push(`Лек: ${w.planLecture}×${w.streams}=${w.lectures.toFixed(2)}`);
  if (w.practices > 0) parts.push(`Прак: ${w.planPractice}×${w.groups}=${w.practices.toFixed(2)}`);
  if (w.labs > 0) parts.push(`Лаб: ${w.planLab}×${w.subgroups}=${w.labs.toFixed(2)}`);
  if (w.srop > 0) parts.push(`СРОП: 0.06×${w.lectures.toFixed(1)}=${w.srop.toFixed(3)}`);
  if (w.exam > 0) parts.push(`Экз: 0.016×${w.students}=${w.exam.toFixed(3)}`);
  if (w.coursework > 0) parts.push(`Курс: 0.008×${w.students}=${w.coursework.toFixed(3)}`);
  const otherNc = w.nonClassroomCredits - w.srop - w.exam - w.coursework;
  if (otherNc > 0.0005) parts.push(`Проч/рук: ${otherNc.toFixed(3)}`);
  return parts.length > 0 ? parts.join(' • ') : `Ауд ${w.classroomCredits.toFixed(2)} + Внеауд ${w.nonClassroomCredits.toFixed(2)}`;
}

export const TeacherPortalPage: React.FC<TeacherPortalPageProps> = ({
  member,
  workload,
  schedules,
  acknowledgment,
  onAcknowledgmentSaved,
  isAdminPreview = false,
  onExitPreview,
}) => {
  const { user, profile, activationNotice, signOut } = useAuth();
  const [tab, setTab] = useState<'schedule' | 'workload'>('schedule');
  const [semester, setSemester] = useState<1 | 2>(1);
  const [showCommentBox, setShowCommentBox] = useState(
    acknowledgment?.status === 'CHANGE_REQUESTED',
  );
  const [commentText, setCommentText] = useState(acknowledgment?.comment ?? '');
  const [savingAck, setSavingAck] = useState(false);
  const [downloading, setDownloading] = useState(false);
  const [statusMsg, setStatusMsg] = useState<string | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const teacherName = member?.fullName || profile?.name || '';

  const mySchedule = useMemo(() => {
    return schedules.filter(
      (s) => s.semester === semester && s.teacher === teacherName,
    );
  }, [schedules, semester, teacherName]);

  const myWorkload = useMemo(() => {
    if (!teacherName) return [];
    return workload
      .filter((w) => Object.keys(w.teacherAllocations || {}).includes(teacherName))
      .map((w) => ({
        item: w,
        teacherShare: w.teacherAllocations[teacherName] ?? w.totalCredits,
      }));
  }, [workload, teacherName]);

  const handleAcknowledge = async (status: 'CONFIRMED' | 'CHANGE_REQUESTED') => {
    if (!member) return;
    if (status === 'CHANGE_REQUESTED' && !commentText.trim()) {
      setShowCommentBox(true);
      setErrorMsg('Опишите, какие изменения или уточнения требуются.');
      return;
    }

    setSavingAck(true);
    setErrorMsg(null);
    setStatusMsg(null);
    try {
      const docData: WorkloadAcknowledgment = {
        teacherId: member.id,
        teacherName: member.fullName,
        status,
        comment: status === 'CONFIRMED' ? commentText.trim() : commentText.trim(),
        updatedAt: Date.now(),
        updatedByUid: user?.uid || 'admin',
        updatedByEmail: profile?.email || '',
      };
      await firestoreService.saveAcknowledgment(docData);
      onAcknowledgmentSaved(docData);
      setStatusMsg(
        status === 'CONFIRMED'
          ? 'Статус «Ознакомлен и согласен» сохранён.'
          : 'Запрос на правку отправлен методисту кафедры.',
      );
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Ошибка сохранения статуса согласования');
    } finally {
      setSavingAck(false);
    }
  };

  const handleDownloadPersonal = async () => {
    if (!member) return;
    setDownloading(true);
    setErrorMsg(null);
    try {
      await schedulerApi.downloadIndividualXlsx(
        [member],
        myWorkload.map((x) => x.item),
        `load_${member.id}.xlsx`,
      );
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Не удалось скачать Excel (проверьте scheduler-api)');
    } finally {
      setDownloading(false);
    }
  };

  if (!member) {
    return (
      <div className="min-h-screen bg-[#F5F7FB] flex items-center justify-center p-6">
        <div className="max-w-lg w-full bg-white rounded-2xl border border-slate-200 p-8 text-center shadow-sm">
          <GraduationCap className="w-10 h-10 text-gold-600 mx-auto mb-3" />
          <h2 className="text-lg font-bold text-navy-900">Карточка ППС пока не загружена</h2>
          <p className="text-sm text-slate-600 mt-2">
            Аккаунт <span className="font-semibold">{profile?.email}</span> распознан с ролью{' '}
            <code className="font-mono">{profile?.role}</code>, но данные нагрузки ещё не опубликованы методистом.
          </p>
          <button
            type="button"
            onClick={() => void signOut()}
            className="mt-5 inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-navy-900 text-white text-sm font-medium"
          >
            <LogOut className="w-4 h-4" />
            Выйти
          </button>
        </div>
      </div>
    );
  }

  return (
    <div className={isAdminPreview ? 'space-y-6' : 'min-h-screen bg-[#F5F7FB]'}>
      {!isAdminPreview && (
        <header className="bg-navy-900 text-white border-b border-gold-500/30">
          <div className="max-w-7xl mx-auto px-4 sm:px-6 py-4 flex flex-wrap items-center justify-between gap-4">
            <div className="flex items-center gap-3">
              <div className="w-10 h-10 rounded-xl bg-gradient-to-br from-gold-300 to-gold-600 flex items-center justify-center">
                <GraduationCap className="w-6 h-6 text-navy-950" />
              </div>
              <div>
                <div className="font-bold text-base">Кабинет преподавателя SmartCampus</div>
                <div className="text-xs text-gold-200">
                  {member.fullName} • {member.position}
                </div>
              </div>
            </div>
            <button
              type="button"
              onClick={() => void signOut()}
              className="inline-flex items-center gap-2 px-3.5 py-2 rounded-xl bg-navy-800 hover:bg-navy-700 text-xs font-semibold text-gold-200"
            >
              <LogOut className="w-4 h-4" />
              Выйти
            </button>
          </div>
        </header>
      )}

      <div className={isAdminPreview ? 'space-y-6' : 'max-w-7xl mx-auto px-4 sm:px-6 py-6 space-y-6'}>
        {isAdminPreview && (
          <div className="bg-navy-900 text-white rounded-xl px-5 py-3.5 flex flex-wrap items-center justify-between gap-3 border border-gold-400/50">
            <div className="text-sm">
              <span className="text-gold-300 font-semibold mr-2">Предпросмотр «Глазами ППС»:</span>
              <span className="font-bold">{member.fullName}</span> ({member.position})
            </div>
            {onExitPreview && (
              <button
                type="button"
                onClick={onExitPreview}
                className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-gold-400 text-navy-950 text-xs font-bold"
              >
                <ArrowLeft className="w-3.5 h-3.5" />
                Вернуться в панель Админа
              </button>
            )}
          </div>
        )}

        {activationNotice && (
          <div className="p-3.5 rounded-xl bg-emerald-50 border border-emerald-200 text-emerald-800 text-sm">
            {activationNotice}
          </div>
        )}

        {/* Согласование нагрузки без звонков */}
        <div className="bg-white rounded-2xl border border-slate-200 p-5 shadow-xs space-y-3">
          <div className="flex flex-wrap items-center justify-between gap-4">
            <div>
              <div className="text-xs font-semibold text-slate-500 uppercase tracking-wider">
                Согласование педнагрузки и расписания
              </div>
              <div className="mt-1 flex items-center gap-2">
                {acknowledgment?.status === 'CONFIRMED' ? (
                  <span className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-emerald-100 text-emerald-800 text-xs font-bold">
                    <CheckCircle2 className="w-4 h-4" />
                    Ознакомлен и согласен
                  </span>
                ) : acknowledgment?.status === 'CHANGE_REQUESTED' ? (
                  <span className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-amber-100 text-amber-800 text-xs font-bold">
                    <MessageSquareWarning className="w-4 h-4" />
                    Отправлен запрос на правку
                  </span>
                ) : acknowledgment?.status === 'RESOLVED' ? (
                  <span className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-sky-100 text-sky-800 text-xs font-bold">
                    <CheckCircle2 className="w-4 h-4" />
                    Запрос обработан методистом
                  </span>
                ) : (
                  <span className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-slate-100 text-slate-700 text-xs font-semibold">
                    <Clock className="w-4 h-4" />
                    Ожидает вашего подтверждения
                  </span>
                )}
              </div>
            </div>

            <div className="flex flex-wrap gap-2.5">
              <button
                type="button"
                disabled={savingAck}
                onClick={() => void handleAcknowledge('CONFIRMED')}
                className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-emerald-600 text-white text-xs font-bold hover:bg-emerald-700 disabled:opacity-50"
              >
                <CheckCircle2 className="w-4 h-4" />
                Ознакомлен и согласен
              </button>
              <button
                type="button"
                disabled={savingAck}
                onClick={() => setShowCommentBox((v) => !v)}
                className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl border border-amber-300 bg-amber-50 text-amber-900 text-xs font-bold hover:bg-amber-100"
              >
                <MessageSquareWarning className="w-4 h-4" />
                Есть вопрос / запрос на правку
              </button>
            </div>
          </div>

          {showCommentBox && (
            <div className="pt-2 flex flex-col sm:flex-row gap-2.5">
              <input
                type="text"
                value={commentText}
                onChange={(e) => setCommentText(e.target.value)}
                placeholder="Укажите комментарий для методиста (например: время лаб, замена подгруппы)..."
                className="flex-1 rounded-xl border border-slate-300 px-3.5 py-2 text-xs focus:outline-none focus:ring-2 focus:ring-gold-400"
              />
              <button
                type="button"
                disabled={savingAck}
                onClick={() => void handleAcknowledge('CHANGE_REQUESTED')}
                className="px-4 py-2 rounded-xl bg-navy-900 text-white text-xs font-semibold hover:bg-navy-800 disabled:opacity-50"
              >
                Отправить запрос
              </button>
            </div>
          )}

          {statusMsg && <div className="text-xs text-emerald-700 font-medium">{statusMsg}</div>}
          {errorMsg && <div className="text-xs text-red-600 font-medium">{errorMsg}</div>}
        </div>

        {/* Navigation Tabs */}
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex gap-2">
            <button
              type="button"
              onClick={() => setTab('schedule')}
              className={`inline-flex items-center gap-2 px-4 py-2.5 rounded-xl text-sm font-semibold transition ${
                tab === 'schedule'
                  ? 'bg-navy-900 text-white shadow-sm'
                  : 'bg-white text-navy-800 border border-slate-200 hover:bg-slate-50'
              }`}
            >
              <CalendarClock className="w-4 h-4 text-gold-400" />
              Моё расписание
            </button>
            <button
              type="button"
              onClick={() => setTab('workload')}
              className={`inline-flex items-center gap-2 px-4 py-2.5 rounded-xl text-sm font-semibold transition ${
                tab === 'workload'
                  ? 'bg-navy-900 text-white shadow-sm'
                  : 'bg-white text-navy-800 border border-slate-200 hover:bg-slate-50'
              }`}
            >
              <BookOpen className="w-4 h-4 text-gold-400" />
              Моя нагрузка с расшифровкой
            </button>
          </div>

          {tab === 'schedule' ? (
            <div className="flex rounded-xl border border-slate-200 bg-white p-1">
              <button
                type="button"
                onClick={() => setSemester(1)}
                className={`px-3 py-1.5 rounded-lg text-xs font-semibold ${
                  semester === 1 ? 'bg-navy-900 text-white' : 'text-slate-600'
                }`}
              >
                1 семестр ({schedules.filter((s) => s.semester === 1 && s.teacher === teacherName).length})
              </button>
              <button
                type="button"
                onClick={() => setSemester(2)}
                className={`px-3 py-1.5 rounded-lg text-xs font-semibold ${
                  semester === 2 ? 'bg-navy-900 text-white' : 'text-slate-600'
                }`}
              >
                2 семестр ({schedules.filter((s) => s.semester === 2 && s.teacher === teacherName).length})
              </button>
            </div>
          ) : (
            <button
              type="button"
              disabled={downloading}
              onClick={() => void handleDownloadPersonal()}
              className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-gradient-to-r from-gold-300 via-gold-400 to-gold-500 text-navy-950 text-xs font-bold hover:brightness-105 disabled:opacity-50"
            >
              <Download className="w-4 h-4" />
              {downloading ? 'Формирование...' : 'Скачать мой .xlsx'}
            </button>
          )}
        </div>

        {tab === 'schedule' ? (
          <WeeklyTimetableGrid slots={mySchedule} hideTeacherName={true} />
        ) : (
          <div className="space-y-6">
            {/* Summary cards */}
            <div className="grid grid-cols-2 lg:grid-cols-5 gap-4">
              <div className="bg-white rounded-xl border border-slate-200 p-4">
                <div className="text-[11px] font-semibold text-slate-500 uppercase">Ставка / Норма</div>
                <div className="text-xl font-bold text-navy-900 mt-1 tabular-nums">
                  {member.fte.toFixed(2)} ст. / {member.fteNorm.toFixed(2)} кр.
                </div>
              </div>
              <div className="bg-white rounded-xl border border-slate-200 p-4">
                <div className="text-[11px] font-semibold text-slate-500 uppercase">Осень (Ауд. / Внеауд.)</div>
                <div className="text-xl font-bold text-navy-900 mt-1 tabular-nums">
                  {member.autumnTotal.toFixed(2)} кр.
                </div>
                <div className="text-xs text-slate-500">
                  {member.autumnClassroom.toFixed(2)} + {member.autumnNonClassroom.toFixed(2)}
                </div>
              </div>
              <div className="bg-white rounded-xl border border-slate-200 p-4">
                <div className="text-[11px] font-semibold text-slate-500 uppercase">Весна (Ауд. / Внеауд.)</div>
                <div className="text-xl font-bold text-navy-900 mt-1 tabular-nums">
                  {member.springTotal.toFixed(2)} кр.
                </div>
                <div className="text-xs text-slate-500">
                  {member.springClassroom.toFixed(2)} + {member.springNonClassroom.toFixed(2)}
                </div>
              </div>
              <div className="bg-white rounded-xl border border-slate-200 p-4">
                <div className="text-[11px] font-semibold text-slate-500 uppercase">Итого за год</div>
                <div className="text-xl font-bold text-navy-900 mt-1 tabular-nums">
                  {member.totalCredits.toFixed(3)} кр.
                </div>
              </div>
              <div className="bg-white rounded-xl border border-slate-200 p-4">
                <div className="text-[11px] font-semibold text-slate-500 uppercase">Доп. / Переработка</div>
                <div className="text-xl font-bold text-amber-700 mt-1 tabular-nums">
                  +{member.overtimeCredits.toFixed(3)} кр.
                </div>
              </div>
            </div>

            {/* Disciplines formula table */}
            <div className="bg-white rounded-xl border border-slate-200 shadow-xs overflow-x-auto">
              <table className="w-full text-xs border-collapse">
                <thead>
                  <tr className="bg-navy-900 text-white text-left">
                    <th className="px-3 py-3">Сем.</th>
                    <th className="px-3 py-3">Дисциплина</th>
                    <th className="px-3 py-3">Группа / ОП</th>
                    <th className="px-3 py-3 text-right">Студ.</th>
                    <th className="px-3 py-3">Формула расчёта кредитов кафедры</th>
                    <th className="px-3 py-3 text-right">Ваша доля, кр.</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {myWorkload.map(({ item, teacherShare }) => (
                    <tr key={item.id} className="hover:bg-slate-50">
                      <td className="px-3 py-2.5 font-semibold tabular-nums">{item.semester}</td>
                      <td className="px-3 py-2.5 font-semibold text-navy-900">{item.discipline}</td>
                      <td className="px-3 py-2.5 text-slate-600">{item.groupName || item.specialty}</td>
                      <td className="px-3 py-2.5 text-right tabular-nums">{item.students}</td>
                      <td className="px-3 py-2.5 font-mono text-[11px] text-slate-600">
                        {buildFormulaBreakdown(item)}
                      </td>
                      <td className="px-3 py-2.5 text-right font-bold text-navy-900 tabular-nums">
                        {teacherShare.toFixed(3)}
                      </td>
                    </tr>
                  ))}
                  {myWorkload.length === 0 && (
                    <tr>
                      <td colSpan={6} className="py-8 text-center text-slate-400">
                        Нет детализированных дисциплин (используется сводная нагрузка из штата).
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </div>

            {/* Supervision / Жетекшілік */}
            {member.supervision && (
              <div className="bg-white rounded-xl border border-slate-200 p-5 shadow-xs">
                <h3 className="text-sm font-bold text-navy-900 mb-3 flex items-center gap-2">
                  <Users className="w-4 h-4 text-gold-600" />
                  Закреплённое научное руководство (Жетекшілік)
                </h3>
                <div className="grid grid-cols-2 sm:grid-cols-4 lg:grid-cols-8 gap-3 text-xs">
                  <div className="bg-slate-50 rounded-lg p-2.5">
                    <div className="text-slate-500">Бак. 3 курс</div>
                    <div className="font-bold text-navy-900 mt-0.5">{member.supervision.bachelor3}</div>
                  </div>
                  <div className="bg-slate-50 rounded-lg p-2.5">
                    <div className="text-slate-500">Бак. 4 курс</div>
                    <div className="font-bold text-navy-900 mt-0.5">{member.supervision.bachelor4}</div>
                  </div>
                  <div className="bg-slate-50 rounded-lg p-2.5">
                    <div className="text-slate-500">Маг. 1 курс</div>
                    <div className="font-bold text-navy-900 mt-0.5">{member.supervision.master1}</div>
                  </div>
                  <div className="bg-slate-50 rounded-lg p-2.5">
                    <div className="text-slate-500">Маг. 2 курс</div>
                    <div className="font-bold text-navy-900 mt-0.5">{member.supervision.master2}</div>
                  </div>
                  <div className="bg-slate-50 rounded-lg p-2.5">
                    <div className="text-slate-500">PhD 1 курс</div>
                    <div className="font-bold text-navy-900 mt-0.5">{member.supervision.phd1}</div>
                  </div>
                  <div className="bg-slate-50 rounded-lg p-2.5">
                    <div className="text-slate-500">PhD 2 курс</div>
                    <div className="font-bold text-navy-900 mt-0.5">{member.supervision.phd2}</div>
                  </div>
                  <div className="bg-slate-50 rounded-lg p-2.5">
                    <div className="text-slate-500">PhD 3 курс</div>
                    <div className="font-bold text-navy-900 mt-0.5">{member.supervision.phd3}</div>
                  </div>
                  <div className="bg-gold-100 rounded-lg p-2.5">
                    <div className="text-gold-800 font-semibold">Всего обуч.</div>
                    <div className="font-bold text-navy-950 mt-0.5">{member.supervision.totalStudents}</div>
                  </div>
                </div>
              </div>
            )}
          </div>
        )}
      </div>
    </div>
  );
};
