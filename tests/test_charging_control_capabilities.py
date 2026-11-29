"""Source-level regression checks for charging modes when DEADLINE is absent.

Run from either checkout with: python3 lineage-sdk/tests/test_charging_control_capabilities.py
"""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
SDK = ROOT / 'lineage-sdk'
PARTS = ROOT / 'packages/apps/LineageParts'

def source(path):
    return path.read_text()

class ChargingControlCapabilitiesTest(unittest.TestCase):
    def test_deadline_or_opted_in_scheduled_limit_serves_timed_modes(self):
        controller = source(SDK / 'lineage/lib/main/java/org/lineageos/platform/internal/health/ChargingControlController.java')
        timed = controller.split('else if (mode == MODE_AUTO || mode == MODE_MANUAL) {', 1)[1].split('\n        }', 1)[0]
        self.assertIn('mDeadline.isSupported()', timed)
        self.assertIn('mScheduledLimit.isSupported()', timed)
        self.assertNotIn('mLimit.isSupported()', timed)
        self.assertNotIn('mToggle.isSupported()', timed)
        self.assertIn('getProviderForMode(mode)', controller.split('public boolean isModeSupported(int mode)', 1)[1])

    def test_saved_mode_migration_and_provider_transition(self):
        controller = source(SDK / 'lineage/lib/main/java/org/lineageos/platform/internal/health/ChargingControlController.java')
        self.assertIn('migrateUnsupportedMode', controller)
        self.assertIn('putInt(LineageSettings.System.CHARGING_CONTROL_MODE, fallback)', controller)
        self.assertIn('mCurrentProvider.disable()', controller)
        self.assertIn('mCurrentProvider = provider', controller)
        self.assertIn('unregisterReceiver(mAlarmBroadcastReceiver)', controller)
        self.assertIn('if (isModeSupported(mode))', controller)
        self.assertIn('isModeSupported(MODE_LIMIT) ? MODE_LIMIT', controller)
        self.assertIn('setMode(migrateUnsupportedMode(mDefaultMode))', controller)
        transition = controller.split('private void switchProvider(', 1)[1].split(
                'ChargingControlProvider getProviderForMode', 1)[0]
        self.assertLess(transition.index('resetInternalState()'),
                transition.index('mCurrentProvider = provider'))
        self.assertLess(transition.index('mCurrentProvider.disable()'),
                transition.index('mCurrentProvider = provider'))
        self.assertIn('if (mode == MODE_AUTO || mode == MODE_MANUAL)', controller.split('protected void updateChargeControl()', 1)[1])

    def test_binder_exposes_capability_to_ui(self):
        aidl = source(SDK / 'sdk/src/java/lineageos/health/IHealthInterface.aidl')
        client = source(SDK / 'sdk/src/java/lineageos/health/HealthInterface.java')
        service = source(SDK / 'lineage/lib/main/java/org/lineageos/platform/internal/health/HealthInterfaceService.java')
        ui = source(PARTS / 'src/org/lineageos/lineageparts/health/ChargingControlSettings.java')
        self.assertIn('boolean isChargingControlModeSupported(int mode);', aidl)
        self.assertIn('sService.isChargingControlModeSupported(mode)', client)
        self.assertIn('mCCC.isModeSupported(mode)', service)
        self.assertIn('mHealthInterface.isModeSupported(mode)', ui)
        self.assertIn('setEntries(', ui)
        self.assertIn('setEntryValues(', ui)
        self.assertIn('if (mHealthInterface.isModeSupported(mode))', ui)
        self.assertIn('mChargingControlModePref.setVisible(!entries.isEmpty())', ui)
        self.assertIn('if (!mHealthInterface.setMode(chargingControlMode))', ui)

if __name__ == '__main__':
    unittest.main()
