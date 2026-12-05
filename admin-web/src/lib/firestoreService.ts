import {
  collection,
  doc,
  getDocs,
  onSnapshot,
  query,
  setDoc,
  where,
  writeBatch,
  type DocumentData,
} from 'firebase/firestore';
import { db } from './firebase';
import type {
  AssignedSlot,
  RoomItem,
  StaffMember,
  TeacherInvite,
  WorkloadAcknowledgment,
  WorkloadItem,
} from '../types/domain';

function requireDb() {
  if (!db) {
    throw new Error('Firebase Firestore не настроен (.env.local)');
  }
  return db;
}

async function commitInChunks(
  ops: Array<{ type: 'set' | 'delete'; ref: ReturnType<typeof doc>; data?: DocumentData }>,
): Promise<void> {
  const firestore = requireDb();
  const CHUNK_SIZE = 400;
  for (let i = 0; i < ops.length; i += CHUNK_SIZE) {
    const batch = writeBatch(firestore);
    const slice = ops.slice(i, i + CHUNK_SIZE);
    for (const op of slice) {
      if (op.type === 'set' && op.data) {
        batch.set(op.ref, op.data);
      } else if (op.type === 'delete') {
        batch.delete(op.ref);
      }
    }
    await batch.commit();
  }
}

function stripUndefined<T extends Record<string, unknown>>(obj: T): Record<string, unknown> {
  const out: Record<string, unknown> = {};
  for (const [k, v] of Object.entries(obj)) {
    if (v !== undefined) {
      out[k] = v;
    }
  }
  return out;
}

