import runpy
from pathlib import Path
import unittest

module = runpy.run_path(str(Path(__file__).with_name("measure-sonora-session.py")))
charge = module["charge_uah"]
stats = module["battery_stats"]
raw = """AC powered: false
USB powered: false
Wireless powered: false
status: 3
Charge counter: 2810000"""


class BatteryTest(unittest.TestCase):
    def test_discharge(self):
        self.assertEqual(stats([charge(raw), 2808500])["device_discharge_mah"], 1.5)
        self.assertIsNone(stats([12, 12])["device_discharge_mah"])

    def test_invalid(self):
        for value in [raw.replace("false", "true"), raw.replace("status: 3", "status: 2"),
                      raw.replace("2810000", "0"), raw.split("Charge")[0], "UPDATES STOPPED\n" + raw]:
            with self.assertRaises(ValueError):
                charge(value)
        with self.assertRaises(ValueError):
            stats([90, 95, 80])


if __name__ == "__main__":
    unittest.main()
