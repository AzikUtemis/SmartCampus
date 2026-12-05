import React from 'react';
import { Lock, Unlock, Users, MapPin } from 'lucide-react';
import type { AssignedSlot } from '../types/domain';

const DAYS = [
  { day: 1, label: 'Понедельник' },
  { day: 2, label: 'Вторник' },
  { day: 3, label: 'Среда' },
  { day: 4, label: 'Четверг' },
  { day: 5, label: 'Пятница' },
  { day: 6, label: 'Суббота' },
];

const SLOTS = [1, 2, 3, 4, 5, 6, 7, 8].map((slotIndex) => ({
  slotIndex,
  label: `${String(7 + slotIndex).padStart(2, '0')}:00–${String(7 + slotIndex).padStart(2, '0')}:50`,
}));

const TYPE_STYLES: Record<AssignedSlot['sessionType'], { badge: string; border: string; label: string }> = {
  lecture: {
    badge: 'bg-navy-900 text-gold-300',
    border: 'border-navy-700/30 bg-navy-50/70',
    label: 'Лекция',
  },
  practice: {
    badge: 'bg-amber-600 text-white',
    border: 'border-amber-300 bg-amber-50/70',
    label: 'Практика',
  },
  lab: {
    badge: 'bg-emerald-700 text-white',
    border: 'border-emerald-300 bg-emerald-50/70',
    label: 'Лаб.',
  },
};

interface WeeklyTimetableGridProps {
  slots: AssignedSlot[];
  onToggleLock?: (slot: AssignedSlot) => void;
  hideTeacherName?: boolean;
}

export const WeeklyTimetableGrid: React.FC<WeeklyTimetableGridProps> = ({
  slots,
  onToggleLock,
  hideTeacherName = false,
}) => {
  const byCell = new Map<string, AssignedSlot[]>();
  for (const s of slots) {
    const key = `${s.dayOfWeek}-${s.slotIndex}`;
    const arr = byCell.get(key) ?? [];
    arr.push(s);
    byCell.set(key, arr);
  }

  return (
    <div className="bg-white rounded-xl border border-slate-200 shadow-sm overflow-x-auto">
      <table className="w-full min-w-[1040px] border-collapse text-xs">
        <thead>
          <tr className="bg-navy-900 text-white">
            <th className="w-28 px-3 py-3 text-left font-semibold border-r border-navy-800">Время</th>
            {DAYS.map((d) => (
              <th key={d.day} className="px-3 py-3 text-left font-semibold border-r border-navy-800 last:border-r-0">
                {d.label}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {SLOTS.map(({ slotIndex, label }) => (
            <tr key={slotIndex} className="border-t border-slate-200 align-top">
              <td className="px-3 py-3 font-semibold text-navy-800 bg-slate-50 border-r border-slate-200 tabular-nums whitespace-nowrap">
                <div className="text-[10px] text-slate-400 uppercase">Слот {slotIndex}</div>
                <div>{label}</div>
              </td>
              {DAYS.map(({ day }) => {
                const cellSlots = byCell.get(`${day}-${slotIndex}`) ?? [];
                return (
                  <td
                    key={day}
                    className="p-2 border-r border-slate-200 last:border-r-0 min-w-[155px] bg-white"
                  >
                    {cellSlots.length === 0 ? (
                      <div className="h-10 rounded-lg border border-dashed border-slate-100" />
                    ) : (
                      <div className="space-y-1.5">
                        {cellSlots.map((item) => {
                          const st = TYPE_STYLES[item.sessionType] ?? TYPE_STYLES.practice;
                          return (
                            <div
                              key={`${item.sessionId}-${item.roomId}`}
                              className={`rounded-lg border p-2 shadow-2xs transition ${st.border}`}
                            >
                              <div className="flex items-center justify-between gap-1 mb-1">
                                <span className={`px-1.5 py-0.5 rounded text-[10px] font-semibold ${st.badge}`}>
                                  {st.label}
                                  {item.subgroupIndex ? ` • п/${item.subgroupIndex}` : ''}
                                </span>
                                <span className="inline-flex items-center gap-0.5 font-bold text-navy-900 text-[11px] bg-gold-200/80 px-1.5 py-0.5 rounded">
                                  <MapPin className="w-2.5 h-2.5" />
                                  {item.roomId}
                                </span>
                              </div>
                              <div className="font-semibold text-navy-900 leading-snug line-clamp-2">
                                {item.discipline}
                              </div>
                              <div className="mt-1 text-[11px] text-slate-700 truncate">
                                {item.groupName}
                              </div>
                              <div className="mt-1 flex items-center justify-between text-[10px] text-slate-500">
                                <span className="inline-flex items-center gap-1 truncate">
                                  <Users className="w-3 h-3 shrink-0" />
                                  {item.effectiveStudents} ст.
                                  {!hideTeacherName && ` • ${item.teacher.split(' ').slice(0, 2).join(' ')}`}
                                </span>
                                {onToggleLock && (
                                  <button
                                    type="button"
                                    onClick={() => onToggleLock(item)}
                                    title={item.isLocked ? 'Разблокировать слот' : 'Закрепить слот (isLocked)'}
                                    className={`p-1 rounded hover:bg-slate-200 ${
                                      item.isLocked ? 'text-gold-700' : 'text-slate-400'
                                    }`}
                                  >
                                    {item.isLocked ? (
                                      <Lock className="w-3 h-3" />
                                    ) : (
                                      <Unlock className="w-3 h-3" />
                                    )}
                                  </button>
                                )}
                              </div>
                            </div>
                          );
                        })}
                      </div>
                    )}
                  </td>
                );
              })}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
};
