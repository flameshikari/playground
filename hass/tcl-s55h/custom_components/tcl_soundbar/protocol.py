"""TCL S55H commands and notification framing."""

from collections.abc import Iterator
from dataclasses import dataclass
from enum import IntEnum


class Command(IntEnum):
    STATE = 0x01
    VOLUME = 0x02
    PROFILE = 0x03
    BASS = 0x04
    TREBLE = 0x05
    POWER_TOGGLE = 0x06
    PREVIOUS = 0x07
    NEXT = 0x08
    VOLUME_UP = 0x0B
    VOLUME_DOWN = 0x0C
    PLAY_PAUSE = 0x0D
    MUTE = 0x0E
    SOURCE = 0x0F
    PAIRING = 0x10
    EQ = 0x11
    DTS = 0x12
    NIGHT = 0x13
    SURROUND = 0x14
    DIALOGUE = 0x16
    VERSION = 0x18


SOURCES = {1: "HDMI eARC", 2: "Optical", 3: "AUX", 4: "USB", 5: "Bluetooth"}
MODES = {6: "Standard", 3: "Movie", 1: "Music", 2: "Voice", 4: "Game", 5: "Sports"}
PROFILES = ["Default", "Sonic 1", "Sonic 2", "Sonic 3"]


@dataclass(frozen=True)
class Field:
    name: str
    offset: int
    minimum: int = 0
    maximum: int = 1

    def decode(self, raw: int) -> dict[str, int]:
        if self.minimum < 0 and raw >= 128:
            raw -= 256
        return {self.name: raw} if self.minimum <= raw <= self.maximum else {}


FIELDS = {
    0x84: Field("volume", 10, 0, 100),
    0x85: Field("profile", 11, 0, 3),
    0x86: Field("bass", 12, -6, 6),
    0x87: Field("treble", 13, -6, 6),
    0x88: Field("power", 14, 0, 3),
    0x8F: Field("playing", 21),
    0x90: Field("mute", 22),
    0x91: Field("source", 23, 1, 5),
    0x93: Field("eq", 25, 1, 6),
    0x94: Field("dts", 26),
    0x95: Field("night", 27),
    0x96: Field("surround", 28),
    0x98: Field("dialogue", 30),
}


def encode(command: Command, value: int = 0) -> bytes:
    """Encode a command including the length and modulo-256 checksum."""
    body = bytes((0, 6, 0, command, 0, value & 0xFF, 0, 0))
    kind = 5 if command == Command.STATE else 1
    return b"RC" + bytes((1, kind, 0, sum(body) & 0xFF)) + body


class FrameStream:
    """Collect fragmented notifications and extract complete, validated frames."""

    def __init__(self) -> None:
        self.buffer = bytearray()

    def feed(self, chunk: bytes) -> Iterator[bytes]:
        buf = self.buffer
        buf.extend(chunk)
        while buf:
            start = buf.find(b"RC")
            if start == -1:
                buf[:] = b"R" if buf.endswith(b"R") else b""
                return
            del buf[:start]
            if len(buf) < 8:
                return
            end = 8 + int.from_bytes(buf[6:8], "big")
            if buf[2] not in (1, 2) or not 9 <= end <= 1024:
                del buf[0]
                continue
            if len(buf) < end:
                return
            if sum(buf[6:end]) & 0xFF != buf[5]:
                del buf[0]
                continue
            frame = bytes(buf[:end])
            del buf[:end]
            yield frame


type State = dict[str, int | str | tuple[int, ...]]


def decode(frame: bytes) -> State:
    """Decode a validated state, individual property, or firmware report."""
    if frame[3] == 5 and len(frame) >= 15:
        state: State = {}
        for field in FIELDS.values():
            if field.offset < len(frame):
                state.update(field.decode(frame[field.offset]))
        if len(frame) >= 36:
            state["slots"] = tuple(i for i in range(1, 4) if frame[32 + i] == 1)
        return state
    if frame[3] == 1 and len(frame) >= 12:
        if field := FIELDS.get(frame[9]):
            return field.decode(frame[11])
        if frame[9] == Command.VERSION:
            version = bytes(b for b in frame[10:] if 32 <= b < 127).decode().strip()
            if version:
                return {"version": version[:100]}
    return {}
