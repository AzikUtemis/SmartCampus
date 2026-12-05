import React, { useState } from 'react';
import { GraduationCap, Lock, Mail, AlertTriangle } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { isFirebaseConfigured } from '../lib/firebase';

export const LoginPage: React.FC = () => {
  const { signIn, authError } = useAuth();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [localError, setLocalError] = useState<string | null>(null);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setLocalError(null);
    setSubmitting(true);
    try {
      await signIn(email, password);
    } catch (err) {
      setLocalError(err instanceof Error ? err.message : 'Ошибка входа');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="min-h-screen flex items-center justify-center bg-gradient-to-br from-navy-950 via-navy-900 to-navy-800 px-4">
      <div className="w-full max-w-md bg-white/95 backdrop-blur-md rounded-2xl shadow-2xl border border-gold-500/30 overflow-hidden">
        <div className="bg-navy-900 px-8 py-6 border-b border-gold-500/30 text-center">
          <div className="mx-auto w-14 h-14 rounded-2xl bg-gradient-to-br from-gold-300 via-gold-400 to-gold-600 flex items-center justify-center shadow-lg mb-3">
            <GraduationCap className="w-8 h-8 text-navy-950" />
          </div>
          <h1 className="text-2xl font-bold text-white tracking-tight">SmartCampus</h1>
          <p className="text-xs text-gold-200 mt-1">
            Портал педнагрузки и расписания • Кафедра ТИИ ЕНУ
          </p>
        </div>

        <div className="p-8">
          {!isFirebaseConfigured && (
            <div className="mb-5 p-3.5 rounded-xl bg-amber-50 border border-amber-300 text-amber-900 text-xs flex gap-2.5">
              <AlertTriangle className="w-4 h-4 shrink-0 text-amber-600 mt-0.5" />
              <div>
                <p className="font-semibold">Firebase не сконфигурирован</p>
                <p className="mt-1">
                  Скопируйте <code className="font-mono bg-amber-100 px-1 rounded">.env.example</code> в{' '}
                  <code className="font-mono bg-amber-100 px-1 rounded">.env.local</code> и укажите ключи{' '}
                  <code className="font-mono">VITE_FIREBASE_*</code>.
                </p>
              </div>
            </div>
          )}

          {(localError || authError) && (
            <div className="mb-4 p-3 rounded-xl bg-red-50 border border-red-200 text-red-700 text-sm">
              {localError || authError}
            </div>
          )}

          <form onSubmit={handleSubmit} className="space-y-4">
            <div>
              <label className="block text-xs font-semibold text-navy-800 uppercase tracking-wider mb-1.5">
                Корпоративный Email
              </label>
              <div className="relative">
                <Mail className="w-4 h-4 text-slate-400 absolute left-3.5 top-3" />
                <input
                  type="email"
                  required
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  placeholder="name@enu.kz"
                  className="w-full pl-10 pr-3.5 py-2.5 rounded-xl border border-slate-300 text-sm focus:outline-none focus:ring-2 focus:ring-gold-500 focus:border-gold-500"
                />
              </div>
            </div>

            <div>
              <label className="block text-xs font-semibold text-navy-800 uppercase tracking-wider mb-1.5">
                Пароль
              </label>
              <div className="relative">
                <Lock className="w-4 h-4 text-slate-400 absolute left-3.5 top-3" />
                <input
                  type="password"
                  required
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="••••••••"
                  className="w-full pl-10 pr-3.5 py-2.5 rounded-xl border border-slate-300 text-sm focus:outline-none focus:ring-2 focus:ring-gold-500 focus:border-gold-500"
                />
              </div>
            </div>

            <button
              type="submit"
              disabled={submitting || !isFirebaseConfigured}
              className="w-full py-2.5 rounded-xl font-semibold text-navy-950 bg-gradient-to-r from-gold-300 via-gold-400 to-gold-500 hover:brightness-105 disabled:opacity-50 transition shadow-md"
            >
              {submitting ? 'Выполняется вход...' : 'Войти в портал'}
            </button>
          </form>

          <p className="mt-5 text-[11px] text-center text-slate-500">
            Если ваш email добавлен методистом в приглашения кафедры, роль преподавателя активируется автоматически после входа.
          </p>
        </div>
      </div>
    </div>
  );
};
