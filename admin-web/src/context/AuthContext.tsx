import React, { createContext, useContext, useEffect, useState } from 'react';
import {
  onAuthStateChanged,
  signInWithEmailAndPassword,
  signOut as firebaseSignOut,
  type User,
} from 'firebase/auth';
import { doc, getDoc, setDoc, updateDoc } from 'firebase/firestore';
import { auth, db, isFirebaseConfigured } from '../lib/firebase';
import type { TeacherInvite, UserProfile, UserRole } from '../types/domain';

interface AuthContextValue {
  user: User | null;
  profile: UserProfile | null;
  loading: boolean;
  authError: string | null;
  activationNotice: string | null;
  signIn: (email: string, password: string) => Promise<void>;
  signOut: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

function translateFirebaseAuthError(err: unknown): string {
  const code = (err as { code?: string })?.code || '';
  if (code.includes('invalid-credential') || code.includes('wrong-password')) {
    return 'Неверный email или пароль.';
  }
  if (code.includes('user-not-found')) {
    return 'Пользователь с таким email не найден в Firebase Auth.';
  }
  if (code.includes('too-many-requests')) {
    return 'Слишком много попыток входа. Попробуйте позже.';
  }
  if (code.includes('network-request-failed')) {
    return 'Ошибка сети при подключении к Firebase.';
  }
  return err instanceof Error ? err.message : 'Не удалось выполнить вход.';
}

async function resolveAndActivateProfile(firebaseUser: User): Promise<{
  profile: UserProfile;
  activatedNotice: string | null;
}> {
  if (!db) {
    throw new Error('Firestore не инициализирован.');
  }
  const userRef = doc(db, 'users', firebaseUser.uid);
  const emailLower = (firebaseUser.email || '').trim().toLowerCase();
  const snap = await getDoc(userRef);

  const checkInvite = async (): Promise<TeacherInvite | null> => {
    if (!emailLower) return null;
    try {
      const invSnap = await getDoc(doc(db!, 'teacher_invites', emailLower));
      if (invSnap.exists()) {
        return invSnap.data() as TeacherInvite;
      }
    } catch {
      // No invite or insufficient read access for non-invited email
    }
    return null;
  };

  if (!snap.exists()) {
    const invite = await checkInvite();
    if (invite && invite.teacherId) {
      const created: UserProfile = {
        uid: firebaseUser.uid,
        email: emailLower,
        name: invite.fullName || firebaseUser.displayName || emailLower,
        role: 'TEACHER',
        isTeacher: true,
        teacherId: invite.teacherId,
      };
      await setDoc(userRef, created);
      return {
        profile: created,
        activatedNotice: `Профиль преподавателя активирован автоматически (${invite.fullName}).`,
      };
    }

    const studentProfile: UserProfile = {
      uid: firebaseUser.uid,
      email: emailLower,
      name: firebaseUser.displayName || emailLower,
      role: 'STUDENT',
      isTeacher: false,
    };
    await setDoc(userRef, studentProfile);
    return { profile: studentProfile, activatedNotice: null };
  }

  const data = snap.data();
  const role = ((data.role as UserRole) || 'STUDENT') as UserRole;
  const isTeacher = Boolean(data.isTeacher);

  if (role === 'STUDENT' && !isTeacher) {
    const invite = await checkInvite();
    if (invite && invite.teacherId) {
      await updateDoc(userRef, {
        role: 'TEACHER',
        isTeacher: true,
        teacherId: invite.teacherId,
        name: (data.name as string) || invite.fullName,
      });
      return {
        profile: {
          uid: firebaseUser.uid,
          email: emailLower,
          name: (data.name as string) || invite.fullName,
          role: 'TEACHER',
          isTeacher: true,
          teacherId: invite.teacherId,
        },
        activatedNotice: `Аккаунт успешно повышен с STUDENT до TEACHER по приглашению кафедры (${invite.fullName}).`,
      };
    }
  }

  return {
    profile: {
      uid: firebaseUser.uid,
      email: (data.email as string) || emailLower,
      name: (data.name as string) || firebaseUser.displayName || emailLower,
      role,
      isTeacher: isTeacher || role === 'TEACHER',
      teacherId: (data.teacherId as string) || undefined,
    },
    activatedNotice: null,
  };
}

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [user, setUser] = useState<User | null>(null);
  const [profile, setProfile] = useState<UserProfile | null>(null);
  const [loading, setLoading] = useState<boolean>(isFirebaseConfigured);
  const [authError, setAuthError] = useState<string | null>(null);
  const [activationNotice, setActivationNotice] = useState<string | null>(null);

  useEffect(() => {
    if (!auth) {
      setLoading(false);
      return;
    }
    const unsub = onAuthStateChanged(auth, async (fbUser) => {
      if (!fbUser) {
        setUser(null);
        setProfile(null);
        setActivationNotice(null);
        setLoading(false);
        return;
      }
      setLoading(true);
      setAuthError(null);
      try {
        const res = await resolveAndActivateProfile(fbUser);
        setUser(fbUser);
        setProfile(res.profile);
        setActivationNotice(res.activatedNotice);
      } catch (err) {
        setAuthError(translateFirebaseAuthError(err));
        setUser(fbUser);
        setProfile(null);
      } finally {
        setLoading(false);
      }
    });
    return () => unsub();
  }, []);

  const signIn = async (email: string, password: string) => {
    if (!auth) {
      throw new Error('Firebase Auth не настроен.');
    }
    setAuthError(null);
    try {
      await signInWithEmailAndPassword(auth, email.trim(), password);
    } catch (err) {
      const msg = translateFirebaseAuthError(err);
      setAuthError(msg);
      throw new Error(msg);
    }
  };

  const signOut = async () => {
    if (!auth) return;
    await firebaseSignOut(auth);
    setUser(null);
    setProfile(null);
    setActivationNotice(null);
  };

  return (
    <AuthContext.Provider
      value={{ user, profile, loading, authError, activationNotice, signIn, signOut }}
    >
      {children}
    </AuthContext.Provider>
  );
};

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}
