import React, { useEffect, useState } from 'react';
import { AuthProvider, useAuth } from './context/AuthContext';
import { Layout, type AdminTab } from './components/Layout';
import { LoginPage } from './components/LoginPage';
import { StudentBlockedView } from './components/StudentBlockedView';
import { CANONICAL_ROOMS_CATALOG } from './lib/roomsCatalog';
import { firestoreService } from './lib/firestoreService';
import { AccountsExportPage } from './pages/admin/AccountsExportPage';
import { DashboardImportPage } from './pages/admin/DashboardImportPage';
import { RoomsCatalogPage } from './pages/admin/RoomsCatalogPage';
import { ScheduleSolverPage } from './pages/admin/ScheduleSolverPage';
import { WorkloadPage } from './pages/admin/WorkloadPage';
import { TeacherPortalPage } from './pages/teacher/TeacherPortalPage';
import type {
  AssignedSlot,
  ImportResponse,
  RoomItem,
  ScheduleSession,
  StaffMember,
  TeacherInvite,
  ValidationWarning,
  WorkloadAcknowledgment,
  WorkloadItem,
} from './types/domain';

const PortalShell: React.FC = () => {
  const { user, profile, loading } = useAuth();
  const [activeTab, setActiveTab] = useState<AdminTab>('dashboard');
  const [semester, setSemester] = useState<1 | 2>(1);
  const [previewTeacherId, setPreviewTeacherId] = useState<string | null>(null);

  const [staff, setStaff] = useState<StaffMember[]>([]);
  const [workload, setWorkload] = useState<WorkloadItem[]>([]);
  const [sessions, setSessions] = useState<ScheduleSession[]>([]);
  const [warnings, setWarnings] = useState<ValidationWarning[]>([]);
  const [rooms, setRooms] = useState<RoomItem[]>(CANONICAL_ROOMS_CATALOG);
  const [schedules, setSchedules] = useState<AssignedSlot[]>([]);
  const [invites, setInvites] = useState<TeacherInvite[]>([]);
  const [acknowledgments, setAcknowledgments] = useState<WorkloadAcknowledgment[]>([]);

  useEffect(() => {
    if (!user || !profile || profile.role === 'STUDENT') return;

    let cancelled = false;

    const loadInitial = async () => {
      try {
        const [dbStaff, dbWorkload, dbSchedules, dbRooms] = await Promise.all([
          firestoreService.fetchStaff(),
          firestoreService.fetchTeachingLoads(),
          firestoreService.fetchPermanentSchedules(),
          firestoreService.fetchAllRooms(),
        ]);
        if (cancelled) return;
        if (dbStaff.length > 0) setStaff(dbStaff);
        if (dbWorkload.length > 0) setWorkload(dbWorkload);
        if (dbSchedules.length > 0) setSchedules(dbSchedules);
        if (dbRooms.length > 0) setRooms(dbRooms);

        if (profile.role === 'ADMIN') {
          const dbInvites = await firestoreService.fetchTeacherInvites();
          if (!cancelled) setInvites(dbInvites);
        }
      } catch {
        // Initial empty collections are expected before first Admin import
      }
    };

    void loadInitial();

    let unsubscribeAcks: (() => void) | undefined;
    if (profile.role === 'ADMIN') {
      unsubscribeAcks = firestoreService.subscribeAcknowledgments((acks) => {
        if (!cancelled) setAcknowledgments(acks);
      });
    } else if (profile.role === 'TEACHER' && profile.teacherId) {
      unsubscribeAcks = firestoreService.subscribeTeacherAcknowledgment(
        profile.teacherId,
        (ack) => {
          if (!cancelled) setAcknowledgments(ack ? [ack] : []);
        },
      );
    }

    return () => {
      cancelled = true;
      unsubscribeAcks?.();
    };
  }, [user, profile]);

  if (loading) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-navy-950 text-gold-300 text-sm font-semibold">
        Загрузка SmartCampus Portal...
      </div>
    );
  }

  if (!user || !profile) {
    return <LoginPage />;
  }

  if (profile.role === 'STUDENT') {
    return <StudentBlockedView />;
  }

  const handleImportSuccess = (res: ImportResponse) => {
    const supByTeacher = new Map(res.supervision.map((s) => [s.teacher, s]));
    const mergedStaff = res.staff.map((m) => ({
      ...m,
      supervision: m.supervision ?? supByTeacher.get(m.fullName) ?? null,
    }));
    setStaff(mergedStaff);
    setWorkload(res.workload);
    setSessions(res.sessions);
    setWarnings(res.warnings);
  };

  const handleSchedulesUpdated = (sem: number, nextSemSlots: AssignedSlot[]) => {
    setSchedules((prev) => [...prev.filter((s) => s.semester !== sem), ...nextSemSlots]);
  };

  const handleAckSaved = (ack: WorkloadAcknowledgment) => {
    setAcknowledgments((prev) => [...prev.filter((a) => a.teacherId !== ack.teacherId), ack]);
  };

  if (profile.role === 'TEACHER') {
    const myMember =
      staff.find((s) => s.id === profile.teacherId) ||
      staff.find((s) => s.email?.toLowerCase() === profile.email.toLowerCase()) ||
      null;
    const myAck = myMember
      ? acknowledgments.find((a) => a.teacherId === myMember.id) ?? null
      : null;

    return (
      <TeacherPortalPage
        member={myMember}
        workload={workload}
        schedules={schedules}
        acknowledgment={myAck}
        onAcknowledgmentSaved={handleAckSaved}
      />
    );
  }

  // ADMIN view (+ optional «Глазами ППС» preview)
  const previewMember = previewTeacherId
    ? staff.find((s) => s.id === previewTeacherId) ?? null
    : null;
  const previewAck = previewMember
    ? acknowledgments.find((a) => a.teacherId === previewMember.id) ?? null
    : null;

  return (
    <Layout
      activeTab={activeTab}
      onSelectTab={setActiveTab}
      staff={staff}
      previewTeacherId={previewTeacherId}
      onChangePreviewTeacher={setPreviewTeacherId}
    >
      {previewMember ? (
        <TeacherPortalPage
          member={previewMember}
          workload={workload}
          schedules={schedules}
          acknowledgment={previewAck}
          onAcknowledgmentSaved={handleAckSaved}
          isAdminPreview={true}
          onExitPreview={() => setPreviewTeacherId(null)}
        />
      ) : activeTab === 'dashboard' ? (
        <DashboardImportPage
          staff={staff}
          workload={workload}
          sessions={sessions}
          warnings={warnings}
          onImportSuccess={handleImportSuccess}
        />
      ) : activeTab === 'workload' ? (
        <WorkloadPage
          staff={staff}
          workload={workload}
          onUpdateData={(s, w) => {
            setStaff(s);
            setWorkload(w);
          }}
        />
      ) : activeTab === 'schedule' ? (
        <ScheduleSolverPage
          semester={semester}
          onChangeSemester={setSemester}
          sessions={sessions}
          rooms={rooms}
          schedules={schedules}
          onSchedulesUpdated={handleSchedulesUpdated}
        />
      ) : activeTab === 'rooms' ? (
        <RoomsCatalogPage rooms={rooms} onRoomsUpdated={setRooms} />
      ) : (
        <AccountsExportPage
          staff={staff}
          workload={workload}
          schedules={schedules}
          rooms={rooms}
          semester={semester}
          invites={invites}
          acknowledgments={acknowledgments}
          onInviteSaved={(inv) => {
            setInvites((prev) => [...prev.filter((x) => x.email !== inv.email), inv]);
            setStaff((prev) =>
              prev.map((m) => (m.id === inv.teacherId ? { ...m, email: inv.email } : m)),
            );
          }}
        />
      )}
    </Layout>
  );
};

export const App: React.FC = () => (
  <AuthProvider>
    <PortalShell />
  </AuthProvider>
);

export default App;
