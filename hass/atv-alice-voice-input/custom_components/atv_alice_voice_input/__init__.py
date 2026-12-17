"""One-shot voice searches requested by the paired TV box."""
import asyncio
import hashlib
import hmac
from uuid import uuid4

import voluptuous as vol
from aiohttp import web
from homeassistant.components.http import HomeAssistantView, KEY_HASS
from homeassistant.core import SupportsResponse, callback
from homeassistant.helpers import config_validation as cv
from homeassistant.helpers.event import async_track_state_change_event

DOMAIN = "atv_alice_voice_input"
CONFIG_SCHEMA = vol.Schema(
    {DOMAIN: {vol.Required("key_sha256"): vol.Match(r"^[0-9a-f]{64}$")}},
    extra=vol.ALLOW_EXTRA,
)


async def async_setup(hass, config):
    bridge = Dictation(hass, config[DOMAIN]["key_sha256"])
    hass.data[DOMAIN] = bridge
    hass.http.register_view(bridge)
    hass.services.async_register(
        DOMAIN, "listen", bridge.listen, supports_response=SupportsResponse.ONLY,
        schema=vol.Schema({
            vol.Required("station"): cv.entity_id,
            vol.Required("skill"): cv.string,
            vol.Required("prompt"): cv.string,
            vol.Optional("request_id", default=""): cv.string,
        }),
    )
    hass.services.async_register(DOMAIN, "cancel", bridge.cancel_service,
                                 schema=vol.Schema({vol.Required("request_id"): cv.string}))
    return True


class Dictation(HomeAssistantView):
    url = f"/api/{DOMAIN}"
    name = f"api:{DOMAIN}"
    requires_auth = False  # This view authenticates the device key below.

    def __init__(self, hass, digest):
        self.hass = hass
        self.digest = digest
        self.lock = asyncio.Lock()
        self.requests = {}
        self.sessions = {}

    @callback
    def accept_reply(self, tag, text):
        result = self.sessions.get(tag)
        if result is None or result.done():
            return False
        result.set_result(text)
        return True

    @callback
    def cancel_request(self, request_id):
        result = self.requests.get(request_id)
        if result is not None and not result.done():
            result.set_result("")

    async def cancel_service(self, call):
        self.cancel_request(call.data["request_id"])

    async def listen(self, call):
        station = call.data["station"]
        request_id = call.data["request_id"] or uuid4().hex
        tag = "atv_" + uuid4().hex
        result = self.requests.get(request_id)
        owns_request = result is None
        if owns_request:
            result = self.requests[request_id] = self.hass.loop.create_future()
        self.sessions[tag] = result
        listening = False
        idle_timer = None

        @callback
        def finish_if_idle():
            if not result.done():
                result.set_result("")

        @callback
        def station_changed(event):
            nonlocal listening, idle_timer
            new = event.data.get("new_state")
            state = new.attributes.get("alice_state") if new else None
            if state != "IDLE" and idle_timer:
                idle_timer.cancel()
                idle_timer = None
            if state == "LISTENING":
                listening = True
            elif listening and state == "IDLE" and idle_timer is None:
                # A skill webhook can arrive just after the speaker reports idle.
                idle_timer = self.hass.loop.call_later(1.5, finish_if_idle)

        unsub = async_track_state_change_event(self.hass, [station], station_changed)

        async def play(media_type, text):
            await self.hass.services.async_call(
                "media_player", "play_media",
                {"entity_id": station, "media_content_type": media_type, "media_content_id": text},
                blocking=True, context=call.context,
            )

        try:
            if not result.done():
                await play(f"dialog:{call.data['skill']}:{tag}", call.data["prompt"])
            try:
                text = await asyncio.wait_for(asyncio.shield(result), timeout=25)
            except TimeoutError:
                return {"text": ""}
            return {"text": text}
        finally:
            unsub()
            if idle_timer:
                idle_timer.cancel()
            self.sessions.pop(tag, None)
            if owns_request:
                self.requests.pop(request_id, None)

    async def post(self, request):
        key = request.headers.get("X-Dictation-Key", "")
        if not hmac.compare_digest(hashlib.sha256(key.encode()).hexdigest(), self.digest):
            raise web.HTTPUnauthorized()
        body = await request.json() if request.can_read_body else {}
        if not isinstance(body, dict):
            raise web.HTTPBadRequest()
        request_id = body.get("request_id", "")
        if not isinstance(request_id, str) or len(request_id) > 64:
            raise web.HTTPBadRequest()
        if body.get("cancel") is True:
            self.cancel_request(request_id)
            return web.Response(status=204)
        if self.lock.locked():
            raise web.HTTPConflict()
        async with self.lock:
            request_id = request_id or uuid4().hex
            self.requests[request_id] = self.hass.loop.create_future()
            try:
                reply = await request.app[KEY_HASS].services.async_call(
                    "script", DOMAIN, {"request_id": request_id},
                    blocking=True, return_response=True,
                )
                return web.json_response({"service_response": reply})
            finally:
                self.requests.pop(request_id, None)
