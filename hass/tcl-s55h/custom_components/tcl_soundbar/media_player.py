"""TCL S55H media player."""

from typing import ClassVar

from homeassistant.components.media_player import (
    MediaPlayerDeviceClass,
    MediaPlayerEntity,
    MediaPlayerEntityFeature,
    MediaPlayerState,
)

from .entity import SoundbarEntity
from .protocol import MODES, SOURCES, Command


async def async_setup_entry(hass, entry, async_add_entities):
    async_add_entities([SoundbarPlayer(entry.runtime_data, "player")])


class SoundbarPlayer(SoundbarEntity, MediaPlayerEntity):
    _attr_name = None
    _attr_device_class = MediaPlayerDeviceClass.SPEAKER
    _attr_source_list: ClassVar[list[str]] = list(SOURCES.values())
    _attr_sound_mode_list: ClassVar[list[str]] = list(MODES.values())

    @property
    def supported_features(self) -> MediaPlayerEntityFeature:
        features = (
            MediaPlayerEntityFeature.TURN_ON
            | MediaPlayerEntityFeature.TURN_OFF
            | MediaPlayerEntityFeature.VOLUME_SET
            | MediaPlayerEntityFeature.VOLUME_STEP
            | MediaPlayerEntityFeature.VOLUME_MUTE
            | MediaPlayerEntityFeature.SELECT_SOURCE
            | MediaPlayerEntityFeature.SELECT_SOUND_MODE
        )
        if self.source in ("USB", "Bluetooth"):
            features |= (
                MediaPlayerEntityFeature.PLAY
                | MediaPlayerEntityFeature.PAUSE
                | MediaPlayerEntityFeature.NEXT_TRACK
                | MediaPlayerEntityFeature.PREVIOUS_TRACK
            )
        return features

    @property
    def state(self) -> MediaPlayerState | None:
        power = self.coordinator.data.get("power")
        if power == 0:
            return MediaPlayerState.OFF
        if power != 1:
            return None
        if self.source in ("USB", "Bluetooth"):
            playing = self.coordinator.data.get("playing")
            if playing is not None:
                return MediaPlayerState.PLAYING if playing else MediaPlayerState.PAUSED
        return MediaPlayerState.ON

    @property
    def source(self) -> str | None:
        return SOURCES.get(self.coordinator.data.get("source"))

    @property
    def sound_mode(self) -> str | None:
        return MODES.get(self.coordinator.data.get("eq"))

    @property
    def volume_level(self) -> float | None:
        volume = self.coordinator.data.get("volume")
        return None if volume is None else volume / 100

    @property
    def is_volume_muted(self) -> bool | None:
        mute = self.coordinator.data.get("mute")
        return None if mute is None else bool(mute)

    async def async_turn_on(self):
        await self.coordinator.command(Command.POWER_TOGGLE, target=("power", 1))

    async def async_turn_off(self):
        await self.coordinator.command(Command.POWER_TOGGLE, target=("power", 0))

    async def async_set_volume_level(self, volume: float):
        await self.coordinator.command(Command.VOLUME, round(volume * 100))

    async def async_volume_up(self):
        await self.coordinator.command(Command.VOLUME_UP)

    async def async_volume_down(self):
        await self.coordinator.command(Command.VOLUME_DOWN)

    async def async_mute_volume(self, mute: bool):
        await self.coordinator.command(Command.MUTE, int(mute))

    async def async_select_source(self, source: str):
        await self.async_select_named_option(Command.SOURCE, SOURCES, source)

    async def async_select_sound_mode(self, sound_mode: str):
        await self.async_select_named_option(Command.EQ, MODES, sound_mode)

    async def async_media_play(self):
        await self.coordinator.command(Command.PLAY_PAUSE, target=("playing", 1))

    async def async_media_pause(self):
        await self.coordinator.command(Command.PLAY_PAUSE, target=("playing", 0))

    async def async_media_play_pause(self):
        await self.coordinator.command(Command.PLAY_PAUSE)

    async def async_media_next_track(self):
        await self.coordinator.command(Command.NEXT)

    async def async_media_previous_track(self):
        await self.coordinator.command(Command.PREVIOUS)
