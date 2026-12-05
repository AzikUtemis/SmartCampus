import React, { useMemo, useState } from 'react';
import { AlertTriangle, Calculator, Database, Search } from 'lucide-react';
import { firestoreService } from '../../lib/firestoreService';
import { schedulerApi } from '../../lib/schedulerApi';
import type { StaffMember, WorkloadItem } from '../../types/domain';

interface WorkloadPageProps {
  staff: StaffMember[];
  workload: WorkloadItem[];
  onUpdateData: (staff: StaffMember[], workload: WorkloadItem[]) => void;
}

export const WorkloadPage: React.FC<WorkloadPageProps> = ({
  staff,
  workload,
  onUpdateData,
}) => {
  const [viewMode, setViewMode] = useState<'staff' | 'disciplines'>('staff');
  const [search, setSearch] = useState('');
  const [onlyOverloaded, setOnlyOverloaded] = useState(false);
  const [semFilter, setSemFilter] = useState<'all' | 1 | 2>('all');
  const [busyRecalc, setBusyRecalc] = useState(false);
  const [savingDb, setSavingDb] = useState(false);
  const [message, setMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const filteredStaff = useMemo(() => {
    const q = search.trim().toLowerCase();
    return staff.filter((s) => {
      if (onlyOverloaded && !s.isOverloaded) return false;
      if (!q) return true;
      return (
        s.fullName.toLowerCase().includes(q) ||
        s.position.toLowerCase().includes(q)
      );
    });
  }, [staff, search, onlyOverloaded]);

  const filteredWorkload = useMemo(() => {
    const q = search.trim().toLowerCase();
    return workload.filter((w) => {
      if (semFilter !== 'all' && w.semester !== semFilter) return false;
      if (!q) return true;
      return (
        w.discipline.toLowerCase().includes(q) ||
        w.groupName.toLowerCase().includes(q) ||
        Object.keys(w.teacherAllocations || {}).some((t) => t.toLowerCase().includes(q))
      );
    });
  }, [workload, semFilter, search]);

  const handleReassignTeacher = (loadId: string, newTeacher: string) => {
    if (!newTeacher) return;
    const updated = workload.map((w) => {
      if (w.id !== loadId) return w;
      const total = w.totalCredits || w.classroomCredits + w.nonClassroomCredits;
      return {
        ...w,
        teacherAllocations: { [newTeacher]: Number(total.toFixed(4)) },
      };
    });
    onUpdateData(staff, updated);
    setMessage('Назначение изменено локально. Нажмите «Пересчитать кредиты (API)» и сохраните в Firestore.');
  };

  const handleRecalculateCredits = async () => {
    setBusyRecalc(true);
    setError(null);
    setMessage(null);
    try {
      const itemsToCalc = workload.flatMap((w) => {
        const entries: Array<[string, number]> = Object.entries(w.teacherAllocations || {});
        const sumAlloc = entries.reduce((acc, [, v]) => acc + v, 0);
        const fallbackTuple: [string, number] = [
          staff[0]?.fullName || 'Вакансия',
          w.totalCredits || 1,
        ];
        const targetEntries: Array<[string, number]> =
          entries.length > 0 ? entries : [fallbackTuple];

        return targetEntries.map(([teacherName, allocCr], idx) => {
          const share = sumAlloc > 0 ? allocCr / sumAlloc : 1;
          return {
            id: `${w.id}__${idx}`,
            semester: w.semester,
            teacher: teacherName,
            discipline: w.discipline,
            students: Math.round(w.students * share),
            streams: Number((w.streams * share).toFixed(4)),
            groups: Number((w.groups * share).toFixed(4)),
            subgroups: Number((w.subgroups * share).toFixed(4)),
            planLecture: w.planLecture,
            planPractice: w.planPractice,
            planLab: w.planLab,
            hasSrop: w.srop > 0,
            hasExam: w.exam > 0,
            hasCoursework: w.coursework > 0,
            diplomaStudents: w.diploma > 0 ? Number(((w.diploma / 0.4) * share).toFixed(2)) : 0,
            mgrwStudents: w.mgrw > 0 ? Number(((w.mgrw / 0.75) * share).toFixed(2)) : 0,
            dgrwStudents: w.dgrw > 0 ? Number(((w.dgrw / 1.5) * share).toFixed(2)) : 0,
            dgrwForeignStudents: 0,
            prodPracticeStudents: w.prodPractice > 0 ? Number(((w.prodPractice / 0.156) * share).toFixed(2)) : 0,
            pedPracticeStudents: w.pedPractice > 0 ? Number(((w.pedPractice / 0.03) * share).toFixed(2)) : 0,
            pedPracticeCredits: 1,
            normControlStudents: w.normControl > 0 ? Number(((w.normControl / 0.005) * share).toFixed(2)) : 0,
            gacStudents: w.gac > 0 ? Number(((w.gac / 0.08) * share).toFixed(2)) : 0,
            gacCoeff: 0.08,
          };
        });
      });

      const res = await schedulerApi.recalculateCredits({
        staff: staff.map((s) => ({
          fullName: s.fullName,
          position: s.position,
          fte: s.fte,
          category: s.category,
        })),
        items: itemsToCalc,
      });

      const byName = new Map(res.staffBalance.map((b) => [b.fullName, b]));
      const mergedStaff = staff.map((orig) => {
        const calc = byName.get(orig.fullName);
        if (!calc) return orig;
        return {
          ...orig,
          autumnClassroom: calc.autumnClassroom,
          autumnNonClassroom: calc.autumnNonClassroom,
          autumnTotal: calc.autumnTotal,
          springClassroom: calc.springClassroom,
          springNonClassroom: calc.springNonClassroom,
          springTotal: calc.springTotal,
          totalCredits: calc.totalCredits,
          effectiveFte: calc.effectiveFte,
          overtimeCredits: calc.overtimeCredits,
          isOverloaded: calc.isOverloaded,
        };
      });

      onUpdateData(mergedStaff, workload);
      setMessage(
        `Кредиты пересчитаны через /credits/recalculate. Общий объём кафедры: ${res.departmentTotalCredits.toFixed(2)} кр.`,
      );
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Ошибка пересчёта кредитов');
    } finally {
      setBusyRecalc(false);
    }
  };

  const handleSaveDb = async () => {
    setSavingDb(true);
    setError(null);
    try {
      await firestoreService.saveStaffAndLoadsBatch(staff, workload);
      setMessage('Изменения ставок ППС и дисциплин сохранены в Firestore.');
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Ошибка записи в Firestore');
    } finally {
      setSavingDb(false);
    }
  };

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-navy-900">Нагрузка ППС и дисциплины</h1>
          <p className="text-sm text-slate-500 mt-1">
            Баланс ставок ({staff.length} ППС) и распределение дисциплин ({workload.length} строк)
          </p>
        </div>
        <div className="flex flex-wrap gap-2.5">
          <button
            type="button"
            disabled={busyRecalc || workload.length === 0}
            onClick={() => void handleRecalculateCredits()}
            className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-navy-900 text-white text-sm font-semibold hover:bg-navy-800 disabled:opacity-50"
          >
            <Calculator className="w-4 h-4 text-gold-400" />
            {busyRecalc ? 'Пересчёт...' : 'Пересчитать кредиты (API)'}
          </button>
          <button
            type="button"
            disabled={savingDb || staff.length === 0}
            onClick={() => void handleSaveDb()}
            className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-gold-400 text-navy-950 text-sm font-bold hover:brightness-105 disabled:opacity-50"
          >
            <Database className="w-4 h-4" />
            {savingDb ? 'Сохранение...' : 'Сохранить в Firestore'}
          </button>
        </div>
      </div>

      {message && (
        <div className="p-3 rounded-xl bg-emerald-50 border border-emerald-200 text-emerald-800 text-sm">
          {message}
        </div>
      )}
      {error && (
        <div className="p-3 rounded-xl bg-red-50 border border-red-200 text-red-700 text-sm">
          {error}
        </div>
      )}

      {/* Tabs + Filters */}
      <div className="flex flex-wrap items-center justify-between gap-3 bg-white p-3 rounded-xl border border-slate-200">
        <div className="flex gap-1.5">
          <button
            type="button"
            onClick={() => setViewMode('staff')}
            className={`px-3.5 py-2 rounded-lg text-xs font-semibold transition ${
              viewMode === 'staff' ? 'bg-navy-900 text-white' : 'text-slate-600 hover:bg-slate-100'
            }`}
          >
            Таблица ППС ({staff.length})
          </button>
          <button
            type="button"
            onClick={() => setViewMode('disciplines')}
            className={`px-3.5 py-2 rounded-lg text-xs font-semibold transition ${
              viewMode === 'disciplines' ? 'bg-navy-900 text-white' : 'text-slate-600 hover:bg-slate-100'
            }`}
          >
            Дисциплины ({workload.length})
          </button>
        </div>

        <div className="flex flex-wrap items-center gap-3">
          {viewMode === 'staff' ? (
            <label className="inline-flex items-center gap-2 text-xs font-medium text-slate-700 cursor-pointer">
              <input
                type="checkbox"
                checked={onlyOverloaded}
                onChange={(e) => setOnlyOverloaded(e.target.checked)}
                className="rounded border-slate-300 text-navy-900 focus:ring-gold-500"
              />
              Только перегруз (&gt; 1.5 ставки)
            </label>
          ) : (
            <select
              value={semFilter}
              onChange={(e) => setSemFilter(e.target.value === 'all' ? 'all' : (Number(e.target.value) as 1 | 2))}
              className="rounded-lg border border-slate-300 px-2.5 py-1.5 text-xs"
            >
              <option value="all">Все семестры</option>
              <option value={1}>1 семестр (Осень)</option>
              <option value={2}>2 семестр (Весна)</option>
            </select>
          )}

          <div className="relative">
            <Search className="w-3.5 h-3.5 text-slate-400 absolute left-3 top-2.5" />
            <input
              type="text"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Поиск ФИО / дисциплины..."
              className="pl-8 pr-3 py-1.5 rounded-lg border border-slate-300 text-xs w-56 focus:outline-none focus:ring-2 focus:ring-gold-400"
            />
          </div>
        </div>
      </div>

      {viewMode === 'staff' ? (
        <div className="bg-white rounded-xl border border-slate-200 shadow-xs overflow-x-auto">
          <table className="w-full text-xs border-collapse">
            <thead>
              <tr className="bg-navy-900 text-white text-left">
                <th className="px-3 py-3">№</th>
                <th className="px-3 py-3">ФИО преподавателя</th>
                <th className="px-3 py-3">Должность</th>
                <th className="px-3 py-3 text-right">Ставка</th>
                <th className="px-3 py-3 text-right">Норма</th>
                <th className="px-3 py-3 text-right">Осень ауд/внеауд</th>
                <th className="px-3 py-3 text-right">Весна ауд/внеауд</th>
                <th className="px-3 py-3 text-right">Всего кр.</th>
                <th className="px-3 py-3 text-right">Факт ст.</th>
                <th className="px-3 py-3 text-center">Статус</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {filteredStaff.map((s, idx) => (
                <tr
                  key={s.id}
                  className={s.isOverloaded ? 'bg-red-50/70 hover:bg-red-100/70' : 'hover:bg-slate-50'}
                >
                  <td className="px-3 py-2.5 text-slate-400 tabular-nums">{idx + 1}</td>
                  <td className="px-3 py-2.5 font-semibold text-navy-900">{s.fullName}</td>
                  <td className="px-3 py-2.5 text-slate-600">{s.position}</td>
                  <td className="px-3 py-2.5 text-right tabular-nums">{s.fte.toFixed(2)}</td>
                  <td className="px-3 py-2.5 text-right tabular-nums">{s.fteNorm.toFixed(2)}</td>
                  <td className="px-3 py-2.5 text-right tabular-nums">
                    {s.autumnClassroom.toFixed(2)} / {s.autumnNonClassroom.toFixed(2)}
                  </td>
                  <td className="px-3 py-2.5 text-right tabular-nums">
                    {s.springClassroom.toFixed(2)} / {s.springNonClassroom.toFixed(2)}
                  </td>
                  <td className="px-3 py-2.5 text-right font-bold text-navy-900 tabular-nums">
                    {s.totalCredits.toFixed(2)}
                  </td>
                  <td className="px-3 py-2.5 text-right tabular-nums font-semibold">
                    {s.effectiveFte.toFixed(2)}
                  </td>
                  <td className="px-3 py-2.5 text-center">
                    {s.isOverloaded ? (
                      <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full bg-red-100 text-red-700 font-semibold text-[11px]">
                        <AlertTriangle className="w-3 h-3" />
                        &gt; 1.5
                      </span>
                    ) : (
                      <span className="inline-flex px-2 py-0.5 rounded-full bg-emerald-100 text-emerald-700 font-medium text-[11px]">
                        Норма
                      </span>
                    )}
                  </td>
                </tr>
              ))}
              {filteredStaff.length === 0 && (
                <tr>
                  <td colSpan={10} className="py-10 text-center text-slate-400">
                    Нет данных ППС. Импортируйте файлы кафедры на вкладке «Дашборд и Импорт».
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      ) : (
        <div className="bg-white rounded-xl border border-slate-200 shadow-xs overflow-x-auto">
          <table className="w-full text-xs border-collapse">
            <thead>
              <tr className="bg-navy-900 text-white text-left">
                <th className="px-3 py-3">Сем.</th>
                <th className="px-3 py-3">Уровень</th>
                <th className="px-3 py-3">Дисциплина / вид работы</th>
                <th className="px-3 py-3">Группа / ОП</th>
                <th className="px-3 py-3 text-right">Студ.</th>
                <th className="px-3 py-3 text-right">Ауд.</th>
                <th className="px-3 py-3 text-right">Внеауд.</th>
                <th className="px-3 py-3 text-right">Всего кр.</th>
                <th className="px-3 py-3">Преподаватель (назначение)</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {filteredWorkload.map((w) => {
                const teachers = Object.entries(w.teacherAllocations || {});
                const primaryTeacher = teachers[0]?.[0] ?? '';
                return (
                  <tr key={w.id} className="hover:bg-slate-50">
                    <td className="px-3 py-2.5 tabular-nums font-semibold">{w.semester}</td>
                    <td className="px-3 py-2.5 uppercase text-[10px] text-slate-500">{w.level}</td>
                    <td className="px-3 py-2.5 font-medium text-navy-900 max-w-xs">{w.discipline}</td>
                    <td className="px-3 py-2.5 text-slate-600 max-w-[160px] truncate">{w.groupName || w.specialty}</td>
                    <td className="px-3 py-2.5 text-right tabular-nums">{w.students}</td>
                    <td className="px-3 py-2.5 text-right tabular-nums">{w.classroomCredits.toFixed(2)}</td>
                    <td className="px-3 py-2.5 text-right tabular-nums">{w.nonClassroomCredits.toFixed(2)}</td>
                    <td className="px-3 py-2.5 text-right font-bold text-navy-900 tabular-nums">
                      {w.totalCredits.toFixed(2)}
                    </td>
                    <td className="px-3 py-2.5">
                      <select
                        value={primaryTeacher}
                        onChange={(e) => handleReassignTeacher(w.id, e.target.value)}
                        className="border border-slate-300 rounded-lg px-2 py-1 text-xs max-w-[220px] bg-white"
                      >
                        {!primaryTeacher && <option value="">— Не назначен —</option>}
                        {primaryTeacher && !staff.some((s) => s.fullName === primaryTeacher) && (
                          <option value={primaryTeacher}>{primaryTeacher}</option>
                        )}
                        {staff.map((s) => (
                          <option key={s.id} value={s.fullName}>
                            {s.fullName}
                          </option>
                        ))}
                      </select>
                    </td>
                  </tr>
                );
              })}
              {filteredWorkload.length === 0 && (
                <tr>
                  <td colSpan={9} className="py-10 text-center text-slate-400">
                    Нет строк нагрузки.
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
};
