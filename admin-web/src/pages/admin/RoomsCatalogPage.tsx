import React, { useMemo, useState } from 'react';
import { Building2, CheckCircle2, Database, Plus, Search } from 'lucide-react';
import { CANONICAL_ROOMS_CATALOG } from '../../lib/roomsCatalog';
import { firestoreService } from '../../lib/firestoreService';
import type { RoomItem } from '../../types/domain';

interface RoomsCatalogPageProps {
  rooms: RoomItem[];
  onRoomsUpdated: (rooms: RoomItem[]) => void;
}

export const RoomsCatalogPage: React.FC<RoomsCatalogPageProps> = ({ rooms, onRoomsUpdated }) => {
  const [buildingFilter, setBuildingFilter] = useState<'ALL' | 'MAIN' | 'FIT' | 'LIBRARY'>('ALL');
  const [search, setSearch] = useState('');
  const [busy, setBusy] = useState(false);
  const [msg, setMsg] = useState<string | null>(null);
  const [errMsg, setErrMsg] = useState<string | null>(null);

  const [newBuilding, setNewBuilding] = useState<'MAIN' | 'FIT' | 'LIBRARY'>('FIT');
  const [newNumber, setNewNumber] = useState('113');
  const [newCapacity, setNewCapacity] = useState(28);
  const [newPcs, setNewPcs] = useState(26);
  const [newType, setNewType] = useState('COMPUTER_LAB');

  const filteredRooms = useMemo(() => {
    const q = search.trim().toLowerCase();
    return rooms.filter((r) => {
      if (buildingFilter !== 'ALL' && r.building !== buildingFilter) return false;
      if (!q) return true;
      return r.id.toLowerCase().includes(q) || r.type.toLowerCase().includes(q);
    });
  }, [rooms, buildingFilter, search]);

  const handleImport150 = async () => {
    setBusy(true);
    setMsg(null);
    setErrMsg(null);
    try {
      await firestoreService.saveRoomsCatalogBatch(CANONICAL_ROOMS_CATALOG);
      const mergedMap = new Map(rooms.map((r) => [r.id, r]));
      CANONICAL_ROOMS_CATALOG.forEach((r) => mergedMap.set(r.id, r));
      const merged = Array.from(mergedMap.values()).sort(
        (a, b) => a.building.localeCompare(b.building) || a.number - b.number,
      );
      onRoomsUpdated(merged);
      setMsg(`Успешно импортировано ${CANONICAL_ROOMS_CATALOG.length} эталонных аудиторий в Firestore (rooms).`);
    } catch (err) {
      setErrMsg(err instanceof Error ? err.message : 'Ошибка импорта аудиторий');
    } finally {
      setBusy(false);
    }
  };

  const addSpecificRoom = async (room: RoomItem) => {
    setBusy(true);
    setMsg(null);
    setErrMsg(null);
    try {
      await firestoreService.upsertRoom(room);
      const next = [...rooms.filter((r) => r.id !== room.id), room].sort(
        (a, b) => a.building.localeCompare(b.building) || a.number - b.number,
      );
      onRoomsUpdated(next);
      setMsg(`Аудитория ${room.id} (${room.capacity} мест, ${room.pcsCount} ПК) сохранена в Firestore.`);
    } catch (err) {
      setErrMsg(err instanceof Error ? err.message : 'Ошибка добавления аудитории');
    } finally {
      setBusy(false);
    }
  };

  const handleQuickAddMissing = (num: number) => {
    const floor = Math.max(1, Math.floor(num / 100));
    void addSpecificRoom({
      id: `FIT-${num}`,
      building: 'FIT',
      floor,
      number: num,
      capacity: 28,
      pcsCount: 26,
      hasProjector: true,
      type: 'COMPUTER_LAB',
      isActive: true,
    });
  };

  const handleCreateCustom = (e: React.FormEvent) => {
    e.preventDefault();
    const num = Number(newNumber);
    if (!Number.isFinite(num) || num <= 0) return;
    const prefix = newBuilding === 'LIBRARY' ? 'LIB' : newBuilding;
    const floor = Math.max(1, Math.floor(num / 100));
    void addSpecificRoom({
      id: `${prefix}-${num}`,
      building: newBuilding,
      floor,
      number: num,
      capacity: Number(newCapacity),
      pcsCount: Number(newPcs),
      hasProjector: true,
      type: newType,
      isActive: true,
    });
  };

  const handleToggleActive = async (room: RoomItem) => {
    const updated: RoomItem = { ...room, isActive: !room.isActive };
    const nextList = rooms.map((r) => (r.id === room.id ? updated : r));
    onRoomsUpdated(nextList);
    try {
      await firestoreService.upsertRoom(updated);
    } catch (err) {
      setErrMsg(err instanceof Error ? err.message : 'Не удалось обновить статус аудитории');
      onRoomsUpdated(rooms);
    }
  };

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-navy-900">Справочник аудиторий (rooms)</h1>
          <p className="text-sm text-slate-500 mt-1">
            Эталон SmartCampus ({rooms.length} ауд.) — управление активностью (ремонт/доступна) и добавление кабинетов
          </p>
        </div>
        <div className="flex flex-wrap gap-2.5">
          <button
            type="button"
            disabled={busy}
            onClick={() => handleQuickAddMissing(113)}
            className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl border border-navy-200 bg-white text-navy-900 text-xs font-semibold hover:bg-slate-50"
          >
            <Plus className="w-3.5 h-3.5 text-gold-600" />
            FIT-113
          </button>
          <button
            type="button"
            disabled={busy}
            onClick={() => handleQuickAddMissing(414)}
            className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl border border-navy-200 bg-white text-navy-900 text-xs font-semibold hover:bg-slate-50"
          >
            <Plus className="w-3.5 h-3.5 text-gold-600" />
            FIT-414
          </button>
          <button
            type="button"
            disabled={busy}
            onClick={() => void handleImport150()}
            className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-gradient-to-r from-gold-300 via-gold-400 to-gold-500 text-navy-950 text-sm font-bold hover:brightness-105 disabled:opacity-50"
          >
            <Database className="w-4 h-4" />
            Импортировать 150 аудиторий в Firestore
          </button>
        </div>
      </div>

      {msg && (
        <div className="p-3 rounded-xl bg-emerald-50 border border-emerald-200 text-emerald-800 text-sm flex items-center gap-2">
          <CheckCircle2 className="w-4 h-4 text-emerald-600" />
          {msg}
        </div>
      )}
      {errMsg && (
        <div className="p-3 rounded-xl bg-red-50 border border-red-200 text-red-700 text-sm">
          {errMsg}
        </div>
      )}

      {/* Quick Add Room Form */}
      <form
        onSubmit={handleCreateCustom}
        className="bg-white rounded-xl border border-slate-200 p-4 flex flex-wrap items-end gap-3"
      >
        <div>
          <label className="block text-[11px] font-semibold text-slate-500 mb-1">Корпус</label>
          <select
            value={newBuilding}
            onChange={(e) => setNewBuilding(e.target.value as 'MAIN' | 'FIT' | 'LIBRARY')}
            className="rounded-lg border border-slate-300 px-2.5 py-1.5 text-xs"
          >
            <option value="FIT">FIT</option>
            <option value="MAIN">MAIN</option>
            <option value="LIBRARY">LIBRARY</option>
          </select>
        </div>
        <div>
          <label className="block text-[11px] font-semibold text-slate-500 mb-1">Номер</label>
          <input
            type="number"
            value={newNumber}
            onChange={(e) => setNewNumber(e.target.value)}
            className="w-24 rounded-lg border border-slate-300 px-2.5 py-1.5 text-xs"
          />
        </div>
        <div>
          <label className="block text-[11px] font-semibold text-slate-500 mb-1">Мест</label>
          <input
            type="number"
            value={newCapacity}
            onChange={(e) => setNewCapacity(Number(e.target.value))}
            className="w-20 rounded-lg border border-slate-300 px-2.5 py-1.5 text-xs"
          />
        </div>
        <div>
          <label className="block text-[11px] font-semibold text-slate-500 mb-1">ПК</label>
          <input
            type="number"
            value={newPcs}
            onChange={(e) => setNewPcs(Number(e.target.value))}
            className="w-20 rounded-lg border border-slate-300 px-2.5 py-1.5 text-xs"
          />
        </div>
        <div>
          <label className="block text-[11px] font-semibold text-slate-500 mb-1">Тип</label>
          <select
            value={newType}
            onChange={(e) => setNewType(e.target.value)}
            className="rounded-lg border border-slate-300 px-2.5 py-1.5 text-xs"
          >
            <option value="COMPUTER_LAB">COMPUTER_LAB</option>
            <option value="LECTURE">LECTURE</option>
            <option value="LABORATORY">LABORATORY</option>
            <option value="READING_HALL">READING_HALL</option>
          </select>
        </div>
        <button
          type="submit"
          disabled={busy}
          className="px-4 py-1.5 rounded-lg bg-navy-900 text-white text-xs font-semibold hover:bg-navy-800"
        >
          Добавить / Обновить кабинет
        </button>
      </form>

      {/* Filter bar */}
      <div className="flex flex-wrap items-center justify-between gap-3 bg-white p-3 rounded-xl border border-slate-200">
        <div className="flex gap-1.5">
          {(['ALL', 'MAIN', 'FIT', 'LIBRARY'] as const).map((b) => (
            <button
              key={b}
              type="button"
              onClick={() => setBuildingFilter(b)}
              className={`px-3 py-1.5 rounded-lg text-xs font-semibold ${
                buildingFilter === b ? 'bg-navy-900 text-white' : 'text-slate-600 hover:bg-slate-100'
              }`}
            >
              {b === 'ALL' ? `Все (${rooms.length})` : b}
            </button>
          ))}
        </div>
        <div className="relative">
          <Search className="w-3.5 h-3.5 text-slate-400 absolute left-3 top-2.5" />
          <input
            type="text"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Поиск FIT-407 / LECTURE..."
            className="pl-8 pr-3 py-1.5 rounded-lg border border-slate-300 text-xs w-56"
          />
        </div>
      </div>

      {/* Rooms Table */}
      <div className="bg-white rounded-xl border border-slate-200 shadow-xs overflow-x-auto">
        <table className="w-full text-xs border-collapse">
          <thead>
            <tr className="bg-navy-900 text-white text-left">
              <th className="px-3 py-3">Room ID</th>
              <th className="px-3 py-3">Корпус</th>
              <th className="px-3 py-3 text-center">Этаж</th>
              <th className="px-3 py-3">Тип</th>
              <th className="px-3 py-3 text-right">Мест</th>
              <th className="px-3 py-3 text-right">ПК</th>
              <th className="px-3 py-3 text-center">Статус (isActive)</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {filteredRooms.map((r) => (
              <tr key={r.id} className={!r.isActive ? 'bg-amber-50/60 text-slate-400' : 'hover:bg-slate-50'}>
                <td className="px-3 py-2 font-bold text-navy-900 inline-flex items-center gap-1.5">
                  <Building2 className="w-3.5 h-3.5 text-gold-600" />
                  {r.id}
                </td>
                <td className="px-3 py-2">{r.building}</td>
                <td className="px-3 py-2 text-center tabular-nums">{r.floor}</td>
                <td className="px-3 py-2 font-mono text-[11px]">{r.type}</td>
                <td className="px-3 py-2 text-right tabular-nums font-semibold">{r.capacity}</td>
                <td className="px-3 py-2 text-right tabular-nums">{r.pcsCount}</td>
                <td className="px-3 py-2 text-center">
                  <button
                    type="button"
                    onClick={() => void handleToggleActive(r)}
                    className={`px-3 py-1 rounded-full text-[11px] font-semibold transition ${
                      r.isActive
                        ? 'bg-emerald-100 text-emerald-800 hover:bg-emerald-200'
                        : 'bg-red-100 text-red-700 hover:bg-red-200'
                    }`}
                  >
                    {r.isActive ? 'Доступна' : 'Ремонт / Закрыта'}
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
};
