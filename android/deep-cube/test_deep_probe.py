import unittest

from deep_probe import CubeState, parse_state


class CubeStateTests(unittest.TestCase):
    def test_physical_start_on_firmware_1_2_5(self):
        packet = bytes.fromhex("aa 01 7f 00 90 a0 c3 9e 54 67 3c 61")
        self.assertEqual(parse_state(packet), CubeState(True, 1, None, None, 127, 0))

    def test_valid_countdown(self):
        packet = bytes.fromhex("aa 01 ff 19 10 0e 00 00 84 03 00 00")
        self.assertEqual(parse_state(packet), CubeState(True, 1, 3600, 900, 255, 25))

    def test_paused_without_valid_percent(self):
        packet = bytes.fromhex("bb 65 00 ff 10 0e 00 00 05 00 00 00")
        self.assertEqual(parse_state(packet), CubeState(True, 101, 3600, 5, 0, None, True))

    def test_idle(self):
        self.assertFalse(parse_state(bytes(12)).running)

    def test_unrecognized_mode(self):
        with self.assertRaises(ValueError):
            parse_state(bytes.fromhex("ff") + bytes(11))
