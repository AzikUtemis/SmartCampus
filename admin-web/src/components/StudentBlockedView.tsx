import React from 'react';
import { LogOut, ShieldAlert } from 'lucide-react';
import { useAuth } from '../context/AuthContext';

export const StudentBlockedView: React.FC = () => {
  const { profile, signOut } = useAuth();

  return (
    <div className="min-h-screen flex items-center justify-center bg-navy-950 px-4">
      <div className="max-w-md w-full bg-white rounded-2xl shadow-2xl border border-gold-500/30 p-8 text-center">
        <div className="mx-auto w-14 h-14 rounded-2xl bg-amber-100 text-amber-700 flex items-center justify-center mb-4">
          <ShieldAlert className="w-8 h-8" />
        </div>
        <h2 className="text-xl font-bold text-navy-900">Доступ только для сотрудников и ППС</h2>
        <p className="text-sm text-slate-600 mt-2 leading-relaxed">
          Вы вошли под студенческим аккаунтом{' '}
          <span className="font-semibold text-navy-800">{profile?.email}</span>. Веб-портал SmartCampus
          предназначен для методистов кафедры и преподавателей. Для бронирования аудиторий используйте
          мобильное приложение SmartCampus.
        </p>
        <p className="text-xs text-slate-500 mt-3">
          Если вы преподаватель кафедры, обратитесь к администратору для привязки вашего email в разделе
          «Аккаунты ППС».
        </p>
        <button
          onClick={() => void signOut()}
          className="mt-6 inline-flex items-center gap-2 px-5 py-2.5 rounded-xl bg-navy-900 text-white text-sm font-medium hover:bg-navy-800 transition"
        >
          <LogOut className="w-4 h-4" />
          Выйти из аккаунта
        </button>
      </div>
    </div>
  );
};
