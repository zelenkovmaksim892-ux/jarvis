import tempfile
import unittest
from pathlib import Path

from pc_companion import PairingStore


class PairingStoreTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.store = PairingStore(Path(self.temp.name) / "devices.json")

    def tearDown(self):
        self.temp.cleanup()

    def claim(self):
        return self.store.claim(self.store.challenge, "android-test-id", "Jarvis phone")

    def test_pairing_secret_can_be_claimed_only_once(self):
        self.assertIsNotNone(self.claim())
        self.assertIsNone(self.claim())

    def test_device_token_is_not_delivered_before_desktop_approval(self):
        request_id = self.claim()
        self.assertEqual(self.store.poll(request_id), {"state": "pending"})
        self.assertTrue(self.store.decide(request_id, True))
        first = self.store.poll(request_id)
        second = self.store.poll(request_id)
        self.assertEqual(first["state"], "approved")
        self.assertEqual(first["device_token"], second["device_token"])
        self.assertTrue(self.store.complete_pairing(request_id, first["device_token"]))
        self.assertEqual(self.store.poll(request_id), {"state": "approved"})
        self.assertFalse(self.store.complete_pairing(request_id, first["device_token"]))

    def test_denied_pairing_never_receives_token(self):
        request_id = self.claim()
        self.assertTrue(self.store.decide(request_id, False))
        self.assertEqual(self.store.poll(request_id), {"state": "denied"})

    def test_revoked_device_token_is_no_longer_authorized(self):
        request_id = self.claim()
        self.assertTrue(self.store.decide(request_id, True))
        token = self.store.poll(request_id)["device_token"]
        self.assertTrue(self.store.is_authorized(token))
        token_hash = next(iter(self.store.devices))
        self.assertTrue(self.store.revoke(token_hash))
        self.assertFalse(self.store.is_authorized(token))


if __name__ == "__main__":
    unittest.main()
