"""Sound effects reported by the S55H."""

from homeassistant.components.switch import SwitchEntity

from .entity import SoundbarEntity
from .protocol import Command


async def async_setup_entry(hass, entry, async_add_entities):
    async_add_entities(
        SoundbarEffect(entry.runtime_data, cmd)
        for cmd in (Command.DTS, Command.NIGHT, Command.SURROUND, Command.DIALOGUE)
    )


class SoundbarEffect(SoundbarEntity, SwitchEntity):
    def __init__(self, coordinator, command: Command):
        self.command = command
        super().__init__(coordinator, command.name.lower())

    @property
    def is_on(self) -> bool | None:
        value = self.coordinator.data.get(self.command.name.lower())
        return None if value is None else bool(value)

    async def async_turn_on(self, **kwargs):
        await self.coordinator.command(self.command, 1)

    async def async_turn_off(self, **kwargs):
        await self.coordinator.command(self.command, 0)
