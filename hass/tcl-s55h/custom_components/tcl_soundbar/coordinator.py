"""Manage the S55H BLE session, serialized commands, and device reports."""

import asyncio
import logging
from contextlib import suppress
from datetime import timedelta

import bleak
from bleak.backends.characteristic import BleakGATTCharacteristic
from bleak.exc import BleakError
from bleak_retry_connector import establish_connection
from homeassistant.components import bluetooth
from homeassistant.config_entries import ConfigEntry
from homeassistant.const import CONF_ADDRESS
from homeassistant.core import HomeAssistant
from homeassistant.exceptions import HomeAssistantError
from homeassistant.helpers import device_registry as dr
from homeassistant.helpers.update_coordinator import DataUpdateCoordinator, UpdateFailed

from .const import DOMAIN, NAME, NOTIFY_UUID, SERVICES, WRITE_UUID
from .protocol import Command, FrameStream, State, decode, encode

_LOGGER = logging.getLogger(__name__)
BLE_ERRORS = (BleakError, OSError, TimeoutError, EOFError)
STARTUP_CONNECT_TIMEOUT = 8


class SoundbarCoordinator(DataUpdateCoordinator[State]):
    def __init__(self, hass: HomeAssistant, entry: ConfigEntry) -> None:
        super().__init__(
            hass,
            _LOGGER,
            config_entry=entry,
            name=DOMAIN,
            update_interval=timedelta(seconds=60),
            always_update=False,
        )
        self.address = entry.data[CONF_ADDRESS]
        self._lock = asyncio.Lock()
        self._client: bleak.BleakClient | None = None
        self._writer: BleakGATTCharacteristic | None = None
        self._state: State = {}
        self._full_report = asyncio.Event()
        self._closed = False

    def _disconnected(self, client: bleak.BleakClient) -> None:
        if client is self._client:
            self._reset()
            self.async_set_update_error(UpdateFailed("Soundbar disconnected"))

    def _reset(self) -> None:
        self._client = None
        self._writer = None
        self._state = {}
        self._full_report.set()  # Wake a read awaiting a reply on this connection.

    async def _disconnect(self) -> None:
        client = self._client
        self._reset()
        if client and client.is_connected:
            with suppress(*BLE_ERRORS):
                async with asyncio.timeout(10):
                    await client.disconnect()

    async def _connect(self) -> None:
        device = bluetooth.async_ble_device_from_address(
            self.hass, self.address, connectable=True
        )
        if device is None:
            raise BleakError("No connectable Bluetooth adapter can reach the soundbar")
        client = await establish_connection(
            bleak.BleakClient, device, NAME, self._disconnected
        )
        self._client = client
        stream = FrameStream()

        def notified(_sender, data: bytearray) -> None:
            if client is not self._client:
                return
            for frame in stream.feed(data):
                if not (changes := decode(frame)):
                    continue
                if version := changes.get("version"):
                    registry = dr.async_get(self.hass)
                    device = registry.async_get_device(
                        identifiers={(DOMAIN, self.address)}
                    )
                    if device and device.sw_version != version:
                        registry.async_update_device(device.id, sw_version=version)
                if frame[3] == 5:
                    # Optional fields absent in a new snapshot become unknown.
                    self._state = {
                        k: v for k, v in self._state.items() if k == "version"
                    }
                    self._full_report.set()
                self._state.update(changes)
                if self._writer and "power" in self._state:
                    self.async_set_updated_data(self._state.copy())

        for uuid in SERVICES:
            if service := client.services.get_service(uuid):
                writer = service.get_characteristic(WRITE_UUID)
                notify = service.get_characteristic(NOTIFY_UUID)
                if not (
                    writer
                    and notify
                    and {"write", "write-without-response"}.intersection(
                        writer.properties
                    )
                ):
                    continue
                try:
                    await client.start_notify(notify, notified)
                except BleakError:
                    continue
                self._writer = writer
                return
        raise BleakError("S55H control characteristics unavailable")

    async def _write(self, command: Command, value: int = 0) -> None:
        client, writer = self._client, self._writer
        if not (client and client.is_connected and writer):
            raise BleakError("Soundbar disconnected")
        async with asyncio.timeout(10):
            await client.write_gatt_char(
                writer, encode(command, value), response="write" in writer.properties
            )
        await asyncio.sleep(0.15)

    async def _read_state(self) -> None:
        self._full_report.clear()
        await self._write(Command.STATE)
        async with asyncio.timeout(6):
            await self._full_report.wait()
        if self._client is None or not self._state:
            raise BleakError("No state report from soundbar")

    async def _async_update_data(self) -> State:
        async with self._lock:
            if self._closed:
                raise UpdateFailed("Integration unloaded")
            try:
                new_connection = self._client is None or not self._client.is_connected
                if new_connection:
                    await self._disconnect()
                    # A cached advertisement can outlive a sleeping soundbar.
                    # Let HA retry after startup instead of blocking other automations.
                    if self.hass.is_running:
                        await self._connect()
                    else:
                        async with asyncio.timeout(STARTUP_CONNECT_TIMEOUT):
                            await self._connect()
                await self._read_state()
                if new_connection:
                    await self._write(Command.VERSION)
                if self._client is None:
                    raise BleakError("Soundbar disconnected")
                return self._state.copy()
            except asyncio.CancelledError:
                await self._disconnect()
                raise
            except BLE_ERRORS as err:
                await self._disconnect()
                reason = str(err) or type(err).__name__
                raise UpdateFailed(f"Could not read soundbar state: {reason}") from err

    async def command(
        self, command: Command, value: int = 0, *, target: tuple[str, int] | None = None
    ) -> None:
        """Send once on the current session. Resolve absolute requests for toggles under lock."""
        client = self._client
        async with self._lock:
            if self._closed or client is None or client is not self._client:
                raise HomeAssistantError("Soundbar connection changed")
            try:
                if target:
                    await self._read_state()
                    key, desired = target
                    current = self._state.get(key)
                    if current == desired or (
                        key == "power" and (current, desired) in ((2, 1), (3, 0))
                    ):
                        return
                    if current not in (0, 1):
                        raise HomeAssistantError(f"Soundbar has no stable {key} state")
                await self._write(command, value)
                # Entering standby may immediately close the BLE connection.
                if command == Command.POWER_TOGGLE and self._client is None:
                    return
                await self._read_state()
            except BLE_ERRORS as err:
                await self._disconnect()
                self.async_set_update_error(err)
                raise HomeAssistantError(
                    f"Soundbar communication failed: {err}"
                ) from err

    async def async_shutdown(self) -> None:
        self._closed = True
        await super().async_shutdown()
        async with self._lock:
            await self._disconnect()


type SoundbarConfigEntry = ConfigEntry[SoundbarCoordinator]
