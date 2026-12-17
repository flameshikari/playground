"""Regression tests using independent S55H wire captures."""

import sys
import unittest
from pathlib import Path

# Load the wire protocol without initializing Home Assistant.
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "custom_components/tcl_soundbar"))
from protocol import Command, FrameStream, decode, encode
sys.path.pop(0)

STATE = bytes.fromhex(
    "52 43 02 05 00 43 00 22 00 00 15 00 01 01 01 00 "
    "00 00 00 00 00 00 00 03 02 01 01 00 00 00 00 01 "
    "00 01 00 00 00 00 00 00 00 00"
)
ACK = bytes.fromhex("52 43 02 04 00 ab 00 01 aa")
BASS = bytes.fromhex("52 43 01 01 00 88 00 06 00 86 00 fc 00 00")


class ProtocolTest(unittest.TestCase):
    def test_commands(self):
        for command, value, payload in (
            (Command.STATE, 0, "5243010500070006000100000000"),
            (Command.SOURCE, 5, "52430101001a0006000f00050000"),
            (Command.BASS, -6, "5243010100040006000400fa0000"),
        ):
            self.assertEqual(encode(command, value), bytes.fromhex(payload))

    def test_fragmented_and_corrupt_frames(self):
        corrupt = bytearray(STATE)
        corrupt[5] ^= 0xFF
        for split in range(1, len(STATE)):
            stream = FrameStream()
            self.assertEqual(list(stream.feed(b"noise" + corrupt + STATE[:split])), [])
            frames = list(stream.feed(STATE[split:] + ACK + BASS))
            self.assertEqual(frames, [STATE, ACK, BASS])
        self.assertEqual(decode(ACK), {})
        self.assertEqual(decode(BASS), {"bass": -4})
        self.assertEqual(
            decode(STATE),
            {
                "volume": 21,
                "profile": 0,
                "bass": 1,
                "treble": 1,
                "power": 1,
                "playing": 0,
                "mute": 0,
                "source": 3,
                "eq": 1,
                "dts": 1,
                "night": 0,
                "surround": 0,
                "dialogue": 0,
                "slots": (1,),
            },
        )
