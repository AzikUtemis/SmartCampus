"""Export canonical 150-room catalog from Android SampleData.kt & Models.kt (read-only)."""

from __future__ import annotations

import json
import re
from pathlib import Path
from typing import Any, Dict, List

DEFAULT_SAMPLE_DATA = (
    Path(__file__).resolve().parent.parent
    / "app"
    / "src"
    / "main"
    / "java"
    / "kz"
    / "smartcampus"
    / "app"
    / "data"
    / "SampleData.kt"
)
DEFAULT_MODELS = DEFAULT_SAMPLE_DATA.parent / "Models.kt"
DEFAULT_OUTPUT = Path(__file__).resolve().parent / "rooms_catalog.json"


def _parse_building_floors(models_text: str) -> Dict[str, int]:
    """Read building floor counts from Models.kt without modifying Android files."""
    floors: Dict[str, int] = {}
    for building in ("MAIN", "FIT", "LIBRARY"):
        pattern = rf"{building}\s*\(.*?floors\s*=\s*(\d+)"
        match = re.search(pattern, models_text, flags=re.DOTALL)
        if not match:
            raise ValueError(f"Could not find floor count for {building} in Models.kt")
        floors[building] = int(match.group(1))
    return floors


def _verify_sample_data_structure(sample_text: str) -> None:
    """Assert expected room generation formulas exist in SampleData.kt."""
    required_markers = [
        "BuildingType.MAIN",
        "BuildingType.FIT",
        "BuildingType.LIBRARY",
        "30 + (num % 5) * 10",
        "24 + (num % 6) * 6",
        "seats = 28",
        "seats = 36",
    ]
    for marker in required_markers:
        if marker not in sample_text:
            raise ValueError(f"SampleData.kt marker changed or missing: {marker}")


def generate_rooms_catalog(
    sample_data_path: Path = DEFAULT_SAMPLE_DATA,
    models_path: Path = DEFAULT_MODELS,
) -> List[Dict[str, Any]]:
    """Build exact 150-room catalog matching SmartCampus Android SampleData.kt."""
    models_text = models_path.read_text(encoding="utf-8")
    sample_text = sample_data_path.read_text(encoding="utf-8")
    _verify_sample_data_structure(sample_text)
    floors_by_building = _parse_building_floors(models_text)

    rooms: List[Dict[str, Any]] = []

    # MAIN: 4 floors x 12 rooms = 48
    for floor in range(1, floors_by_building["MAIN"] + 1):
        base = floor * 100
        for offset in (1, 3, 5, 7, 9, 11):
            num = base + offset
            if num % 4 == 0:
                rtype = "DEAN_OFFICE"
            elif num % 3 == 0:
                rtype = "COMPUTER_LAB"
            else:
                rtype = "LECTURE"
            rooms.append(
                {
                    "id": f"MAIN-{num}",
                    "building": "MAIN",
                    "floor": floor,
                    "number": num,
                    "capacity": 30 + (num % 5) * 10,
                    "pcsCount": 25 if rtype == "COMPUTER_LAB" else 0,
                    "hasProjector": True,
                    "type": rtype,
                    "isActive": True,
                }
            )
        for offset in (2, 4, 6, 8, 10, 12):
            num = base + offset
            if num % 5 == 0:
                rtype = "READING_HALL"
            elif num % 2 == 0:
                rtype = "LECTURE"
            else:
                rtype = "LABORATORY"
            rooms.append(
                {
                    "id": f"MAIN-{num}",
                    "building": "MAIN",
                    "floor": floor,
                    "number": num,
                    "capacity": 24 + (num % 6) * 6,
                    "pcsCount": 20 if rtype == "COMPUTER_LAB" else 0,
                    "hasProjector": True,
                    "type": rtype,
                    "isActive": True,
                }
            )

    # FIT: 7 floors x 12 rooms = 84
    for floor in range(1, floors_by_building["FIT"] + 1):
        base = floor * 100
        for offset in (1, 2, 3, 4, 5, 6):
            num = base + offset
            rtype = "COMPUTER_LAB" if offset % 2 == 1 else "LABORATORY"
            rooms.append(
                {
                    "id": f"FIT-{num}",
                    "building": "FIT",
                    "floor": floor,
                    "number": num,
                    "capacity": 28,
                    "pcsCount": 26,
                    "hasProjector": True,
                    "type": rtype,
                    "isActive": True,
                }
            )
        for offset in (7, 8, 9, 10, 11, 12):
            num = base + offset
            if offset in (7, 8):
                rtype = "COMPUTER_LAB"
            elif offset == 9:
                rtype = "DEAN_OFFICE"
            else:
                rtype = "LECTURE"
            rooms.append(
                {
                    "id": f"FIT-{num}",
                    "building": "FIT",
                    "floor": floor,
                    "number": num,
                    "capacity": 36,
                    "pcsCount": 30 if rtype == "COMPUTER_LAB" else 0,
                    "hasProjector": True,
                    "type": rtype,
                    "isActive": True,
                }
            )

    # LIBRARY: 3 floors x 6 rooms = 18
    lib_spec = [
        (1, "READING_HALL"),
        (2, "COMPUTER_LAB"),
        (3, "READING_HALL"),
        (4, "DEAN_OFFICE"),
        (5, "READING_HALL"),
        (6, "LECTURE"),
    ]
    for floor in range(1, floors_by_building["LIBRARY"] + 1):
        base = floor * 100
        for offset, rtype in lib_spec:
            num = base + offset
            rooms.append(
                {
                    "id": f"LIB-{num}",
                    "building": "LIBRARY",
                    "floor": floor,
                    "number": num,
                    "capacity": 50 if rtype == "READING_HALL" else 24,
                    "pcsCount": 20 if rtype == "COMPUTER_LAB" else 4,
                    "hasProjector": True,
                    "type": rtype,
                    "isActive": True,
                }
            )

    return rooms


def export_rooms_catalog(output_path: Path = DEFAULT_OUTPUT) -> List[Dict[str, Any]]:
    """Write rooms_catalog.json and verify exact count == 150."""
    rooms = generate_rooms_catalog()
    if len(rooms) != 150:
        raise AssertionError(f"Expected 150 rooms from SampleData.kt, got {len(rooms)}")
    unique_ids = {r["id"] for r in rooms}
    if len(unique_ids) != 150:
        raise AssertionError(f"Duplicate room IDs detected: {len(unique_ids)}")
    output_path.write_text(
        json.dumps(rooms, ensure_ascii=False, indent=2),
        encoding="utf-8",
    )
    return rooms


if __name__ == "__main__":
    exported = export_rooms_catalog()
    print(f"Exported {len(exported)} rooms to {DEFAULT_OUTPUT}")
