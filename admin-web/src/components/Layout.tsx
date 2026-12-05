import React from 'react';
import {
  BarChart3,
  BookOpen,
  Building2,
  CalendarClock,
  Eye,
  GraduationCap,
  LogOut,
  UserCheck,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import type { StaffMember } from '../types/domain';

export type AdminTab = 'dashboard' | 'workload' | 'schedule' | 'rooms' | 'accounts';

interface LayoutProps {
  activeTab: AdminTab;
  onSelectTab: (tab: AdminTab) => void;
  staff: StaffMember[];
  previewTeacherId: string | null;
  onChangePreviewTeacher: (teacherId: string | null) => void;
  children: React.ReactNode;
}

const NAV_ITEMS: Array<{ id: AdminTab; label: string; icon: React.ComponentType<{ className?: string }> }> = [
  { id: 'dashboard', label: 'Дашборд и Импорт', icon: BarChart3 },
  { id: 'workload', label: 'Нагрузка ППС', icon: BookOpen },
  { id: 'schedule', label: 'Расписание и OR-Tools', icon: CalendarClock },
  { id: 'rooms', label: 'Аудитории кампуса', icon: Building2 },
  { id: 'accounts', label: 'Аккаунты ППС и Экспорт', icon: UserCheck },
];

export const Layout: React.FC<LayoutProps> = ({
  activeTab,
  onSelectTab,
  staff,
  previewTeacherId,
  onChangePreviewTeacher,
  children,
}) => {
  const { profile, signOut } = useAuth();

  return (
    <div className="min-h-screen flex bg-[#F5F7FB]">
      <aside className="w-68 shrink-0 bg-navy-900 text-white flex flex-col border-r border-gold-500/20">
        <div className="px-5 py-5 border-b border-navy-800 flex items-center gap-3">
          <div className="w-10 h-10 rounded-xl bg-gradient-to-br from-gold-300 to-gold-600 flex items-center justify-center shrink-0">
            <GraduationCap className="w-6 h-6 text-navy-950" />
          </div>
          <div>
            <div className="font-bold text-base leading-tight">SmartCampus</div>
            <div className="text-[11px] text-gold-300">Кафедра ТИИ • Методист</div>
          </div>
        </div>

        <nav className="flex-1 px-3 py-4 space-y-1">
          {NAV_ITEMS.map(({ id, label, icon: Icon }) => {
            const active = activeTab === id && !previewTeacherId;
            return (
              <button
                key={id}
                type="button"
                onClick={() => {
                  onChangePreviewTeacher(null);
                  onSelectTab(id);
                }}
                className={`w-full flex items-center gap-3 px-3.5 py-2.5 rounded-xl text-sm font-medium transition ${
                  active
                    ? 'bg-gradient-to-r from-gold-400 to-gold-500 text-navy-950 font-semibold shadow-sm'
                    : 'text-slate-300 hover:bg-navy-800 hover:text-white'
                }`}
              >
                <Icon className="w-4 h-4 shrink-0" />
                <span className="truncate">{label}</span>
              </button>
            );
          })}
        </nav>

        <div className="px-4 py-3 border-t border-navy-800 bg-navy-925/60">
          <label className="flex items-center gap-1.5 text-[11px] font-semibold uppercase tracking-wider text-gold-300 mb-1.5">
            <Eye className="w-3.5 h-3.5" />
            Глазами ППС (предпросмотр)
          </label>
          <select
            value={previewTeacherId ?? ''}
            onChange={(e) => onChangePreviewTeacher(e.target.value || null)}
            className="w-full bg-navy-850 border border-navy-700 rounded-lg px-2.5 py-1.5 text-xs text-white focus:outline-none focus:ring-1 focus:ring-gold-400"
          >
            <option value="">— Режим Администратора —</option>
            {staff.map((s) => (
              <option key={s.id} value={s.id}>
                {s.fullName}
              </option>
            ))}
          </select>
        </div>

        <div className="px-4 py-3.5 border-t border-navy-800 flex items-center justify-between gap-2">
          <div className="min-w-0">
            <div className="text-xs font-semibold truncate">{profile?.name || 'Администратор'}</div>
            <div className="text-[11px] text-slate-400 truncate">{profile?.email}</div>
          </div>
          <button
            type="button"
            onClick={() => void signOut()}
            title="Выйти"
            className="p-2 rounded-lg text-slate-300 hover:bg-navy-800 hover:text-gold-300 transition"
          >
            <LogOut className="w-4 h-4" />
          </button>
        </div>
      </aside>

      <main className="flex-1 min-w-0 p-6 lg:p-8 overflow-y-auto">{children}</main>
    </div>
  );
};
