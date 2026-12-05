import rawRoomsCatalog from '../../../scheduler-api/rooms_catalog.json';
import type { RoomItem } from '../types/domain';

export const CANONICAL_ROOMS_CATALOG: RoomItem[] = rawRoomsCatalog as RoomItem[];
