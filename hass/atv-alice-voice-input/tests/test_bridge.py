"""Exercise the Android HTTP contract with Home Assistant and a simulated speaker."""

import asyncio
import hashlib
import json
import unittest
from types import SimpleNamespace
from unittest.mock import AsyncMock, Mock, patch

from aiohttp import web
from homeassistant.components.http import KEY_HASS

from custom_components import atv_alice_voice_input as bridge
from examples.alice_skill import handler


class BridgeTest(unittest.IsolatedAsyncioTestCase):
    async def asyncSetUp(self):
        self.hass = SimpleNamespace(
            loop=asyncio.get_running_loop(), data={}, services=Mock(), http=Mock()
        )
        self.key = "atv_test"
        digest = hashlib.sha256(self.key.encode()).hexdigest()
        config = bridge.CONFIG_SCHEMA({bridge.DOMAIN: {"key_sha256": digest}})
        await bridge.async_setup(self.hass, config)
        self.view = self.hass.data[bridge.DOMAIN]
        self.assertEqual(self.view.url, "/api/atv_alice_voice_input")
        self.request = SimpleNamespace(
            headers={"X-Dictation-Key": self.key}, app={KEY_HASS: self.hass},
            can_read_body=True, json=AsyncMock(return_value={"request_id": "test"}),
        )

    async def test_invalid_key(self):
        self.request.headers.clear()
        with self.assertRaises(web.HTTPUnauthorized):
            await self.view.post(self.request)

    async def test_dialog_reply(self):
        async def service(domain, action, data, **kwargs):
            if domain == "script":
                self.assertEqual(action, bridge.DOMAIN)
                call = SimpleNamespace(context=None, data={
                    **data, "station": "media_player.example", "skill": "example", "prompt": "Search?",
                })
                return await self.view.listen(call)
            self.assertEqual((domain, action), ("media_player", "play_media"))
            prefix, skill, tag = data["media_content_type"].split(":")
            self.assertEqual((prefix, skill), ("dialog", "example"))
            event = {"state": {"session": {"dialog": tag}}, "request": {"original_utterance": "hello"}}
            await asyncio.to_thread(handler, event, {"hass": self.hass})

        self.hass.services.async_call = service
        with patch.object(bridge, "async_track_state_change_event"):
            response = await asyncio.wait_for(self.view.post(self.request), 3)
        self.assertEqual(json.loads(response.body), {"service_response": {"text": "hello"}})
        self.assertFalse(self.view.sessions)
        self.assertFalse(self.view.requests)

    async def test_cancel(self):
        future = self.hass.loop.create_future()
        self.view.requests["test"] = future
        self.request.json.return_value = {"request_id": "test", "cancel": True}
        response = await self.view.post(self.request)
        self.assertEqual(response.status, 204)
        self.assertEqual(future.result(), "")
