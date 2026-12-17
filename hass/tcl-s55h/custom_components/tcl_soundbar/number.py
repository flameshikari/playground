"""Bass and treble controls."""

from homeassistant.components.number import NumberEntity
from homeassistant.exceptions import ServiceValidationError

from .entity import SoundbarEntity
from .protocol import Command


async def async_setup_entry(hass, entry, async_add_entities):
    async_add_entities(
        SoundbarTone(entry.runtime_data, cmd) for cmd in (Command.BASS, Command.TREBLE)
    )


class SoundbarTone(SoundbarEntity, NumberEntity):
    _attr_native_min_value = -6
    _attr_native_max_value = 6
    _attr_native_step = 1

    def __init__(self, coordinator, command: Command):
        self.command = command
        super().__init__(coordinator, command.name.lower())

    @property
    def native_value(self) -> int | None:
        return self.coordinator.data.get(self.command.name.lower())

    async def async_set_native_value(self, value: float):
        if not -6 <= value <= 6 or value != int(value):
            raise ServiceValidationError("Tone must be a whole number between -6 and 6")
        await self.coordinator.command(self.command, int(value))
