import React, { useEffect, useState } from 'react';
import {
  Activity,
  AlertTriangle,
  CheckCircle2,
  CloudUpload,
  Database,
  FileSpreadsheet,
  RefreshCw,
} from 'lucide-react';
import { firestoreService } from '../../lib/firestoreService';
import { schedulerApi, type HealthStatus } from '../../lib/schedulerApi';
import type {
  ImportResponse,
  ScheduleSession,
  StaffMember,
  ValidationWarning,
  WorkloadItem,
} from '../../types/domain';

interface DashboardImportPageProps {
  staff: StaffMember[];
  workload: WorkloadItem[];
  sessions: ScheduleSession[];
  warnings: ValidationWarning[];
  onImportSuccess: (data: ImportResponse) => void;
}

export const DashboardImportPage: React.FC<DashboardImportPageProps> = ({
  staff,
  workload,
  sessions,
  warnings,
  onImportSuccess,
}) => {
  const [health, setHealth] = useState<HealthStatus | null>(null);
  const [healthError, setHealthError] = useState<string | null>(null);
  const [checkingHealth, setCheckingHealth] = useState(true);
  const [slowWakeup, setSlowWakeup] = useState(false);
  const [busy, setBusy] = useState(false);
  const [savingDb, setSavingDb] = useState(false);
  const [statusMsg, setStatusMsg] = useState<string | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const checkHealth = async () => {
    setCheckingHealth(true);
    setSlowWakeup(false);
    setHealthError(null);
    const slowTimer = window.setTimeout(() => {
      setSlowWakeup(true);
    }, 2500);
    try {
      const h = await schedulerApi.getHealth(60_000);
      setHealth(h);
    } catch (err) {
      setHealth(null);
      if (err instanceof DOMException && err.name === 'AbortError') {
        setHealthError('Превышен таймаут пробуждения API (60 сек.)');
      } else {
        setHealthError(err instanceof Error ? err.message : 'Нет связи с scheduler-api');
      }
    } finally {
      window.clearTimeout(slowTimer);
      setSlowWakeup(false);
      setCheckingHealth(false);
    }
  };

  useEffect(() => {
    void checkHealth();
  }, []);

  const handleImportLocal = async () => {
    setBusy(true);
    setErrorMsg(null);
    setStatusMsg(null);
    try {
      const res = await schedulerApi.importLocal();
      onImportSuccess(res);
      setStatusMsg(
        `Успешно разобраны файлы кафедры: ППС — ${res.staff.length}, дисциплин — ${res.workload.length}, занятий — ${res.sessions.length}.`,
      );
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Ошибка локального импорта');
    } finally {
      setBusy(false);
    }
  };

  const handleUploadFiles = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const fileList = e.target.files;
    if (!fileList || fileList.length === 0) return;
    setBusy(true);
    setErrorMsg(null);
    setStatusMsg(null);
    try {
      const res = await schedulerApi.importUpload(Array.from(fileList));
      onImportSuccess(res);
      setStatusMsg(
        `Загружено и разобрано ${fileList.length} файл(ов): ППС — ${res.staff.length}, дисциплин — ${res.workload.length}, занятий — ${res.sessions.length}.`,
      );
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Ошибка загрузки Excel');
    } finally {
      setBusy(false);
      e.target.value = '';
    }
  };

  const handleSaveToFirestore = async () => {
    if (staff.length === 0 && workload.length === 0) return;
    setSavingDb(true);
    setErrorMsg(null);
    setStatusMsg(null);
    try {
      await firestoreService.saveStaffAndLoadsBatch(staff, workload);
      setStatusMsg(
        `Сохранено в Firestore: ${staff.length} ППС (коллекция staff) и ${workload.length} строк нагрузки (teaching_loads).`,
      );
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Ошибка сохранения в Firestore');
    } finally {
      setSavingDb(false);
    }
  };

  const overloadedCount = staff.filter((s) => s.isOverloaded).length;
  const sem1Sessions = sessions.filter((s) => s.semester === 1).length;
  const sem2Sessions = sessions.filter((s) => s.semester === 2).length;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-navy-900">Дашборд и Импорт кафедры</h1>
          <p className="text-sm text-slate-500 mt-1">
            Интеграция с OR-Tools микросервисом <code className="font-mono text-xs">{schedulerApi.baseUrl}</code> и Firestore
          </p>
        </div>

        <div className="flex items-center gap-3">
          {health ? (
            <span className="inline-flex items-center gap-2 px-3.5 py-2 rounded-xl bg-emerald-50 border border-emerald-200 text-emerald-800 text-xs font-semibold">
              <Activity className="w-4 h-4 text-emerald-600" />
              scheduler-api: OK ({health.roomsCount} ауд.)
            </span>
          ) : checkingHealth ? (
            <span className="inline-flex items-center gap-2 px-3.5 py-2 rounded-xl bg-amber-50 border border-amber-200 text-amber-800 text-xs font-semibold">
              <RefreshCw className="w-4 h-4 animate-spin text-amber-600" />
              {slowWakeup ? 'Пробуждение облачного API…' : 'Проверка scheduler-api…'}
            </span>
          ) : (
            <span className="inline-flex items-center gap-2 px-3.5 py-2 rounded-xl bg-red-50 border border-red-200 text-red-700 text-xs font-semibold">
              <AlertTriangle className="w-4 h-4" />
              {healthError || 'scheduler-api недоступен'}
            </span>
          )}
          <button
            type="button"
            disabled={checkingHealth}
            onClick={() => void checkHealth()}
            className="p-2 rounded-xl border border-slate-200 bg-white text-navy-800 hover:bg-slate-50 disabled:opacity-50"
            title="Проверить подключение"
          >
            <RefreshCw className={`w-4 h-4 ${checkingHealth ? 'animate-spin' : ''}`} />
          </button>
        </div>
      </div>

      {/* KPI Cards */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-4">
        <div className="bg-white rounded-xl border border-slate-200 p-4 shadow-2xs">
          <div className="text-xs font-semibold text-slate-500 uppercase">Штат ППС</div>
          <div className="text-2xl font-bold text-navy-900 mt-1 tabular-nums">{staff.length}</div>
          <div className="text-xs text-slate-500 mt-1">
            Перегруз (&gt;1.5 ст.): <span className="font-semibold text-red-600">{overloadedCount}</span>
          </div>
        </div>
        <div className="bg-white rounded-xl border border-slate-200 p-4 shadow-2xs">
          <div className="text-xs font-semibold text-slate-500 uppercase">Дисциплины</div>
          <div className="text-2xl font-bold text-navy-900 mt-1 tabular-nums">{workload.length}</div>
          <div className="text-xs text-slate-500 mt-1">Строк ТИИ-1 и ТИИ-2</div>
        </div>
        <div className="bg-white rounded-xl border border-slate-200 p-4 shadow-2xs">
          <div className="text-xs font-semibold text-slate-500 uppercase">Занятий (1 сем.)</div>
          <div className="text-2xl font-bold text-navy-900 mt-1 tabular-nums">{sem1Sessions}</div>
          <div className="text-xs text-slate-500 mt-1">Недельных часовых слотов</div>
        </div>
        <div className="bg-white rounded-xl border border-slate-200 p-4 shadow-2xs">
          <div className="text-xs font-semibold text-slate-500 uppercase">Занятий (2 сем.)</div>
          <div className="text-2xl font-bold text-navy-900 mt-1 tabular-nums">{sem2Sessions}</div>
          <div className="text-xs text-slate-500 mt-1">Недельных часовых слотов</div>
        </div>
        <div className="bg-white rounded-xl border border-slate-200 p-4 shadow-2xs">
          <div className="text-xs font-semibold text-slate-500 uppercase">Предупреждения</div>
          <div className="text-2xl font-bold text-amber-600 mt-1 tabular-nums">{warnings.length}</div>
          <div className="text-xs text-slate-500 mt-1">Валидация Excel</div>
        </div>
      </div>

      {/* Actions */}
      <div className="bg-white rounded-2xl border border-slate-200 p-6 shadow-xs space-y-4">
        <h2 className="text-base font-bold text-navy-900">Импорт педнагрузки и графиков кафедры</h2>
        <div className="flex flex-wrap gap-3">
          <button
            type="button"
            disabled={busy}
            onClick={() => void handleImportLocal()}
            className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-navy-900 text-white text-sm font-semibold hover:bg-navy-800 disabled:opacity-50 transition"
          >
            <FileSpreadsheet className="w-4 h-4 text-gold-400" />
            {busy ? 'Выполняется импорт...' : 'Импортировать локальные Excel кафедры'}
          </button>

          <label className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl border border-navy-200 bg-navy-50 text-navy-900 text-sm font-semibold hover:bg-navy-100 cursor-pointer transition">
            <CloudUpload className="w-4 h-4 text-navy-700" />
            Загрузить файлы (.xlsx)
            <input
              type="file"
              multiple
              accept=".xlsx"
              onChange={(e) => void handleUploadFiles(e)}
              className="hidden"
            />
          </label>

          <button
            type="button"
            disabled={savingDb || (staff.length === 0 && workload.length === 0)}
            onClick={() => void handleSaveToFirestore()}
            className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-gradient-to-r from-gold-300 via-gold-400 to-gold-500 text-navy-950 text-sm font-bold hover:brightness-105 disabled:opacity-50 transition"
          >
            <Database className="w-4 h-4" />
            {savingDb ? 'Запись в Firestore...' : 'Сохранить ППС и нагрузку в Firestore'}
          </button>
        </div>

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
      </div>

      {/* Validation Warnings */}
      {warnings.length > 0 && (
        <div className="bg-white rounded-2xl border border-slate-200 p-6 shadow-xs">
          <div className="flex items-center justify-between mb-3">
            <h3 className="text-base font-bold text-navy-900">
              Журнал предупреждений валидации ({warnings.length})
            </h3>
          </div>
          <div className="max-h-72 overflow-y-auto divide-y divide-slate-100 border border-slate-100 rounded-xl">
            {warnings.map((w, idx) => (
              <div key={`${w.code}-${idx}`} className="px-4 py-2.5 text-xs flex items-start gap-3">
                <span
                  className={`px-2 py-0.5 rounded font-mono text-[10px] shrink-0 ${
                    w.severity === 'error'
                      ? 'bg-red-100 text-red-800'
                      : w.severity === 'info'
                        ? 'bg-blue-100 text-blue-800'
                        : 'bg-amber-100 text-amber-800'
                  }`}
                >
                  {w.code}
                </span>
                <div className="flex-1 text-slate-700">{w.message}</div>
                <span className="text-[10px] text-slate-400 font-mono shrink-0">{w.rowRef || w.source}</span>
              </div>
            ))}
          </div>
        </div>
      )}
    </div>
  );
};