export const firestoreService = {
  async fetchAllRooms(): Promise<RoomItem[]> {
    const firestore = requireDb();
    const snap = await getDocs(collection(firestore, 'rooms'));
    return snap.docs
      .map((d) => {
        const data = d.data();
        return {
          id: (data.id as string) || (data.roomId as string) || d.id,
          building: (data.building as string) || 'FIT',
          floor: Number(data.floor ?? 1),
          number: Number(data.number ?? 101),
          capacity: Number(data.capacity ?? 30),
          pcsCount: Number(data.pcsCount ?? 0),
          hasProjector: Boolean(data.hasProjector ?? true),
          type: (data.type as string) || 'LECTURE',
          isActive: data.isActive !== false,
        };
      })
      .sort((a, b) => a.building.localeCompare(b.building) || a.number - b.number);
  },

  async saveRoomsCatalogBatch(rooms: RoomItem[]): Promise<void> {
    const firestore = requireDb();
    const ops = rooms.map((r) => ({
      type: 'set' as const,
      ref: doc(firestore, 'rooms', r.id),
      data: {
        ...r,
        roomId: r.id,
        updatedAt: Date.now(),
      },
    }));
    await commitInChunks(ops);
  },

  async upsertRoom(room: RoomItem): Promise<void> {
    const firestore = requireDb();
    await setDoc(doc(firestore, 'rooms', room.id), {
      ...room,
      roomId: room.id,
      updatedAt: Date.now(),
    });
  },

  async fetchStaff(): Promise<StaffMember[]> {
    const firestore = requireDb();
    const snap = await getDocs(collection(firestore, 'staff'));
    return snap.docs.map((d) => d.data() as StaffMember);
  },

  async saveStaffAndLoadsBatch(staff: StaffMember[], workload: WorkloadItem[]): Promise<void> {
    const firestore = requireDb();
    const ops: Array<{ type: 'set' | 'delete'; ref: ReturnType<typeof doc>; data?: DocumentData }> =
      [];

    for (const s of staff) {
      ops.push({
        type: 'set',
        ref: doc(firestore, 'staff', s.id),
        data: stripUndefined({ ...s, updatedAt: Date.now() }),
      });
    }
    for (const w of workload) {
      ops.push({
        type: 'set',
        ref: doc(firestore, 'teaching_loads', w.id),
        data: stripUndefined({ ...w, updatedAt: Date.now() }),
      });
    }
    await commitInChunks(ops);
  },

  async saveSingleWorkload(item: WorkloadItem): Promise<void> {
    const firestore = requireDb();
    await setDoc(doc(firestore, 'teaching_loads', item.id), stripUndefined({ ...item, updatedAt: Date.now() }));
  },

  async fetchTeachingLoads(): Promise<WorkloadItem[]> {
    const firestore = requireDb();
    const snap = await getDocs(collection(firestore, 'teaching_loads'));
    return snap.docs.map((d) => d.data() as WorkloadItem);
  },

  async fetchPermanentSchedules(): Promise<AssignedSlot[]> {
    const firestore = requireDb();
    const snap = await getDocs(collection(firestore, 'permanent_schedules'));
    return snap.docs.map((d) => d.data() as AssignedSlot);
  },

  async publishSemesterSchedule(semester: number, slots: AssignedSlot[]): Promise<void> {
    const firestore = requireDb();
    const existingSnap = await getDocs(
      query(collection(firestore, 'permanent_schedules'), where('semester', '==', semester)),
    );
    const ops: Array<{ type: 'set' | 'delete'; ref: ReturnType<typeof doc>; data?: DocumentData }> =
      [];

    existingSnap.docs.forEach((d) => {
      ops.push({ type: 'delete', ref: d.ref });
    });

    for (const s of slots) {
      const safeId = `${semester}_${s.sessionId}`.replace(/[\\/#?]/g, '_');
      ops.push({
        type: 'set',
        ref: doc(firestore, 'permanent_schedules', safeId),
        data: stripUndefined({ ...s, publishedAt: Date.now() }),
      });
    }
    await commitInChunks(ops);
  },

  async fetchTeacherInvites(): Promise<TeacherInvite[]> {
    const firestore = requireDb();
    const snap = await getDocs(collection(firestore, 'teacher_invites'));
    return snap.docs.map((d) => d.data() as TeacherInvite);
  },

  async assignTeacherInvite(params: {
    teacherId: string;
    fullName: string;
    email: string;
    invitedBy: string;
  }): Promise<TeacherInvite> {
    const firestore = requireDb();
    const normalizedEmail = params.email.trim().toLowerCase();
    const invite: TeacherInvite = {
      email: normalizedEmail,
      teacherId: params.teacherId,
      fullName: params.fullName,
      updatedAt: Date.now(),
      invitedBy: params.invitedBy,
    };
    await setDoc(doc(firestore, 'teacher_invites', normalizedEmail), invite);
    await setDoc(
      doc(firestore, 'staff', params.teacherId),
      { email: normalizedEmail, updatedAt: Date.now() },
      { merge: true },
    );
    return invite;
  },

  async fetchAllAcknowledgments(): Promise<WorkloadAcknowledgment[]> {
    const firestore = requireDb();
    const snap = await getDocs(collection(firestore, 'workload_acknowledgments'));
    return snap.docs.map((d) => d.data() as WorkloadAcknowledgment);
  },

  async fetchTeacherAcknowledgment(teacherId: string): Promise<WorkloadAcknowledgment | null> {
    const firestore = requireDb();
    const snap = await getDocs(
      query(collection(firestore, 'workload_acknowledgments'), where('teacherId', '==', teacherId)),
    );
    if (snap.empty) return null;
    return snap.docs[0].data() as WorkloadAcknowledgment;
  },

  async saveAcknowledgment(ack: WorkloadAcknowledgment): Promise<void> {
    const firestore = requireDb();
    await setDoc(doc(firestore, 'workload_acknowledgments', ack.teacherId), ack);
  },

  async resolveAcknowledgment(
    ack: WorkloadAcknowledgment,
    adminUid: string,
    adminEmail: string,
  ): Promise<void> {
    const firestore = requireDb();
    await setDoc(doc(firestore, 'workload_acknowledgments', ack.teacherId), {
      ...ack,
      status: 'RESOLVED',
      updatedAt: Date.now(),
      updatedByUid: adminUid,
      updatedByEmail: adminEmail,
    });
  },

  subscribeAcknowledgments(
    onData: (acks: WorkloadAcknowledgment[]) => void,
    onError?: (err: Error) => void,
  ): () => void {
    const firestore = requireDb();
    return onSnapshot(
      collection(firestore, 'workload_acknowledgments'),
      (snap) => {
        onData(snap.docs.map((d) => d.data() as WorkloadAcknowledgment));
      },
      (err) => {
        onError?.(err);
      },
    );
  },

  subscribeTeacherAcknowledgment(
    teacherId: string,
    onData: (ack: WorkloadAcknowledgment | null) => void,
    onError?: (err: Error) => void,
  ): () => void {
    const firestore = requireDb();
    return onSnapshot(
      doc(firestore, 'workload_acknowledgments', teacherId),
      (snap) => {
        onData(snap.exists() ? (snap.data() as WorkloadAcknowledgment) : null);
      },
      (err) => {
        onError?.(err);
      },
    );
  },
};
